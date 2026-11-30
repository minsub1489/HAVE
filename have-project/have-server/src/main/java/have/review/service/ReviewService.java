package have.review.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import have.audit.AuditPayload;
import have.audit.IAuditLog;
import have.common.ApiException;
import have.common.CanonicalJson;
import have.common.HashTool;
import have.common.code.AuditAction;
import have.common.code.MemberRole;
import have.common.code.RequestState;
import have.common.code.ReviewDecision;
import have.common.code.ReviewState;
import have.common.code.RiskLevel;
import have.common.code.WorkStatus;
import have.persistence.review.ReviewRepository;
import have.review.ConfirmedResult;
import have.review.FeedbackPoint;
import have.review.IReviewResult;
import have.review.gate.GatePolicy;
import have.review.gate.GateStrategy;
import have.review.model.Challenge;
import have.review.model.ChallengeResponse;
import have.review.model.ChecklistItem;
import have.review.model.Evaluation;
import have.review.model.Feedback;
import have.review.model.FeedbackItem;
import have.review.model.Review;
import have.review.model.ReviewCheck;
import have.review.model.ReviewRequest;
import have.review.model.RiskAssessment;
import have.work.IWorkVersion;
import have.work.ReviewTarget;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 결과물 검토 (클래스 다이어그램 v3의 ReviewService, IReviewAPI · IReviewResult, UC04). 담당 B, B7 · B8 (해시 불일치 중지 B16 포함), 묶음 3의 수정 요청(B13) · 임시 저장(B15).
 * 검토 시작은 저장된 파일의 해시를 등록 당시 값과 대조한다. 통과하면 Review COMPLETED · Feedback PASS · review_digest → APPROVAL_PENDING.
 * 승인 건(APPROVAL_CASE)은 만들지 않는다(04가 처음 조회할 때 만듦, 열린 항목 1).
 * START_REVIEW · PASS_REVIEW 이력과 알림은 상태 변경 통지를 받은 옵서버(D)가 남긴다. HALT_REVIEW는 상태가 바뀌지 않아 직접 남긴다.
 */
@Service
public class ReviewService implements IReviewResult {

    static final String REVIEWER_ONLY = "이 버전의 지정 검토자만 할 수 있어요.";
    static final String NOT_STARTABLE = "검토를 시작할 수 있는 상태가 아니에요.";
    static final String NOT_DECIDABLE = "검토를 시작한 버전만 결정할 수 있어요.";
    static final String HASH_MISMATCH = "등록된 파일의 해시가 등록 당시 값과 달라요.";
    static final String EVALUATIONS_REQUIRED = "모든 답변에 점수(0~2)와 근거를 입력해 주세요.";
    static final String CRITICAL_FOUND = "치명 오류가 있는 답변이 있으면 통과할 수 없어요. 수정을 요청해 주세요.";
    static final String CHECKS_REQUIRED = "체크리스트 4항목을 모두 확인해 주세요.";
    static final String MEMO_REQUIRED = "검토 메모를 2,000자 이내로 적어 주세요.";

    static final String REASON_TOO_LONG = "평가 근거를 2,000자 이내로 적어 주세요.";
    static final String FEEDBACK_REQUIRED = "보완 요청 항목을 한 개 이상, 대상 구간과 내용을 함께 적어 주세요.";
    static final String REVISION_DUE_INVALID = "보완 기한을 오늘 이후 날짜로 선택해 주세요.";

    static final int TEXT_MAX = 2000;
    static final int SECTION_MAX = 100;
    static final int CONTENT_MAX = 1000;

    /** 내게 온 검토 요청의 기본 상태 거르기(docs/api.md 5.8) */
    static final Set<RequestState> DEFAULT_STATES = EnumSet.of(RequestState.REQUESTED, RequestState.IN_REVIEW);

    private final IWorkVersion works;
    private final IAuditLog auditLog;
    private final ReviewRepository reviews;
    private final ReviewQuery query;
    private final Clock clock;

    @Autowired
    public ReviewService(IWorkVersion works, IAuditLog auditLog, ReviewRepository reviews, ReviewQuery query) {
        this(works, auditLog, reviews, query, Clock.systemUTC());
    }

    /** 시각을 고정해 테스트할 때 쓴다 */
    ReviewService(IWorkVersion works, IAuditLog auditLog, ReviewRepository reviews, ReviewQuery query, Clock clock) {
        this.clock = clock;
        this.works = works;
        this.auditLog = auditLog;
        this.reviews = reviews;
        this.query = query;
    }

