package have.work.status;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import have.auth.IAuthorization;
import have.auth.User;
import have.common.ApiException;
import have.common.code.MemberRole;
import have.common.code.WorkStatus;
import have.persistence.StubPersistence;
import have.persistence.work.RevisionRepository;
import have.persistence.work.WorkRepository;
import have.persistence.work.WorkMappings;
import have.work.model.Work;
import have.work.model.WorkVersion;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A7: 상태 다이어그램 ①의 전이 검사, 잠금 번호, StatusChange의 내용, 옵서버 호출. */
class WorkStatusSubjectTest {

    /** 받은 StatusChange를 모아 두는 테스트용 옵서버 */
    static final class RecordingObserver implements WorkStatusObserver {
        final List<StatusChange> changes = new ArrayList<>();

        @Override
        public void update(WorkStatusSubject subject) {
            changes.add(subject.getState());
        }
    }

    WorkRepository works;
    RevisionRepository revisions;
    IAuthorization authorization;
    WorkStatusSubject subject;
    RecordingObserver observer;
    long workId;

    @BeforeEach
    void setUp() {
        StubPersistence persistence = new StubPersistence(WorkMappings.getAll());
        works = new WorkRepository(persistence);
        revisions = new RevisionRepository(persistence);
        authorization = mock(IAuthorization.class);
        when(authorization.getCurrentUser()).thenReturn(new User(1L, "김하늘", "author@have.test", "x"));
        subject = new WorkStatusSubject(works, revisions, authorization);
        observer = new RecordingObserver();
        subject.addObserver(observer);
        workId = works.save(new Work(null, 1L, "HAVE 설계 보고서", null)).getWorkId();
    }

    WorkVersion saveVersion(int versionNo, WorkStatus status) {
        return works.saveVersion(new WorkVersion(null, workId, versionNo, "a".repeat(64), "w/v/a.pdf", status, null,
                Instant.parse("2026-11-30T05:12:44Z"), 0));
    }

    @Test
    void 새_버전은_SUBMITTED가_되고_새_버전으로_알린다() {
        WorkVersion v1 = saveVersion(1, WorkStatus.DRAFT);

        subject.setWorkStatus(workId, WorkStatus.SUBMITTED, "보고서.pdf");

        WorkVersion saved = works.getVersion(v1.getVersionId());
        assertEquals(WorkStatus.SUBMITTED, saved.getStatus());
        assertEquals(1, saved.getRevision());
        StatusChange change = observer.changes.get(0);
        assertEquals(v1.getVersionId(), change.getVersionId());
        assertEquals(1, change.getVersionNo());
        assertNull(change.getFrom());
        assertEquals(WorkStatus.SUBMITTED, change.getTo());
        assertTrue(change.isNewVersion());
        assertNull(change.getPreviousVersionId());
        assertFalse(change.isResubmission());
        assertEquals(1L, change.getActorId());
        assertEquals(1L, change.getAuthorId());
        assertNull(change.getReviewerId());
        assertNull(change.getApproverId());
        assertEquals("보고서.pdf", change.getReason());
        assertSame(change, subject.getState());
    }

    @Test
    void 승인된_버전_뒤의_새_버전은_직전_버전을_함께_알린다() {
        WorkVersion v1 = saveVersion(1, WorkStatus.APPROVED);
        saveVersion(2, WorkStatus.DRAFT);

        subject.setWorkStatus(workId, WorkStatus.SUBMITTED);

        assertEquals(v1.getVersionId(), observer.changes.get(0).getPreviousVersionId());
        assertFalse(observer.changes.get(0).isResubmission());
    }

    @Test
    void 수정_요청을_받은_버전_뒤의_재제출은_검토_대기로_바로_간다() {
        saveVersion(1, WorkStatus.REVISION_REQUIRED);
        WorkVersion v2 = saveVersion(2, WorkStatus.DRAFT);

        subject.setWorkStatus(workId, WorkStatus.REVIEW_PENDING, "근거 그대로");

        assertEquals(WorkStatus.REVIEW_PENDING, works.getVersion(v2.getVersionId()).getStatus());
        assertTrue(observer.changes.get(0).isResubmission());
        assertTrue(observer.changes.get(0).isNewVersion());
    }

    @Test
    void 수정_요청을_받은_버전_뒤에는_새_버전_등록으로_SUBMITTED가_될_수_없다() {
        saveVersion(1, WorkStatus.REVISION_REQUIRED);
        saveVersion(2, WorkStatus.DRAFT);

        ApiException e = assertThrows(ApiException.class, () -> subject.setWorkStatus(workId, WorkStatus.SUBMITTED));
        assertEquals(409, e.getStatus().value());
    }

