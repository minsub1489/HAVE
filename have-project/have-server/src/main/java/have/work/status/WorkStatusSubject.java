package have.work.status;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import have.auth.IAuthorization;
import have.auth.User;
import have.common.ApiException;
import have.common.code.MemberRole;
import have.common.code.WorkStatus;
import have.persistence.work.RevisionRepository;
import have.persistence.work.WorkRepository;
import have.work.model.Work;
import have.work.model.WorkVersion;

import org.springframework.stereotype.Component;

/**
 * 옵서버 패턴의 ConcreteSubject. 작업 버전 상태를 바꾸는 유일한 지점이다 (IWorkVersion.setWorkStatus의 구현). 담당 A, 항목 A7.
 * <ol>
 *   <li>작업의 최신 버전을 읽고, 상태 다이어그램 ①에 있는 전이인지 검사한다(아니면 409).</li>
 *   <li>상태와 잠금 번호(revision + 1)를 저장하고 StatusChange를 만든 뒤 notifyObservers()를 부른다. 모두 호출한 서비스의 트랜잭션 안이다.</li>
 *   <li>StatusChange의 받는 사람: 작성자는 WORK.owner_id, 검토자 · 최종 승인자는 IAuthorization.getMembers의 한 사람(없으면 null).
 *       03의 requestReview가 검토자를 지정한 다음에 부르므로, 같은 트랜잭션 안에서 새 지정이 보인다(가이드라인 5.4).</li>
 *   <li>lastChange가 필드 하나라 동시에 온 두 요청의 내용이 섞이지 않도록 setWorkStatus를 동기화한다.</li>
 * </ol>
 * 새 버전(버전 등록 · 재제출)은 서비스가 버전을 DRAFT로 저장한 뒤 이것을 불러 첫 상태로 옮긴다.
 * 그래서 DRAFT에서 나가는 전이를 "새 버전"으로 보고 직전 버전을 함께 알린다.
 */
@Component
public class WorkStatusSubject extends Subject {

    /** 상태 다이어그램 ①의 전이 (DRAFT에서 나가는 전이는 isAllowed에서 따로 본다) */
    private static final Map<WorkStatus, Set<WorkStatus>> TRANSITIONS = new EnumMap<>(WorkStatus.class);

    static {
        TRANSITIONS.put(WorkStatus.SUBMITTED, EnumSet.of(WorkStatus.CHALLENGE_PENDING));
        TRANSITIONS.put(WorkStatus.CHALLENGE_PENDING, EnumSet.of(WorkStatus.REVIEW_PENDING, WorkStatus.SUBMITTED));
        TRANSITIONS.put(WorkStatus.REVIEW_PENDING, EnumSet.of(WorkStatus.IN_REVIEW, WorkStatus.SUBMITTED));
        TRANSITIONS.put(WorkStatus.IN_REVIEW, EnumSet.of(WorkStatus.APPROVAL_PENDING, WorkStatus.REVISION_REQUIRED));
        TRANSITIONS.put(WorkStatus.APPROVAL_PENDING, EnumSet.of(WorkStatus.APPROVED, WorkStatus.REVISION_REQUIRED));
        TRANSITIONS.put(WorkStatus.REVISION_REQUIRED, EnumSet.noneOf(WorkStatus.class));
        TRANSITIONS.put(WorkStatus.APPROVED, EnumSet.noneOf(WorkStatus.class));
    }

    static final String NOT_ALLOWED = "지금 상태에서는 할 수 없는 일이에요. 화면을 새로 고쳐 주세요.";

    private final WorkRepository works;
    private final RevisionRepository revisions;
    private final IAuthorization authorization;
    private StatusChange lastChange;

    public WorkStatusSubject(WorkRepository works, RevisionRepository revisions, IAuthorization authorization) {
        this.works = works;
        this.revisions = revisions;
        this.authorization = authorization;
    }

    public void setWorkStatus(long workId, WorkStatus status) {
        setWorkStatus(workId, status, null);
    }

    /** 사유(취소 · 수정 요청 · 반려 등)를 StatusChange에 실어 옵서버에 전달한다. */
    public synchronized void setWorkStatus(long workId, WorkStatus status, String reason) {
        Work work = works.getWork(workId);
        if (work == null) {
            throw ApiException.notFound("작업을 찾을 수 없어요.");
        }
        WorkVersion version = works.getLatestVersion(workId);
        if (version == null) {
            throw ApiException.conflict(NOT_ALLOWED);
        }
        WorkStatus from = version.getStatus();
        boolean newVersion = from == WorkStatus.DRAFT;
        WorkVersion previous = newVersion ? getPreviousVersion(version) : null;
        if (!isAllowed(from, status, previous)) {
            throw ApiException.conflict(NOT_ALLOWED);
        }

        version.setStatus(status);
        version.setRevision(version.getRevision() + 1);
        works.saveVersion(version);

        // 재제출로 생긴 버전에서는 첫 전이뿐 아니라 이후 전이에서도 참이다(2단계 결정 4)
        boolean resubmission = newVersion ? previous != null && previous.getStatus() == WorkStatus.REVISION_REQUIRED
                : revisions.getBySubmittedVersion(version.getVersionId()) != null;
        lastChange = new StatusChange(workId, version.getVersionId(), version.getVersionNo(), newVersion ? null : from, status,
                authorization.getCurrentUser().getUserId(), newVersion, previous == null ? null : previous.getVersionId(),
                resubmission, work.getOwnerId(), getMemberId(workId, MemberRole.REVIEWER), getMemberId(workId, MemberRole.APPROVER),
                reason);
        notifyObservers();
    }

    /** 방금 일어난 상태 변경. 옵서버가 update 안에서 읽는다 */
    public StatusChange getState() {
        return lastChange;
    }

    /**
     * 상태 다이어그램 ①의 전이인가.
     * DRAFT(방금 저장한 새 버전)에서는 첫 버전 · 승인 뒤 새 버전이면 SUBMITTED로(UC02),
     * 수정 요청을 받은 버전의 재제출이면 CHALLENGE_PENDING · REVIEW_PENDING으로(UC05, 시작 선택점 C0) 갈 수 있다.
     */
    static boolean isAllowed(WorkStatus from, WorkStatus to, WorkVersion previous) {
        if (from == WorkStatus.DRAFT) {
            WorkStatus before = previous == null ? null : previous.getStatus();
            if (to == WorkStatus.SUBMITTED) {
                return before == null || before == WorkStatus.APPROVED;
            }
            if (to == WorkStatus.CHALLENGE_PENDING || to == WorkStatus.REVIEW_PENDING) {
                return before == WorkStatus.REVISION_REQUIRED;
            }
            return false;
        }
        return TRANSITIONS.getOrDefault(from, Set.of()).contains(to);
    }

    private WorkVersion getPreviousVersion(WorkVersion version) {
        WorkVersion previous = null;
        for (WorkVersion v : works.getVersions(version.getWorkId())) {
            if (v.getVersionNo() < version.getVersionNo()) {
                previous = v;
            }
        }
        return previous;
    }

    private Long getMemberId(long workId, MemberRole role) {
        List<User> members = authorization.getMembers(workId, role);
        return members.isEmpty() ? null : members.get(0).getUserId();
    }
}
