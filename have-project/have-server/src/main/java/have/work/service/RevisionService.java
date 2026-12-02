package have.work.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import have.auth.AuthAction;
import have.auth.IAuthorization;
import have.common.ApiException;
import have.common.HashTool;
import have.common.code.EvidenceType;
import have.common.code.RevisionState;
import have.common.code.WorkStatus;
import have.persistence.FileStore;
import have.persistence.work.RevisionRepository;
import have.persistence.work.WorkRepository;
import have.review.FeedbackPoint;
import have.review.IReviewResult;
import have.work.model.AiDisclosure;
import have.work.model.AiToolUsage;
import have.work.model.Contribution;
import have.work.model.EvidenceItem;
import have.work.model.FeedbackResponse;
import have.work.model.Revision;
import have.work.model.Work;
import have.work.model.WorkVersion;
import have.work.status.WorkStatusSubject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 수정 회차를 다루는 서비스 (02 Work · IWorkAPI, 클래스 v3 서비스 RevisionService). 담당 A.
 * 수정 회차 만들기(A17, IWorkVersion.createRevision)와 수정본 재제출(UC05, A14: resubmit · isAllResolved · isBasisChanged).
 * 보완 항목은 03의 데이터라 IReviewResult.getFeedbackItems로 얻는다(2단계 결정 2). 새 버전의 검토 요청은 03의 ReReviewObserver가 만든다(결정 6).
 */
@Service
public class RevisionService {

    /** 수정 요청(검토 중)과 반려(승인 대기)를 받을 수 있는 상태. 검토 대기는 IWorkVersion.createRevision의 계약대로 함께 받는다 */
    private static final Set<WorkStatus> REVISABLE = EnumSet.of(WorkStatus.REVIEW_PENDING, WorkStatus.IN_REVIEW, WorkStatus.APPROVAL_PENDING);

    static final String NOT_RESUBMITTABLE = "수정 요청을 받은 버전만 재제출할 수 있어요.";
    static final String RESPONSES_REQUIRED = "모든 피드백 항목에 반영 여부와 답변을 입력해 주세요.";
    static final String REJECTION_RESPONSE_REQUIRED = "반려 사유에 대한 답변을 2,000자 이내로 입력해 주세요.";
    static final String CHANGE_NOTE_REQUIRED = "변경 요약을 2,000자 이내로 입력해 주세요.";

    /** AUDIT_EVENT.reason의 길이 */
    private static final int REASON_MAX = 2000;

    /** "오늘"을 정하는 시간대 */
    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    private final WorkRepository works;
    private final RevisionRepository revisions;
    private final FileStore fileStore;
    private final WorkStatusSubject subject;
    private final IAuthorization authorization;
    private final IReviewResult reviewResult;
    private final Clock clock;

    /** 03의 IReviewResult 구현은 02의 IWorkVersion을 쓰므로, 빈이 서로를 기다리지 않게 나중에 연결한다(@Lazy) */
    @Autowired
    public RevisionService(WorkRepository works, RevisionRepository revisions, FileStore fileStore, WorkStatusSubject subject,
            IAuthorization authorization, @Lazy IReviewResult reviewResult) {
        this(works, revisions, fileStore, subject, authorization, reviewResult, Clock.systemUTC());
    }

    /** 시각을 고정해 테스트할 때 쓴다 */
    RevisionService(WorkRepository works, RevisionRepository revisions, FileStore fileStore, WorkStatusSubject subject,
            IAuthorization authorization, IReviewResult reviewResult, Clock clock) {
        this.works = works;
        this.revisions = revisions;
        this.fileStore = fileStore;
        this.subject = subject;
        this.authorization = authorization;
        this.reviewResult = reviewResult;
        this.clock = clock;
    }

