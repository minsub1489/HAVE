package have.review.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.auth.AuthAction;
import have.auth.IAuthorization;
import have.auth.User;
import have.common.ApiException;
import have.common.code.ChallengeKind;
import have.common.code.MemberRole;
import have.common.code.RequestState;
import have.common.code.ReviewState;
import have.common.code.WorkStatus;
import have.persistence.review.ReviewRepository;
import have.review.gate.GatePolicy;
import have.review.model.Challenge;
import have.review.model.ChallengeResponse;
import have.review.model.Evaluation;
import have.review.model.Review;
import have.review.model.ReviewRequest;
import have.review.model.RiskAssessment;
import have.work.IWorkVersion;
import have.work.ReviewTarget;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 검토 요청과 이해 확인 (클래스 다이어그램 v3의 ReviewRequestService, IReviewAPI, UC03). 담당 B, B5 · B6.
 * requestReview의 순서: 검토자 · 최종 승인자 지정 → 과제 배정 → setWorkStatus(CHALLENGE_PENDING).
 * 지정이 먼저여야 상태 변경 통지를 받은 옵서버가 방금 지정한 검토자에게 알린다(가이드라인 5.4).
 * REQUEST_REVIEW · SUBMIT_ANSWERS 이력과 알림은 상태 변경 통지를 받은 옵서버(D)가 남긴다.
 */
@Service
public class ReviewRequestService {

    static final String RISK_REQUIRED = "위험 분석을 먼저 해 주세요.";
    static final String NOT_SUBMITTED = "제출 완료 상태에서만 검토를 요청할 수 있어요.";
    static final String ACTIVE_REQUEST = "이미 진행 중인 검토 요청이 있어요.";
    static final String REVIEWER_REQUIRED = "검토자 한 명을 선택해 주세요.";
    static final String APPROVER_REQUIRED = "최종 승인자 한 명을 선택해 주세요.";
    static final String REVIEWER_IS_AUTHOR = "작성자 본인은 검토자가 될 수 없어요.";
    static final String APPROVER_NOT_OTHERS = "최종 승인자는 작성자 · 검토자와 다른 사람이어야 해요.";
    static final String MESSAGE_TOO_LONG = "메시지는 1,000자 이내로 입력해 주세요.";
    static final String DUE_DATE_INVALID = "검토 기한은 오늘 이후 날짜로 선택해 주세요.";
    static final String DESIGNATED_FIXED = "이 작업의 검토자와 최종 승인자는 바꿀 수 없어요. 처음 지정한 사람에게 요청해 주세요.";
    static final String NO_REQUEST = "이 버전에는 검토 요청이 없어요.";
    static final String ANSWERS_LOCKED = "이미 제출한 답변은 수정할 수 없어요. 검토 결과를 기다려 주세요.";

    static final String NOT_CANCELABLE = "검토가 시작되기 전에만 요청을 취소할 수 있어요.";
    static final String REASON_REQUIRED = "취소 사유를 500자 이내로 입력해 주세요.";

    static final int REASON_MAX = 500;
    static final int MESSAGE_MAX = 1000;
    static final int ANSWER_MIN = 20;
    static final int ANSWER_MAX = 10000;

    /** "오늘"을 정하는 시간대. 사용자는 한국에 있다 */
    static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    private final IWorkVersion works;
    private final IAuthorization authorization;
    private final ReviewRepository reviews;
    private final ReviewQuery query;
    private final Clock clock;

    @Autowired
    public ReviewRequestService(IWorkVersion works, IAuthorization authorization, ReviewRepository reviews, ReviewQuery query) {
        this(works, authorization, reviews, query, Clock.systemUTC());
    }

    /** 시각을 고정해 테스트할 때 쓴다 */
    ReviewRequestService(IWorkVersion works, IAuthorization authorization, ReviewRepository reviews, ReviewQuery query, Clock clock) {
        this.works = works;
        this.authorization = authorization;
        this.reviews = reviews;
        this.query = query;
        this.clock = clock;
    }

