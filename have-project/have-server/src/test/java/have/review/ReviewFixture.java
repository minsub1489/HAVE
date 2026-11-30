package have.review;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import have.audit.IAuditLog;
import have.auth.AuthorizationPolicy;
import have.auth.TokenService;
import have.auth.User;
import have.common.code.MemberRole;
import have.common.code.WorkStatus;
import have.persistence.StubPersistence;
import have.persistence.TableMapping;
import have.persistence.auth.UserMapping;
import have.persistence.auth.UserRepository;
import have.persistence.auth.WorkMemberMapping;
import have.persistence.review.ChallengeMapping;
import have.persistence.review.ChallengeResponseMapping;
import have.persistence.review.ChecklistItemMapping;
import have.persistence.review.EvaluationMapping;
import have.persistence.review.FeedbackItemMapping;
import have.persistence.review.FeedbackMapping;
import have.persistence.review.GatePolicyMapping;
import have.persistence.review.ReviewCheckMapping;
import have.persistence.review.ReviewMapping;
import have.persistence.review.ReviewRepository;
import have.persistence.review.ReviewRequestMapping;
import have.persistence.review.RiskAssessmentMapping;
import have.review.service.ReviewQuery;
import have.work.IWorkVersion;
import have.work.ReviewTarget;

/**
 * 03 Review 테스트의 공통 준비. 저장은 StubPersistence에 B의 대응을 모두 넣어 쓰고,
 * A의 IWorkVersion과 D의 IAuditLog · TokenService는 Mockito로 대신한다(가이드라인 5.3).
 * IWorkVersion 대역은 버전의 상태를 기억해, setWorkStatus로 바꾼 상태가 다음 getReviewTarget에 보이게 한다.
 * 작업 12의 작성자는 1(김하늘). 시드 계정 1~5를 쓴다.
 */
public class ReviewFixture {

    public static final long WORK = 12L;
    public static final long AUTHOR = 1L;
    public static final long REVIEWER = 2L;
    public static final long OTHER_REVIEWER = 3L;
    public static final long APPROVER = 4L;
    public static final long OTHER_APPROVER = 5L;
    public static final String FILE_HASH = "9f".repeat(32);

    /** 테스트의 "지금": 2026-11-30 14:00 KST */
    public static final Instant NOW = Instant.parse("2026-11-30T05:00:00Z");
    public static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    public static final LocalDate TODAY = LocalDate.of(2026, 11, 30);

    public final StubPersistence store;
    public final UserRepository users;
    public final ReviewRepository reviews;
    public final TokenService tokens = mock(TokenService.class);
    public final IWorkVersion works = mock(IWorkVersion.class);
    public final IAuditLog auditLog = mock(IAuditLog.class);
    public final AuthorizationPolicy authorization;
    public final ReviewQuery query;

    /** versionId → 버전 정보 */
    private final Map<Long, VersionState> versions = new HashMap<>();

    public ReviewFixture() {
        List<TableMapping<?>> mappings = List.of(new UserMapping(), new WorkMemberMapping(), new GatePolicyMapping(), new RiskAssessmentMapping(),
                new ReviewRequestMapping(), new ChallengeMapping(), new ChallengeResponseMapping(), new EvaluationMapping(), new ReviewMapping(),
                new ChecklistItemMapping(), new ReviewCheckMapping(), new FeedbackMapping(), new FeedbackItemMapping());
        store = new StubPersistence(mappings);
        users = new UserRepository(store);
        for (long id = 1; id <= 5; id++) {
            users.save(new User(id, "사용자" + id, "user" + id + "@have.test", "hash"));
        }
        reviews = new ReviewRepository(store);
        ReviewSeed.putSeed(reviews);
        authorization = new AuthorizationPolicy(users, tokens);
        authorization.addMember(WORK, AUTHOR, MemberRole.AUTHOR);
        query = new ReviewQuery(authorization, reviews);

        when(works.getReviewTarget(anyLong())).thenAnswer(call -> getTarget(call.getArgument(0)));
        when(works.getBaseVersionId(anyLong())).thenReturn(null);
        doAnswer(call -> {
            setStatus(call.getArgument(0), call.getArgument(1));
            return null;
        }).when(works).setWorkStatus(anyLong(), any(WorkStatus.class));
        doAnswer(call -> {
            setStatus(call.getArgument(0), call.getArgument(1));
            return null;
        }).when(works).setWorkStatus(anyLong(), any(WorkStatus.class), any());
        setLogin(AUTHOR);
    }

    /** 이 사람으로 로그인한 것으로 둔다 */
    public void setLogin(long userId) {
        when(tokens.getCurrentUserId()).thenReturn(userId);
    }

    /** 작업 12에 버전을 하나 둔다 */
    public void putVersion(long versionId, int versionNo, WorkStatus status) {
        versions.put(versionId, new VersionState(versionNo, status, false));
    }

    public void putVersion(long versionId, int versionNo, WorkStatus status, boolean noAiUsed) {
        versions.put(versionId, new VersionState(versionNo, status, noAiUsed));
    }

    /** 저장된 파일이 바뀐 것으로 둔다(다시 계산한 해시가 다름) */
    public void setFileTampered(long versionId) {
        versions.get(versionId).currentHash = "00".repeat(32);
    }

    public WorkStatus getStatus(long versionId) {
        return versions.get(versionId).status;
    }

    private ReviewTarget getTarget(long versionId) {
        VersionState v = versions.get(versionId);
        if (v == null) {
            throw have.common.ApiException.notFound("버전을 찾을 수 없어요.");
        }
        int latest = versions.values().stream().mapToInt(x -> x.versionNo).max().orElse(v.versionNo);
        return new ReviewTarget(WORK, versionId, v.versionNo, latest, AUTHOR, "HAVE 설계 보고서", "report.pdf", v.status, FILE_HASH,
                v.currentHash, 0, v.noAiUsed);
    }

    /** 작업의 현재 버전(가장 큰 번호)의 상태를 바꾼다 */
    private void setStatus(long workId, WorkStatus status) {
        versions.values().stream().max((a, b) -> Integer.compare(a.versionNo, b.versionNo)).orElseThrow().status = status;
    }

    private static final class VersionState {
        final int versionNo;
        WorkStatus status;
        final boolean noAiUsed;
        String currentHash = FILE_HASH;

        VersionState(int versionNo, WorkStatus status, boolean noAiUsed) {
            this.versionNo = versionNo;
            this.status = status;
            this.noAiUsed = noAiUsed;
        }
    }
}