    /**
     * 내게 온 검토 요청 (docs/api.md 5.8). 로그인한 사용자가 검토자인 요청을 요청 시각의 역순으로.
     *
     * @param states 거를 요청 상태. 비우면 REQUESTED · IN_REVIEW
     */
    public List<AssignedRequest> getAssignedRequests(Set<RequestState> states) {
        long userId = query.getCurrentUserId();
        Set<RequestState> filter = states == null || states.isEmpty() ? DEFAULT_STATES : states;
        List<AssignedRequest> rows = new ArrayList<>();
        for (ReviewRequest request : reviews.getRequestsByReviewer(userId)) {
            if (!filter.contains(request.getState())) {
                continue;
            }
            ReviewTarget target = works.getReviewTarget(request.getVersionId());
            RiskAssessment risk = reviews.getRisk(request.getVersionId(), request.getAssessmentSeq());
            RiskLevel level = risk == null ? null : query.getPolicy(risk.getPolicyVersion()).getLevel(risk.getTotal());
            rows.add(new AssignedRequest(request.getRequestId(), target.getWorkId(), target.getTitle(), request.getVersionId(),
                    target.getVersionNo(), target.getStatus(), request.getState(),
                    query.getUserRef(target.getWorkId(), MemberRole.AUTHOR, target.getAuthorId()), level, request.getDueDate(),
                    request.getRequestedAt()));
        }
        rows.sort(Comparator.comparing(AssignedRequest::getRequestedAt).thenComparingLong(AssignedRequest::getRequestId).reversed());
        return rows;
    }

    /**
     * 검토 시작 (docs/api.md 5.9). 지정 검토자만, 버전이 REVIEW_PENDING이고 요청이 REQUESTED일 때.
     * 저장된 파일의 해시가 등록 당시 값과 같으면 Review IN_PROGRESS · 요청 IN_REVIEW · 버전 IN_REVIEW.
     * 다르면 시작하지 않고 Review HALTED와 HALT_REVIEW 이력을 남긴 뒤 halted로 알린다(중지 기록이 커밋돼야 하므로 오류가 아님).
     */
    @Transactional
    public StartReviewResult startReview(long requestId) {
        ReviewRequest request = query.getRequest(requestId);
        ReviewTarget target = works.getReviewTarget(request.getVersionId());
        long userId = query.getCurrentUserId();
        setReviewer(userId, request, target);
        if (target.getStatus() != WorkStatus.REVIEW_PENDING || request.getState() != RequestState.REQUESTED) {
            throw ApiException.conflict(NOT_STARTABLE);
        }

        Review review = reviews.getReview(requestId);
        if (review == null) {
            review = new Review(null, requestId, ReviewState.IN_PROGRESS, "", null);
        }
        if (!isFileIntact(target)) {
            review.setState(ReviewState.HALTED);
            reviews.saveReview(review);
            auditLog.record(target.getWorkId(), userId, AuditAction.HALT_REVIEW, AuditPayload.of(target.getVersionNo(), "파일 해시 불일치"));
            return new StartReviewResult(true, HASH_MISMATCH, query.getRequestInfo(request, target));
        }

        review.setState(ReviewState.IN_PROGRESS);
        reviews.saveReview(review);
        request.setState(RequestState.IN_REVIEW);
        reviews.save(request);
        works.setWorkStatus(target.getWorkId(), WorkStatus.IN_REVIEW);
        return new StartReviewResult(false, null, query.getRequestInfo(request, works.getReviewTarget(request.getVersionId())));
    }