    @Test
    void 검토자와_최종_승인자를_IAuthorization에서_채우고_사유를_싣는다() {
        WorkVersion v1 = saveVersion(1, WorkStatus.CHALLENGE_PENDING);
        when(authorization.getMembers(workId, MemberRole.REVIEWER)).thenReturn(List.of(new User(2L, "김지은", "r@have.test", "x")));
        when(authorization.getMembers(workId, MemberRole.APPROVER)).thenReturn(List.of(new User(4L, "박서연", "a@have.test", "x")));

        subject.setWorkStatus(workId, WorkStatus.SUBMITTED, "검토자를 바꿀게요");

        StatusChange change = observer.changes.get(0);
        assertEquals(WorkStatus.CHALLENGE_PENDING, change.getFrom());
        assertEquals(WorkStatus.SUBMITTED, change.getTo());
        assertFalse(change.isNewVersion());
        assertEquals(2L, change.getReviewerId());
        assertEquals(4L, change.getApproverId());
        assertEquals("검토자를 바꿀게요", change.getReason());
        assertEquals(1, works.getVersion(v1.getVersionId()).getRevision());
    }

    @Test
    void 다이어그램에_없는_전이는_409이고_상태와_옵서버는_그대로다() {
        WorkVersion v1 = saveVersion(1, WorkStatus.SUBMITTED);

        ApiException e = assertThrows(ApiException.class, () -> subject.setWorkStatus(workId, WorkStatus.APPROVED));

        assertEquals(409, e.getStatus().value());
        assertEquals(WorkStatus.SUBMITTED, works.getVersion(v1.getVersionId()).getStatus());
        assertEquals(0, works.getVersion(v1.getVersionId()).getRevision());
        assertTrue(observer.changes.isEmpty());
    }

    @Test
    void 옵서버가_실패하면_예외가_그대로_올라간다() {
        saveVersion(1, WorkStatus.SUBMITTED);
        subject.addObserver(s -> {
            throw new IllegalStateException("이력 저장 실패");
        });
        assertThrows(IllegalStateException.class, () -> subject.setWorkStatus(workId, WorkStatus.CHALLENGE_PENDING));
    }

    @Test
    void 없는_작업은_404_버전이_없는_작업은_409다() {
        assertEquals(404, assertThrows(ApiException.class, () -> subject.setWorkStatus(999L, WorkStatus.SUBMITTED)).getStatus().value());
        assertEquals(409, assertThrows(ApiException.class, () -> subject.setWorkStatus(workId, WorkStatus.SUBMITTED)).getStatus().value());
    }

    @Test
    void 전이표는_상태_다이어그램_1과_같다() {
        Map<WorkStatus, Set<WorkStatus>> expected = Map.of(
                WorkStatus.SUBMITTED, EnumSet.of(WorkStatus.CHALLENGE_PENDING),
                WorkStatus.CHALLENGE_PENDING, EnumSet.of(WorkStatus.REVIEW_PENDING, WorkStatus.SUBMITTED),
                WorkStatus.REVIEW_PENDING, EnumSet.of(WorkStatus.IN_REVIEW, WorkStatus.SUBMITTED),
                WorkStatus.IN_REVIEW, EnumSet.of(WorkStatus.APPROVAL_PENDING, WorkStatus.REVISION_REQUIRED),
                WorkStatus.APPROVAL_PENDING, EnumSet.of(WorkStatus.APPROVED, WorkStatus.REVISION_REQUIRED),
                WorkStatus.REVISION_REQUIRED, EnumSet.noneOf(WorkStatus.class),
                WorkStatus.APPROVED, EnumSet.noneOf(WorkStatus.class));
        for (WorkStatus from : expected.keySet()) {
            for (WorkStatus to : WorkStatus.values()) {
                assertEquals(expected.get(from).contains(to), WorkStatusSubject.isAllowed(from, to, null), from + " → " + to);
            }
        }
        assertTrue(WorkStatusSubject.isAllowed(WorkStatus.DRAFT, WorkStatus.SUBMITTED, null));
        assertFalse(WorkStatusSubject.isAllowed(WorkStatus.DRAFT, WorkStatus.CHALLENGE_PENDING, null));
        assertFalse(WorkStatusSubject.isAllowed(WorkStatus.DRAFT, WorkStatus.APPROVED, null));
    }
}