    /**
     * 수정 회차(REVISION, OPEN) 한 행을 만들고 번호를 돌려준다. A17, IWorkVersion.createRevision의 구현.
     * 03의 수정 요청(B13)은 reviewId를, 04의 반려(C14)는 caseId를 넘긴다. 부르는 쪽이 이어서 setWorkStatus(…, REVISION_REQUIRED, 사유)를 부른다.
     *
     * @param versionId 수정 대상 버전 ID
     * @param reviewId 검토 회차 ID (반려일 때는 {@code null})
     * @param caseId 승인 건 ID (검토 수정 요청일 때는 {@code null})
     * @param dueDate 보완 기한 (선택)
     * @return 생성된 수정 회차 ID
     */
    @Transactional
    public long createRevision(long versionId, Long reviewId, Long caseId, LocalDate dueDate) {
        if ((reviewId == null) == (caseId == null)) {
            throw ApiException.badRequest("수정 회차는 검토 회차와 승인 건 중 하나로만 만들 수 있어요.");
        }
        WorkVersion version = works.getVersion(versionId);
        if (version == null) {
            throw ApiException.notFound("결과물 버전을 찾을 수 없어요.");
        }
        if (!REVISABLE.contains(version.getStatus())) {
            throw ApiException.conflict("검토 중이거나 승인 대기인 버전만 수정을 요청할 수 있어요.");
        }
        if (revisions.getByVersion(versionId) != null || (reviewId != null && revisions.getByReview(reviewId) != null)
                || (caseId != null && revisions.getByCase(caseId) != null)) {
            throw ApiException.conflict("이미 수정 회차가 열려 있어요.");
        }
        Revision saved = revisions.save(new Revision(null, versionId, reviewId, caseId, null, RevisionState.OPEN, dueDate, "", ""));
        return saved.getRevisionId();
    }

    /**
     * 그 버전이 받은 수정 회차의 응답 모양 (docs/api.md 2.2의 revisionRound). 없으면 null. 기한이 지났는데 제출하지 않았으면 EXPIRED로 계산한다.
     *
     * @param versionId 결과물 버전 ID
     * @return 수정 회차 상세, 없으면 {@code null}
     */
    public RevisionRoundDetail getRevisionRound(long versionId) {
        Revision round = revisions.getByVersion(versionId);
        if (round == null) {
            return null;
        }
        boolean expired = round.getState() != RevisionState.SUBMITTED && round.getDueDate() != null
                && round.getDueDate().isBefore(LocalDate.now(clock.withZone(ZONE)));
        return new RevisionRoundDetail(round.getRevisionId(), round.getReviewId() != null ? "REVIEW" : "REJECTION",
                expired ? RevisionState.EXPIRED : round.getState(), round.getDueDate(), round.getChangeNote(), round.getResponse(),
                round.getSubmittedVersionId());
    }

    /**
     * 재제출로 생긴 버전이면 그 직전 버전의 ID, 아니면 null (IWorkVersion.getBaseVersionId의 구현, 묶음 5).
     *
     * @param versionId 재제출로 생성된 버전 ID
     * @return 직전 버전 ID, 재제출 버전이 아니면 {@code null}
     */
    public Long getBaseVersionId(long versionId) {
        Revision round = revisions.getBySubmittedVersion(versionId);
        return round == null ? null : round.getVersionId();
    }