    /**
     * 검토 통과 (docs/api.md 5.11). 지정 검토자만, 버전이 IN_REVIEW이고 검토가 IN_PROGRESS일 때.
     * 통과 조건(등급별 점수, 치명 오류 없음, 체크리스트 전부, 메모)이 모자라면 400과 사유 목록.
     * 통과하면 평가 · 체크 · 메모 · Feedback(PASS) · review_digest를 저장하고 요청 CLOSED → 버전 APPROVAL_PENDING.
     */
    @Transactional
    public ReviewRequestInfo submitReview(long requestId, ReviewForm form) {
        ReviewRequest request = query.getRequest(requestId);
        ReviewTarget target = works.getReviewTarget(request.getVersionId());
        Review review = getDecidableReview(request, target);

        RiskAssessment risk = reviews.getRisk(request.getVersionId(), request.getAssessmentSeq());
        GatePolicy policy = query.getPolicy(risk.getPolicyVersion());
        GateStrategy strategy = policy.selectFor(risk);
        List<Challenge> challenges = reviews.getChallenges(requestId);
        List<ChecklistItem> items = reviews.getChecklistItems();
        List<Evaluation> evaluations = getEvaluations(challenges, form);
        Map<Long, Boolean> checks = getChecks(items, form);
        String memo = form == null || form.getMemo() == null ? "" : form.getMemo().trim();

        Map<String, String> blockers = getReviewBlockers(strategy, evaluations, items, checks, form == null ? null : form.getMemo());
        if (!blockers.isEmpty()) {
            throw ApiException.badRequest(blockers.values().iterator().next(), blockers);
        }

        for (Evaluation evaluation : evaluations) {
            reviews.saveEvaluation(evaluation);
        }
        setChecks(review, checks);
        int total = evaluations.stream().mapToInt(Evaluation::getScore).sum();
        reviews.saveFeedback(new Feedback(review.getReviewId(), getEvaluationSummary(total, strategy.getMaxScore(), evaluations), memo,
                ReviewDecision.PASS));
        review.setMemo(memo);
        review.setState(ReviewState.COMPLETED);
        review.setReviewDigest(getReviewDigest(target, challenges, evaluations, items, checks, memo, ReviewDecision.PASS, List.of()));
        reviews.saveReview(review);
        request.setState(RequestState.CLOSED);
        reviews.save(request);

        works.setWorkStatus(target.getWorkId(), WorkStatus.APPROVAL_PENDING);
        return query.getRequestInfo(request, works.getReviewTarget(request.getVersionId()));
    }

    /**
     * 검토 임시 저장 (docs/api.md 5.10, B15). 지정 검토자만, 버전이 IN_REVIEW이고 검토가 IN_PROGRESS일 때.
     * 평가 · 체크리스트 · 메모를 채운 만큼 저장한다. 점수를 고르지 않은 과제의 평가는 저장하지 않고, 저장해 둔 것이 있으면 지운다.
     */
    @Transactional
    public ReviewRequestInfo saveReviewDraft(long requestId, ReviewForm form) {
        ReviewRequest request = query.getRequest(requestId);
        ReviewTarget target = works.getReviewTarget(request.getVersionId());
        Review review = getDecidableReview(request, target);
        ReviewForm draft = form == null ? new ReviewForm() : form;
        Map<String, String> fields = getDraftErrors(draft);
        if (!fields.isEmpty()) {
            throw ApiException.badRequest(fields.values().iterator().next(), fields);
        }
        setDraftEvaluations(reviews.getChallenges(requestId), draft);
        setChecks(review, getChecks(reviews.getChecklistItems(), draft));
        review.setMemo(draft.getMemo() == null ? "" : draft.getMemo());
        reviews.saveReview(review);
        return query.getRequestInfo(request, target);
    }