    /**
     * 검토 요청 (docs/api.md 5.2). 작성자만, 버전이 SUBMITTED이고 위험 분석이 있고 진행 중인 요청이 없을 때.
     * 검토자 · 최종 승인자는 작업마다 한 명이다. 아직 없으면 지정하고, 같은 사람이면 그대로,
     * 다른 사람이면 v1(취소 뒤 다시 요청)일 때만 바꾸고 v2부터는 409.
     */
    @Transactional
    public ReviewRequestInfo requestReview(long versionId, ReviewRequestForm form) {
        ReviewTarget target = works.getReviewTarget(versionId);
        long workId = target.getWorkId();
        long userId = query.getCurrentUserId();
        query.setAuthorized(userId, workId, AuthAction.REQUEST_REVIEW);
        setValid(form, target.getAuthorId());
        if (target.getStatus() != WorkStatus.SUBMITTED) {
            throw ApiException.conflict(NOT_SUBMITTED);
        }
        RiskAssessment risk = reviews.getLatestRisk(versionId);
        if (risk == null) {
            throw ApiException.badRequest(RISK_REQUIRED);
        }
        if (reviews.getRequests(versionId).stream().anyMatch(ReviewRequest::isActive)) {
            throw ApiException.conflict(ACTIVE_REQUEST);
        }

        // ① 검토자 · 최종 승인자 지정
        setDesignated(workId, MemberRole.REVIEWER, form.getReviewerId(), target.getVersionNo());
        setDesignated(workId, MemberRole.APPROVER, form.getApproverId(), target.getVersionNo());

        // ② 요청과 과제 배정
        String message = form.getMessage() == null ? null : form.getMessage().trim();
        ReviewRequest request = reviews.save(new ReviewRequest(null, versionId, risk.getAssessmentSeq(), form.getReviewerId(),
                RequestState.REQUESTED, message == null || message.isEmpty() ? null : message, form.getDueDate(), Instant.now(clock)));
        GatePolicy policy = query.getPolicy(risk.getPolicyVersion());
        for (Challenge challenge : policy.assignTasks(risk, request.getRequestId())) {
            reviews.saveChallenge(challenge);
        }

        // ③ 상태 변경(옵서버가 REQUEST_REVIEW 이력과 검토자 알림을 남김)
        works.setWorkStatus(workId, WorkStatus.CHALLENGE_PENDING);
        return query.getRequestInfo(request, works.getReviewTarget(versionId));
    }

    /** 버전의 가장 최근 검토 요청(취소된 것 포함, docs/api.md 5.3). 구성원만. 한 번도 없었으면 404. */
    public ReviewRequestInfo getReviewRequest(long versionId) {
        ReviewTarget target = works.getReviewTarget(versionId);
        query.setAuthorized(query.getCurrentUserId(), target.getWorkId(), AuthAction.VIEW);
        ReviewRequest request = reviews.getLatestRequest(versionId);
        if (request == null) {
            throw ApiException.notFound(NO_REQUEST);
        }
        return query.getRequestInfo(request, target);
    }