    /**
     * 수정본 재제출 (UC05, A14 · IWorkAPI.resubmit, docs/api.md 4.7). 작성자만, 최신 버전이 REVISION_REQUIRED일 때만.
     * 한 트랜잭션으로: 파일 저장 → 새 버전 v(N+1)을 DRAFT로 → AI 신고와 근거자료를 이어받거나 새로 저장 → 보완 항목 답변 →
     * 수정 회차를 SUBMITTED로 → 근거가 그대로면 REVIEW_PENDING, 바뀌었으면 CHALLENGE_PENDING(isBasisChanged).
     * 이전 버전과 그 검토 기록은 그대로 남는다. 기여 기록은 이어받는다.
     *
     * @param ownerId 요청한 작성자 사용자 ID
     * @param workId 작업 ID
     * @param file 새로 제출하는 PDF 파일
     * @param request 변경 요약, 피드백 답변, 선택적 근거 수정 요청 본문
     * @param evidenceFiles 근거 수정 시 함께 올리는 추가 파일 목록
     * @return 생성된 새 버전 상세와 근거 변경 여부
     */
    @Transactional
    public ResubmitResult resubmit(long ownerId, long workId, VersionFile file, ResubmitRequest request, List<VersionFile> evidenceFiles) {
        ResubmitRequest form = request == null ? new ResubmitRequest() : request;
        Work work = works.getWork(workId);
        if (work == null) {
            throw ApiException.notFound("작업을 찾을 수 없어요.");
        }
        if (!authorization.isAuthorized(ownerId, workId, AuthAction.EDIT_WORK)) {
            throw ApiException.forbidden("작성자만 수정본을 재제출할 수 있어요.");
        }
        WorkVersion base = works.getLatestVersion(workId);
        Revision round = base == null ? null : revisions.getByVersion(base.getVersionId());
        if (round == null || base.getStatus() != WorkStatus.REVISION_REQUIRED) {
            throw ApiException.conflict(NOT_RESUBMITTABLE);
        }
        String name = WorkFileKey.getSafeName(file == null ? null : file.getFileName());
        byte[] content = file == null ? null : file.getContent();
        VersionService.isValidFile(name, content);
        String fileHash = HashTool.getSha256(content);
        if (form.getFileHash() != null && !form.getFileHash().equalsIgnoreCase(fileHash)) {
            throw ApiException.badRequest("파일이 전송 중에 바뀌었어요. 다시 선택해 주세요.");
        }
        if (base.getFileHash().equals(fileHash)) {
            throw ApiException.conflict("직전 버전과 같은 파일이에요. 수정한 파일을 선택해 주세요.");
        }
        if (!TextRules.isText(form.getChangeNote(), 2000)) {
            throw ApiException.badRequest(CHANGE_NOTE_REQUIRED, Map.of("changeNote", CHANGE_NOTE_REQUIRED));
        }
        List<FeedbackPoint> items = round.getReviewId() == null ? List.of() : reviewResult.getFeedbackItems(round.getReviewId());
        if (!isAllResolved(round, items, form)) {
            throw round.getReviewId() == null
                    ? ApiException.badRequest(REJECTION_RESPONSE_REQUIRED, Map.of("response", REJECTION_RESPONSE_REQUIRED))
                    : ApiException.badRequest(RESPONSES_REQUIRED, Map.of("responses", RESPONSES_REQUIRED));
        }

        DisclosureRequest baseDisclosure = getDisclosure(base.getVersionId());
        List<EvidenceItem> baseEvidences = works.getEvidences(base.getVersionId());
        DisclosureRequest disclosure = form.getBasis() == null ? baseDisclosure : getValidDisclosure(form.getBasis());
        Map<String, VersionFile> filesByHash = getFilesByHash(evidenceFiles);
        List<EvidenceItem> evidences = form.getBasis() == null ? baseEvidences
                : getValidEvidences(form.getBasis(), baseEvidences, filesByHash);
        boolean changed = isBasisChanged(baseDisclosure, baseEvidences, disclosure, evidences);

        int versionNo = base.getVersionNo() + 1;
        List<String> keys = new ArrayList<>();
        try {
            String key = setFile(keys, WorkFileKey.getVersionKey(workId, versionNo, name), content);
            WorkVersion version = works.saveVersion(new WorkVersion(null, workId, versionNo, fileHash, key, WorkStatus.DRAFT, null,
                    VersionService.getNow(), 0));
            long versionId = version.getVersionId();
            works.saveDisclosure(disclosure.getDisclosure(versionId), disclosure.getToolUsages(versionId));
            for (Contribution row : works.getContributions(base.getVersionId())) {
                works.saveContribution(new Contribution(versionId, row.getRecordId(), row.getStage(), row.getActorType(), row.getNote(),
                        row.getCreatedAt()));
            }
            for (EvidenceItem item : evidences) {
                if (item.getEvidenceId() != null) {
                    works.saveEvidenceLink(versionId, item.getEvidenceId());
                } else if (item.getType() == EvidenceType.SUPPORT_FILE) {
                    VersionFile evidence = filesByHash.get(item.getFileHash());
                    String evidenceKey = setFile(keys, WorkFileKey.getEvidenceKey(workId, versionNo, evidence.getFileName()), evidence.getContent());
                    works.saveEvidence(versionId, new EvidenceItem(null, item.getType(), item.getTitle(), evidenceKey, item.getFileHash()));
                } else {
                    works.saveEvidence(versionId, item);
                }
            }
            Instant now = VersionService.getNow();
            Map<Long, ResubmitRequest.FeedbackAnswer> answers = getAnswers(form);
            for (FeedbackPoint item : items) {
                ResubmitRequest.FeedbackAnswer answer = answers.get(item.getFeedbackItemId());
                revisions.saveFeedbackResponse(new FeedbackResponse(item.getFeedbackItemId(), answer.getApplied(), answer.getResponse().trim(), now));
            }
            round.setState(RevisionState.SUBMITTED);
            round.setSubmittedVersionId(versionId);
            round.setChangeNote(form.getChangeNote().trim());
            round.setResponse(TextRules.getTrimmed(form.getResponse()));
            revisions.save(round);
            subject.setWorkStatus(workId, changed ? WorkStatus.CHALLENGE_PENDING : WorkStatus.REVIEW_PENDING,
                    getReason(base.getVersionNo(), round, items.size(), changed));
            return new ResubmitResult(versionId, changed);
        } catch (RuntimeException e) {
            keys.forEach(fileStore::delete);
            throw e;
        }
    }