    /**
     * 수정 요청 (docs/api.md 5.12, UC04 대안 흐름, B13). 지정 검토자만, 버전이 IN_REVIEW이고 검토가 IN_PROGRESS일 때.
     * 보완 항목 1개 이상 · 보완 기한 · 메모를 확인하고(통과 조건은 보지 않음), 평가와 체크리스트는 채운 만큼 저장한다.
     * Feedback(REVISION_REQUIRED) · FeedbackItem · review_digest → 요청 CLOSED → 수정 회차(IWorkVersion.createRevision) → 버전 REVISION_REQUIRED.
     * REQUEST_REVISION 이력과 작성자 알림은 상태 변경 통지를 받은 옵서버(D)가 남긴다.
     */
    @Transactional
    public ReviewRequestInfo requestRevision(long requestId, RevisionForm form) {
        ReviewRequest request = query.getRequest(requestId);
        ReviewTarget target = works.getReviewTarget(request.getVersionId());
        Review review = getDecidableReview(request, target);
        RevisionForm input = form == null ? new RevisionForm() : form;
        Map<String, String> fields = getRevisionErrors(input);
        if (!fields.isEmpty()) {
            throw ApiException.badRequest(fields.values().iterator().next(), fields);
        }

        RiskAssessment risk = reviews.getRisk(request.getVersionId(), request.getAssessmentSeq());
        GateStrategy strategy = query.getPolicy(risk.getPolicyVersion()).selectFor(risk);
        List<Challenge> challenges = reviews.getChallenges(requestId);
        List<ChecklistItem> items = reviews.getChecklistItems();
        Map<Long, Boolean> checks = getChecks(items, input);
        String memo = input.getMemo().trim();
        List<Evaluation> evaluations = setDraftEvaluations(challenges, input);
        setChecks(review, checks);
        int total = evaluations.stream().filter(Objects::nonNull).mapToInt(Evaluation::getScore).sum();
        reviews.saveFeedback(new Feedback(review.getReviewId(), getEvaluationSummary(total, strategy.getMaxScore(), evaluations), memo,
                ReviewDecision.REVISION_REQUIRED));
        List<FeedbackItem> feedbackItems = new ArrayList<>();
        for (RevisionForm.FeedbackInput item : input.getFeedbackItems()) {
            feedbackItems.add(reviews.saveFeedbackItem(new FeedbackItem(null, review.getReviewId(), item.getTargetSection().trim(),
                    item.getContent().trim())));
        }
        review.setMemo(memo);
        review.setState(ReviewState.COMPLETED);
        review.setReviewDigest(getReviewDigest(target, challenges, evaluations, items, checks, memo, ReviewDecision.REVISION_REQUIRED,
                feedbackItems));
        reviews.saveReview(review);
        request.setState(RequestState.CLOSED);
        reviews.save(request);

        works.createRevision(request.getVersionId(), review.getReviewId(), null, input.getDueDate());
        works.setWorkStatus(target.getWorkId(), WorkStatus.REVISION_REQUIRED,
                "보완 항목 " + feedbackItems.size() + "건 · 기한 " + input.getDueDate());
        return query.getRequestInfo(request, works.getReviewTarget(request.getVersionId()));
    }

    /** 검토를 시작했고 아직 결정하지 않은 검토 회차. 지정 검토자가 아니면 403, 그런 상태가 아니면 409. */
    private Review getDecidableReview(ReviewRequest request, ReviewTarget target) {
        setReviewer(query.getCurrentUserId(), request, target);
        Review review = reviews.getReview(request.getRequestId());
        if (target.getStatus() != WorkStatus.IN_REVIEW || review == null || review.getState() != ReviewState.IN_PROGRESS) {
            throw ApiException.conflict(NOT_DECIDABLE);
        }
        return review;
    }

    /** 채운 만큼만 저장하는 평가 · 메모의 형식 오류(점수 범위, 길이). 비어 있는 것은 오류가 아니다. */
    private static Map<String, String> getDraftErrors(ReviewForm form) {
        Map<String, String> fields = new LinkedHashMap<>();
        if (form.getEvaluations() != null) {
            for (ReviewForm.EvaluationInput input : form.getEvaluations()) {
                if (input != null && input.getScore() != null && (input.getScore() < 0 || input.getScore() > GateStrategy.MAX_SCORE_PER_TASK)) {
                    fields.putIfAbsent("evaluations", EVALUATIONS_REQUIRED);
                } else if (input != null && input.getReason() != null && input.getReason().length() > TEXT_MAX) {
                    fields.putIfAbsent("evaluations", REASON_TOO_LONG);
                }
            }
        }
        if (form.getMemo() != null && form.getMemo().length() > TEXT_MAX) {
            fields.put("memo", MEMO_REQUIRED);
        }
        return fields;
    }

    /** 수정 요청을 막는 이유. 확장 프로그램 1.1.0의 getRevisionBlockers와 같은 규칙 */
    private Map<String, String> getRevisionErrors(RevisionForm form) {
        Map<String, String> fields = new LinkedHashMap<>();
        List<RevisionForm.FeedbackInput> items = form.getFeedbackItems();
        if (items == null || items.isEmpty() || items.stream().anyMatch(item -> item == null
                || !isText(item.getTargetSection(), SECTION_MAX) || !isText(item.getContent(), CONTENT_MAX))) {
            fields.put("feedbackItems", FEEDBACK_REQUIRED);
        }
        if (form.getDueDate() == null || form.getDueDate().isBefore(LocalDate.now(clock.withZone(ReviewRequestService.ZONE)))) {
            fields.put("dueDate", REVISION_DUE_INVALID);
        }
        fields.putAll(getDraftErrors(form));
        if (!isText(form.getMemo(), TEXT_MAX)) {
            fields.put("memo", MEMO_REQUIRED);
        }
        return fields;
    }