    /**
     * 이해 확인 과제 (docs/api.md 5.5). 구성원만.
     * 채점 기준(rubric)은 그 요청의 검토자에게만, 평가는 검토자에게는 언제나 그 밖의 사람에게는 검토가 끝난 뒤에만 보여 준다.
     */
    public List<ChallengeInfo> getChallenges(long requestId) {
        ReviewRequest request = query.getRequest(requestId);
        ReviewTarget target = works.getReviewTarget(request.getVersionId());
        long userId = query.getCurrentUserId();
        query.setAuthorized(userId, target.getWorkId(), AuthAction.VIEW);
        boolean isReviewer = userId == request.getReviewerId();
        Review review = reviews.getReview(requestId);
        boolean isReviewDone = review != null && review.getState() == ReviewState.COMPLETED;
        Map<ChallengeKind, ChallengeInfo.ReferenceInfo> references = getReferences(request);

        List<ChallengeInfo> infos = new ArrayList<>();
        for (Challenge challenge : reviews.getChallenges(requestId)) {
            ChallengeResponse response = reviews.getResponse(challenge.getChallengeId());
            Evaluation evaluation = response == null ? null : reviews.getEvaluation(response.getResponseId());
            infos.add(new ChallengeInfo(challenge.getChallengeId(), challenge.getKind(), challenge.getPrompt(),
                    isReviewer ? challenge.getRubric() : null,
                    response == null ? null : new ChallengeInfo.ResponseInfo(response.getResponseId(), response.getAnswer(),
                            response.getConfidence(), response.getSubmittedAt()),
                    evaluation == null || !(isReviewer || isReviewDone) ? null
                            : new ChallengeInfo.EvaluationInfo(evaluation.getScore(), evaluation.getReason(), evaluation.isCritical()),
                    references.get(challenge.getKind())));
        }
        return infos;
    }

    /**
     * 근거를 바꿔 재제출한 버전이면 이전 버전의 답변(과제 종류별). 근거가 그대로라 답변을 복사한 버전이거나 재제출이 아니면 비어 있다.
     * 복사한 답변은 제출 시각까지 같으므로 그것으로 가린다.
     */
    private Map<ChallengeKind, ChallengeInfo.ReferenceInfo> getReferences(ReviewRequest request) {
        Map<ChallengeKind, ChallengeInfo.ReferenceInfo> references = new HashMap<>();
        Long baseVersionId = works.getBaseVersionId(request.getVersionId());
        ReviewRequest base = baseVersionId == null ? null : reviews.getLatestRequest(baseVersionId);
        if (base == null) {
            return references;
        }
        int versionNo = works.getReviewTarget(baseVersionId).getVersionNo();
        Map<ChallengeKind, ChallengeResponse> current = new HashMap<>();
        for (Challenge challenge : reviews.getChallenges(request.getRequestId())) {
            current.put(challenge.getKind(), reviews.getResponse(challenge.getChallengeId()));
        }
        for (Challenge challenge : reviews.getChallenges(base.getRequestId())) {
            ChallengeResponse before = reviews.getResponse(challenge.getChallengeId());
            ChallengeResponse now = current.get(challenge.getKind());
            boolean isCopied = before != null && now != null && now.isSubmitted() && now.getSubmittedAt().equals(before.getSubmittedAt());
            if (before != null && !isCopied) {
                references.put(challenge.getKind(), new ChallengeInfo.ReferenceInfo(versionNo, before.getAnswer(), before.getConfidence()));
            }
        }
        return references;
    }