    /**
     * 모든 피드백에 답했는가 (클래스 v3 RevisionService.isAllResolved).
     * 수정 요청으로 열린 회차는 보완 항목 전부에 반영 여부와 답변(1 ~ 1,000자), 반려로 열린 회차는 항목 답변 없이 답변(1 ~ 2,000자)이 있어야 한다.
     */
    static boolean isAllResolved(Revision round, List<FeedbackPoint> items, ResubmitRequest form) {
        if (round.getReviewId() == null) {
            return (form.getResponses() == null || form.getResponses().isEmpty()) && TextRules.isText(form.getResponse(), 2000);
        }
        if (!TextRules.isShortText(form.getResponse(), 2000)) {
            return false;
        }
        Map<Long, ResubmitRequest.FeedbackAnswer> answers = getAnswers(form);
        for (FeedbackPoint item : items) {
            ResubmitRequest.FeedbackAnswer answer = answers.get(item.getFeedbackItemId());
            if (answer == null || answer.getApplied() == null || !TextRules.isText(answer.getResponse(), 1000)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 근거가 직전 버전과 다른가 (클래스 v3 RevisionService.isBasisChanged, 확장 프로그램 model.getBasisKey와 같은 규칙).
     * AI 사용 신고(사용 여부 · 도구 · 사용 방식 · 범위)와 근거자료의 유형 · 주소 · 파일 해시를 본다. 제목과 순서는 보지 않는다.
     */
    static boolean isBasisChanged(DisclosureRequest before, List<EvidenceItem> beforeEvidences, DisclosureRequest after,
            List<EvidenceItem> afterEvidences) {
        return !getDisclosureKey(before).equals(getDisclosureKey(after)) || !getEvidenceKeys(beforeEvidences).equals(getEvidenceKeys(afterEvidences));
    }

    private static List<String> getDisclosureKey(DisclosureRequest disclosure) {
        if (Boolean.TRUE.equals(disclosure.getNoAiUsed())) {
            return List.of("none");
        }
        List<String> key = new ArrayList<>();
        for (AiToolUsage tool : disclosure.getToolUsages(0)) {
            List<String> methods = new ArrayList<>(Arrays.asList(tool.getUsageMethod().split("\\s*,\\s*")));
            methods.sort(null);
            key.add(tool.getToolName() + "\n" + tool.getModelName() + "\n" + String.join(",", methods));
        }
        key.sort(null);
        key.add(TextRules.getTrimmed(disclosure.getUsageScope()));
        return key;
    }

    private static List<String> getEvidenceKeys(List<EvidenceItem> evidences) {
        List<String> keys = new ArrayList<>();
        for (EvidenceItem item : evidences) {
            // 파일 근거의 uri는 내부 저장 키라 비교하지 않는다
            String uri = item.getType() == EvidenceType.SUPPORT_FILE ? "" : TextRules.getTrimmed(item.getUri());
            keys.add(item.getType() + "|" + uri + "|" + (item.getFileHash() == null ? "" : item.getFileHash()));
        }
        keys.sort(null);
        return keys;
    }

    /** 버전에 고정된 AI 사용 신고 */
    private DisclosureRequest getDisclosure(long versionId) {
        AiDisclosure disclosure = works.getDisclosure(versionId);
        if (disclosure == null) {
            throw new IllegalStateException("직전 버전의 AI 사용 신고가 없습니다: 버전 " + versionId);
        }
        return DisclosureRequest.getFromCopy(disclosure, works.getTools(versionId));
    }

    private static DisclosureRequest getValidDisclosure(ResubmitRequest.Basis basis) {
        DisclosureRequest disclosure = basis.getAiDisclosure() == null ? new DisclosureRequest() : basis.getAiDisclosure();
        Map<String, String> errors = disclosure.getErrors();
        if (!errors.isEmpty()) {
            throw ApiException.badRequest(errors.values().iterator().next(), errors);
        }
        return disclosure;
    }

    /** 새 버전에 이을 근거자료. evidenceId가 있으면 직전 버전의 것, 없으면 아직 저장하지 않은 새 근거(evidenceId null) */
    private static List<EvidenceItem> getValidEvidences(ResubmitRequest.Basis basis, List<EvidenceItem> baseEvidences,
            Map<String, VersionFile> filesByHash) {
        Map<Long, EvidenceItem> known = new LinkedHashMap<>();
        for (EvidenceItem item : baseEvidences) {
            known.put(item.getEvidenceId(), item);
        }
        List<EvidenceItem> items = new ArrayList<>();
        List<ResubmitRequest.EvidenceInput> inputs = basis.getEvidences() == null ? List.of() : basis.getEvidences();
        for (int i = 0; i < inputs.size(); i++) {
            ResubmitRequest.EvidenceInput input = inputs.get(i) == null ? new ResubmitRequest.EvidenceInput() : inputs.get(i);
            int index = i + 1;
            if (input.getEvidenceId() != null) {
                EvidenceItem item = known.remove(input.getEvidenceId());
                if (item == null) {
                    String message = "근거자료 " + index + "을 직전 버전에서 찾을 수 없어요.";
                    throw ApiException.badRequest(message, Map.of("evidences[" + i + "]", message));
                }
                items.add(item);
                continue;
            }
            EvidenceType type = EvidenceService.getValidType(input, index);
            if (type == EvidenceType.SUPPORT_FILE) {
                String hash = input.getFileHash() == null ? "" : input.getFileHash().toLowerCase();
                VersionFile file = filesByHash.get(hash);
                EvidenceService.isValidSupportFile(file == null ? null : file.getContent(), index);
                items.add(new EvidenceItem(null, type, input.getTitle().trim(), null, hash));
            } else {
                items.add(new EvidenceItem(null, type, input.getTitle().trim(), EvidenceService.getValidUri(type, input, index), null));
            }
        }
        return items;
    }

    private static Map<String, VersionFile> getFilesByHash(List<VersionFile> files) {
        Map<String, VersionFile> byHash = new HashMap<>();
        if (files != null) {
            for (VersionFile file : files) {
                byHash.put(HashTool.getSha256(file.getContent()), file);
            }
        }
        return byHash;
    }

    private static Map<Long, ResubmitRequest.FeedbackAnswer> getAnswers(ResubmitRequest form) {
        Map<Long, ResubmitRequest.FeedbackAnswer> answers = new HashMap<>();
        if (form.getResponses() != null) {
            for (ResubmitRequest.FeedbackAnswer answer : form.getResponses()) {
                if (answer != null && answer.getFeedbackItemId() != null) {
                    answers.put(answer.getFeedbackItemId(), answer);
                }
            }
        }
        return answers;
    }

    private String setFile(List<String> keys, String key, byte[] content) {
        fileStore.put(key, content);
        keys.add(key);
        VersionService.deleteOnRollback(fileStore, key);
        return key;
    }

    /** RESUBMIT 이력의 사유 (2단계 결정 5) */
    private static String getReason(int baseNo, Revision round, int itemCount, boolean changed) {
        String answered = round.getReviewId() == null ? " 반려 사유 답변 · " : " 피드백 " + itemCount + "건 답변 · ";
        String suffix = changed ? " · 근거 변경 → 이해 확인 다시" : "";
        String prefix = "v" + baseNo + answered;
        int room = REASON_MAX - prefix.length() - suffix.length();
        String note = round.getChangeNote();
        return prefix + (note.length() <= room ? note : note.substring(0, room - 1) + "…") + suffix;
    }
}