    private static boolean isText(String value, int max) {
        return value != null && !value.isBlank() && value.length() <= max;
    }

    /** 점수를 고른 과제의 평가만 저장하고 과제 순서대로 돌려준다(고르지 않은 자리는 null). */
    private List<Evaluation> setDraftEvaluations(List<Challenge> challenges, ReviewForm form) {
        Map<Long, ReviewForm.EvaluationInput> inputs = getEvaluationInputs(form);
        List<Evaluation> evaluations = new ArrayList<>();
        for (Challenge challenge : challenges) {
            ReviewForm.EvaluationInput input = inputs.get(challenge.getChallengeId());
            ChallengeResponse response = reviews.getResponse(challenge.getChallengeId());
            Evaluation evaluation = null;
            if (response != null && input != null && input.getScore() != null) {
                evaluation = reviews.saveEvaluation(new Evaluation(response.getResponseId(), input.getScore(),
                        input.getReason() == null ? "" : input.getReason().trim(), Boolean.TRUE.equals(input.getCritical())));
            } else if (response != null && reviews.getEvaluation(response.getResponseId()) != null) {
                reviews.deleteEvaluation(response.getResponseId());
            }
            evaluations.add(evaluation);
        }
        return evaluations;
    }

    private void setChecks(Review review, Map<Long, Boolean> checks) {
        for (Map.Entry<Long, Boolean> check : checks.entrySet()) {
            reviews.saveCheck(new ReviewCheck(review.getReviewId(), check.getKey(), check.getValue()));
        }
    }

    /** 그 버전의 확정된 검토 결과(가장 최근 요청의 끝난 검토). 없으면 null. 04가 승인 조건을 볼 때 쓴다. */
    @Override
    public ConfirmedResult getConfirmedResult(long versionId) {
        ConfirmedResult result = getStoredResult(versionId);
        if (result == null) {
            return null;
        }
        ReviewRequest request = reviews.getById(result.getRequestId());
        RiskAssessment risk = reviews.getRisk(versionId, request.getAssessmentSeq());
        if (risk == null) {
            return result;
        }
        GateStrategy strategy = query.getPolicy(risk.getPolicyVersion()).selectFor(risk);
        List<Evaluation> evaluations = getStoredEvaluations(request.getRequestId());
        int score = evaluations.stream().filter(Objects::nonNull).mapToInt(Evaluation::getScore).sum();
        boolean critical = evaluations.stream().anyMatch(item -> item != null && item.isCritical());
        Map<Long, Boolean> checked = getStoredChecks(result.getReviewId());
        List<ChecklistItem> required = reviews.getChecklistItems().stream().filter(ChecklistItem::isRequired).toList();
        long done = required.stream().filter(item -> checked.getOrDefault(item.getItemId(), false)).count();
        String summary = "%d/%d점 (기준 %d점) · 치명 오류 %s · 체크리스트 %d/%d".formatted(
                score, strategy.getMaxScore(), strategy.getMinScore(), critical ? "있음" : "없음", done, required.size());
        return new ConfirmedResult(result.getReviewId(), result.getRequestId(), result.getVersionId(),
                result.getReviewerId(), result.getDecision(), result.getReviewDigest(), summary);
    }

    private ConfirmedResult getStoredResult(long versionId) {
        ReviewRequest request = reviews.getLatestRequest(versionId);
        if (request == null) {
            return null;
        }
        Review review = reviews.getReview(request.getRequestId());
        Feedback feedback = review == null ? null : reviews.getFeedback(review.getReviewId());
        if (review == null || review.getState() != ReviewState.COMPLETED || feedback == null) {
            return null;
        }
        return new ConfirmedResult(review.getReviewId(), request.getRequestId(), versionId, request.getReviewerId(), feedback.getDecision(),
                review.getReviewDigest());
    }