    /**
     * 답변 제출 (docs/api.md 5.7). 작성자만, 버전이 CHALLENGE_PENDING이고 요청이 REQUESTED일 때.
     * 과제마다 답변 20자 이상 · 확신 정도 필수. 제출하면 버전이 REVIEW_PENDING이 된다.
     */
    @Transactional
    public ReviewRequestInfo submitAnswers(long requestId, AnswerForm form) {
        ReviewRequest request = query.getRequest(requestId);
        ReviewTarget target = works.getReviewTarget(request.getVersionId());
        long userId = query.getCurrentUserId();
        query.setAuthorized(userId, target.getWorkId(), AuthAction.REQUEST_REVIEW);
        if (target.getStatus() != WorkStatus.CHALLENGE_PENDING || request.getState() != RequestState.REQUESTED) {
            throw ApiException.conflict(ANSWERS_LOCKED);
        }
        List<Challenge> challenges = reviews.getChallenges(requestId);
        Map<Long, AnswerForm.Answer> answers = getAnswersByChallenge(form);

        Map<String, String> fields = new LinkedHashMap<>();
        for (int i = 0; i < challenges.size(); i++) {
            AnswerForm.Answer answer = answers.get(challenges.get(i).getChallengeId());
            String text = answer == null || answer.getAnswer() == null ? "" : answer.getAnswer().trim();
            if (text.length() < ANSWER_MIN || answer.getAnswer().length() > ANSWER_MAX) {
                fields.put("answers[" + i + "]", (i + 1) + "번 답변을 " + ANSWER_MIN + "자 이상 입력해 주세요.");
            } else if (answer.getConfidence() == null) {
                fields.put("answers[" + i + "]", (i + 1) + "번 답변의 확신 정도를 선택해 주세요.");
            }
        }
        if (!fields.isEmpty()) {
            throw ApiException.badRequest(fields.values().iterator().next(), fields);
        }

        Instant at = Instant.now(clock);
        for (Challenge challenge : challenges) {
            AnswerForm.Answer answer = answers.get(challenge.getChallengeId());
            ChallengeResponse response = reviews.getResponse(challenge.getChallengeId());
            if (response == null) {
                response = new ChallengeResponse(null, challenge.getChallengeId(), "", null, null);
            }
            response.submit(answer.getAnswer().trim(), answer.getConfidence(), at);
            reviews.saveResponse(response);
        }
        works.setWorkStatus(target.getWorkId(), WorkStatus.REVIEW_PENDING);
        return query.getRequestInfo(request, works.getReviewTarget(request.getVersionId()));
    }

    /**
     * 답변 임시 저장 (docs/api.md 5.6, B15). 작성자만, 버전이 CHALLENGE_PENDING이고 요청이 REQUESTED일 때.
     * 길이 하한과 확신 정도는 보지 않고 상한(10,000자)만 본다. 본문에 없는 과제의 답변은 그대로 둔다.
     */
    @Transactional
    public List<ChallengeInfo> saveAnswers(long requestId, AnswerForm form) {
        ReviewRequest request = query.getRequest(requestId);
        ReviewTarget target = works.getReviewTarget(request.getVersionId());
        long userId = query.getCurrentUserId();
        query.setAuthorized(userId, target.getWorkId(), AuthAction.REQUEST_REVIEW);
        if (target.getStatus() != WorkStatus.CHALLENGE_PENDING || request.getState() != RequestState.REQUESTED) {
            throw ApiException.conflict(ANSWERS_LOCKED);
        }
        List<Challenge> challenges = reviews.getChallenges(requestId);
        Map<Long, AnswerForm.Answer> answers = getAnswersByChallenge(form);
        Map<String, String> fields = new LinkedHashMap<>();
        for (int i = 0; i < challenges.size(); i++) {
            AnswerForm.Answer answer = answers.get(challenges.get(i).getChallengeId());
            if (answer != null && answer.getAnswer() != null && answer.getAnswer().length() > ANSWER_MAX) {
                fields.put("answers[" + i + "]", (i + 1) + "번 답변을 10,000자 이내로 입력해 주세요.");
            }
        }
        if (!fields.isEmpty()) {
            throw ApiException.badRequest(fields.values().iterator().next(), fields);
        }

        for (Challenge challenge : challenges) {
            AnswerForm.Answer answer = answers.get(challenge.getChallengeId());
            if (answer == null) {
                continue;
            }
            String text = answer.getAnswer() == null ? "" : answer.getAnswer();
            ChallengeResponse response = reviews.getResponse(challenge.getChallengeId());
            if (response == null) {
                if (text.isEmpty() && answer.getConfidence() == null) {
                    continue;
                }
                response = new ChallengeResponse(null, challenge.getChallengeId(), "", null, null);
            }
            response.setAnswer(text, answer.getConfidence());
            reviews.saveResponse(response);
        }
        return getChallenges(requestId);
    }