    /**
     * 그 버전이 검토를 통과했는가. 판정이 PASS이고, 저장된 평가 · 체크가 등급별 기준을 지금도 만족하고(치명 오류 없음,
     * 체크리스트 전부), 보완 항목이 없어야 한다.
     */
    @Override
    public boolean isPassed(long versionId) {
        ConfirmedResult result = getStoredResult(versionId);
        if (result == null || result.getDecision() != ReviewDecision.PASS) {
            return false;
        }
        ReviewRequest request = reviews.getById(result.getRequestId());
        RiskAssessment risk = reviews.getRisk(versionId, request.getAssessmentSeq());
        List<Evaluation> evaluations = getStoredEvaluations(request.getRequestId());
        Map<Long, Boolean> checked = getStoredChecks(result.getReviewId());
        boolean isAllChecked = reviews.getChecklistItems().stream()
                .allMatch(item -> !item.isRequired() || checked.getOrDefault(item.getItemId(), false));
        return risk != null && query.getPolicy(risk.getPolicyVersion()).judge(risk, evaluations) && isAllChecked
                && reviews.getFeedbackItems(result.getReviewId()).isEmpty();
    }

    /** 그 검토 회차의 보완 요청 항목(번호 순). 02의 재제출이 부른다(2단계 가이드라인 결정 2). */
    @Override
    public List<FeedbackPoint> getFeedbackItems(long reviewId) {
        return reviews.getFeedbackItems(reviewId).stream()
                .map(item -> new FeedbackPoint(item.getFeedbackItemId(), item.getTargetSection(), item.getContent()))
                .toList();
    }

    private List<Evaluation> getStoredEvaluations(long requestId) {
        List<Evaluation> evaluations = new ArrayList<>();
        for (Challenge challenge : reviews.getChallenges(requestId)) {
            ChallengeResponse response = reviews.getResponse(challenge.getChallengeId());
            evaluations.add(response == null ? null : reviews.getEvaluation(response.getResponseId()));
        }
        return evaluations;
    }

    private Map<Long, Boolean> getStoredChecks(long reviewId) {
        Map<Long, Boolean> checks = new HashMap<>();
        for (ReviewCheck check : reviews.getChecks(reviewId)) {
            checks.put(check.getItemId(), check.isChecked());
        }
        return checks;
    }

    /** 지정 검토자가 아니거나 작성자 본인이면 403. */
    private static void setReviewer(long userId, ReviewRequest request, ReviewTarget target) {
        if (userId != request.getReviewerId() || userId == target.getAuthorId()) {
            throw ApiException.forbidden(REVIEWER_ONLY);
        }
    }

    private static boolean isFileIntact(ReviewTarget target) {
        return target.getFileHash() != null && target.getFileHash().equals(target.getCurrentFileHash());
    }

    /**
     * 본문의 평가를 과제 순서대로 엔티티로 바꾼다. 과제의 답변이 없거나 평가가 비었거나 형식이 틀리면 그 자리는 null.
     */
    private List<Evaluation> getEvaluations(List<Challenge> challenges, ReviewForm form) {
        Map<Long, ReviewForm.EvaluationInput> inputs = getEvaluationInputs(form);
        List<Evaluation> evaluations = new ArrayList<>();
        for (Challenge challenge : challenges) {
            ReviewForm.EvaluationInput input = inputs.get(challenge.getChallengeId());
            ChallengeResponse response = reviews.getResponse(challenge.getChallengeId());
            boolean isValid = input != null && response != null && input.getScore() != null
                    && input.getScore() >= 0 && input.getScore() <= GateStrategy.MAX_SCORE_PER_TASK
                    && input.getReason() != null && !input.getReason().isBlank() && input.getReason().length() <= TEXT_MAX;
            evaluations.add(isValid
                    ? new Evaluation(response.getResponseId(), input.getScore(), input.getReason().trim(), Boolean.TRUE.equals(input.getCritical()))
                    : null);
        }
        return evaluations;
    }

    private static Map<Long, ReviewForm.EvaluationInput> getEvaluationInputs(ReviewForm form) {
        Map<Long, ReviewForm.EvaluationInput> inputs = new HashMap<>();
        if (form != null && form.getEvaluations() != null) {
            for (ReviewForm.EvaluationInput input : form.getEvaluations()) {
                if (input != null && input.getChallengeId() != null) {
                    inputs.put(input.getChallengeId(), input);
                }
            }
        }
        return inputs;
    }