    /**
     * 검토 요청 취소 (docs/api.md 5.4, UC03 대안 흐름, B15). 작성자만, 검토가 시작되기 전(요청이 REQUESTED)에만.
     * 요청을 CANCELED로 바꾸고 버전을 SUBMITTED로 되돌린다. CANCEL_REQUEST 이력(사유)과 검토자 알림은 옵서버(D)가 남긴다.
     */
    @Transactional
    public ReviewRequestInfo cancelRequest(long requestId, CancelForm form) {
        ReviewRequest request = query.getRequest(requestId);
        ReviewTarget target = works.getReviewTarget(request.getVersionId());
        long userId = query.getCurrentUserId();
        query.setAuthorized(userId, target.getWorkId(), AuthAction.REQUEST_REVIEW);
        String reason = form == null || form.getReason() == null ? "" : form.getReason();
        if (reason.isBlank() || reason.length() > REASON_MAX) {
            throw ApiException.badRequest(REASON_REQUIRED, Map.of("reason", REASON_REQUIRED));
        }
        if (request.getState() != RequestState.REQUESTED
                || (target.getStatus() != WorkStatus.CHALLENGE_PENDING && target.getStatus() != WorkStatus.REVIEW_PENDING)) {
            throw ApiException.conflict(NOT_CANCELABLE);
        }
        request.setState(RequestState.CANCELED);
        reviews.save(request);
        works.setWorkStatus(target.getWorkId(), WorkStatus.SUBMITTED, reason.trim());
        return query.getRequestInfo(request, works.getReviewTarget(request.getVersionId()));
    }

    /** 오늘(한국 시간) */
    LocalDate getToday() {
        return LocalDate.now(clock.withZone(ZONE));
    }

    /** 요청 본문을 확인한다. 틀린 칸을 모두 모아 400으로 알린다. */
    private void setValid(ReviewRequestForm form, long authorId) {
        Map<String, String> fields = new LinkedHashMap<>();
        Long reviewerId = form == null ? null : form.getReviewerId();
        Long approverId = form == null ? null : form.getApproverId();
        if (reviewerId == null) {
            fields.put("reviewerId", REVIEWER_REQUIRED);
        } else if (reviewerId == authorId) {
            fields.put("reviewerId", REVIEWER_IS_AUTHOR);
        }
        if (approverId == null) {
            fields.put("approverId", APPROVER_REQUIRED);
        } else if (approverId == authorId || approverId.equals(reviewerId)) {
            fields.put("approverId", APPROVER_NOT_OTHERS);
        }
        if (form != null && form.getMessage() != null && form.getMessage().length() > MESSAGE_MAX) {
            fields.put("message", MESSAGE_TOO_LONG);
        }
        if (form == null || form.getDueDate() == null || form.getDueDate().isBefore(getToday())) {
            fields.put("dueDate", DUE_DATE_INVALID);
        }
        if (!fields.isEmpty()) {
            throw ApiException.badRequest(fields.values().iterator().next(), fields);
        }
    }

    /**
     * 작업의 검토자 · 최종 승인자를 정한다(가이드라인 5.4). 없으면 지정, 같은 사람이면 그대로,
     * 다른 사람이면 v1일 때만 바꾼다(v1이 SUBMITTED에서 다시 요청되는 것은 취소 뒤뿐이다). v2부터는 409.
     */
    private void setDesignated(long workId, MemberRole role, long userId, int versionNo) {
        List<User> current = authorization.getMembers(workId, role);
        if (current.isEmpty()) {
            authorization.addMember(workId, userId, role);
        } else if (current.get(0).getUserId() != userId) {
            if (versionNo != 1) {
                throw ApiException.conflict(DESIGNATED_FIXED);
            }
            authorization.setMember(workId, role, userId);
        }
    }

    private static Map<Long, AnswerForm.Answer> getAnswersByChallenge(AnswerForm form) {
        Map<Long, AnswerForm.Answer> answers = new HashMap<>();
        if (form != null && form.getAnswers() != null) {
            for (AnswerForm.Answer answer : form.getAnswers()) {
                if (answer != null && answer.getChallengeId() != null) {
                    answers.put(answer.getChallengeId(), answer);
                }
            }
        }
        return answers;
    }
}