    private static Map<Long, Boolean> getChecks(List<ChecklistItem> items, ReviewForm form) {
        Map<Long, Boolean> inputs = new HashMap<>();
        if (form != null && form.getChecks() != null) {
            for (ReviewForm.CheckInput input : form.getChecks()) {
                if (input != null && input.getItemId() != null) {
                    inputs.put(input.getItemId(), Boolean.TRUE.equals(input.getChecked()));
                }
            }
        }
        Map<Long, Boolean> checks = new LinkedHashMap<>();
        for (ChecklistItem item : items) {
            checks.put(item.getItemId(), inputs.getOrDefault(item.getItemId(), false));
        }
        return checks;
    }

    /** 검토 통과를 막는 이유(docs/api.md 5.11의 fields 키 → 문장). 비어 있으면 통과할 수 있다. 확장 프로그램 1.1.0의 getReviewBlockers와 같은 규칙. */
    static Map<String, String> getReviewBlockers(GateStrategy strategy, List<Evaluation> evaluations, List<ChecklistItem> items,
            Map<Long, Boolean> checks, String memo) {
        Map<String, String> blockers = new LinkedHashMap<>();
        if (evaluations.size() != strategy.getKinds().size() || evaluations.contains(null)) {
            blockers.put("evaluations", EVALUATIONS_REQUIRED);
        } else {
            int total = evaluations.stream().mapToInt(Evaluation::getScore).sum();
            if (total < strategy.getMinScore()) {
                blockers.put("score", "통과하려면 " + strategy.getMaxScore() + "점 중 " + strategy.getMinScore() + "점 이상이어야 해요 (위험 "
                        + RiskService.LEVEL_LABEL.get(strategy.getLevel()) + ").");
            }
            if (evaluations.stream().anyMatch(Evaluation::isCritical)) {
                blockers.put("critical", CRITICAL_FOUND);
            }
        }
        if (items.isEmpty() || items.stream().anyMatch(item -> !Boolean.TRUE.equals(checks.get(item.getItemId())))) {
            blockers.put("checks", CHECKS_REQUIRED);
        }
        if (memo == null || memo.isBlank() || memo.length() > TEXT_MAX) {
            blockers.put("memo", MEMO_REQUIRED);
        }
        return blockers;
    }

    /** "총점/만점 · 치명 오류 없음(있음)" (열린 항목 5의 결정) */
    static String getEvaluationSummary(int total, int maxScore, List<Evaluation> evaluations) {
        boolean isCritical = evaluations.stream().anyMatch(e -> e != null && e.isCritical());
        return total + "/" + maxScore + "점 · 치명 오류 " + (isCritical ? "있음" : "없음");
    }

    /**
     * 검토 내용 전체의 SHA-256 (REVIEW.review_digest). 확장 프로그램 1.1.0의 setReviewDigest와 같은 구성을 키 정렬 JSON으로:
     * versionId, fileHash, answers, evaluations, checks, memo, decision, feedbackItems.
     */
    String getReviewDigest(ReviewTarget target, List<Challenge> challenges, List<Evaluation> evaluations, List<ChecklistItem> items,
            Map<Long, Boolean> checks, String memo, ReviewDecision decision, List<FeedbackItem> feedbackItems) {
        List<Object> answers = new ArrayList<>();
        for (Challenge challenge : challenges) {
            ChallengeResponse response = reviews.getResponse(challenge.getChallengeId());
            answers.add(response == null ? null : response.getAnswer());
        }
        List<Object> evaluationRows = new ArrayList<>();
        for (Evaluation evaluation : evaluations) {
            if (evaluation == null) {
                evaluationRows.add(null);
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("score", evaluation.getScore());
            row.put("reason", evaluation.getReason());
            row.put("critical", evaluation.isCritical());
            evaluationRows.add(row);
        }
        List<Object> checkRows = new ArrayList<>();
        for (ChecklistItem item : items) {
            checkRows.add(checks.get(item.getItemId()));
        }
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("versionId", target.getVersionId());
        content.put("fileHash", target.getFileHash());
        content.put("answers", answers);
        content.put("evaluations", evaluationRows);
        content.put("checks", checkRows);
        content.put("memo", memo);
        content.put("decision", decision);
        List<Object> itemRows = new ArrayList<>();
        for (FeedbackItem item : feedbackItems) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("targetSection", item.getTargetSection());
            row.put("content", item.getContent());
            itemRows.add(row);
        }
        content.put("feedbackItems", itemRows);
        return HashTool.getTextSha256(CanonicalJson.getCanonical(content));
    }
}
