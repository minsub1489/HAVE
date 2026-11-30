package have.work.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.time.LocalDate;

import have.common.ApiException;
import have.common.code.RevisionState;
import have.common.code.WorkStatus;
import have.persistence.StubPersistence;
import have.persistence.work.RevisionRepository;
import have.persistence.work.WorkRepository;
import have.persistence.work.WorkMappings;
import have.work.model.Revision;
import have.work.model.WorkVersion;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A17: 수정 회차 만들기(IWorkVersion.createRevision). */
class RevisionServiceTest {

    WorkRepository works;
    RevisionRepository revisions;
    RevisionService service;

    @BeforeEach
    void setUp() {
        StubPersistence persistence = new StubPersistence(WorkMappings.getAll());
        works = new WorkRepository(persistence);
        revisions = new RevisionRepository(persistence);
        service = new RevisionService(works, revisions, null, null, null, null);
    }

    long saveVersion(WorkStatus status) {
        return works.saveVersion(new WorkVersion(null, 1L, 1, "a".repeat(64), "w1/v1/a.pdf", status, null, Instant.now(), 0)).getVersionId();
    }

    @Test
    void 수정_요청으로_OPEN_회차를_만든다() {
        long versionId = saveVersion(WorkStatus.IN_REVIEW);

        long revisionId = service.createRevision(versionId, 31L, null, LocalDate.of(2026, 12, 2));

        Revision saved = revisions.getRevision(revisionId);
        assertEquals(versionId, saved.getVersionId());
        assertEquals(revisionId, revisions.getByVersion(versionId).getRevisionId());
        assertEquals(31L, saved.getReviewId());
        assertNull(saved.getCaseId());
        assertNull(saved.getSubmittedVersionId());
        assertEquals(RevisionState.OPEN, saved.getState());
        assertEquals(LocalDate.of(2026, 12, 2), saved.getDueDate());
        assertEquals("", saved.getChangeNote());
        assertEquals("", saved.getResponse());
    }

    @Test
    void 반려로_기한_없는_회차를_만든다() {
        long revisionId = service.createRevision(saveVersion(WorkStatus.APPROVAL_PENDING), null, 41L, null);
        assertEquals(41L, revisions.getRevision(revisionId).getCaseId());
        assertNull(revisions.getRevision(revisionId).getDueDate());
    }

    @Test
    void 근거는_검토_회차와_승인_건_중_하나만이다() {
        long versionId = saveVersion(WorkStatus.IN_REVIEW);
        assertEquals(400, assertThrows(ApiException.class, () -> service.createRevision(versionId, 31L, 41L, null)).getStatus().value());
        assertEquals(400, assertThrows(ApiException.class, () -> service.createRevision(versionId, null, null, null)).getStatus().value());
    }

    @Test
    void 검토_중이나_승인_대기가_아니면_409다() {
        long versionId = saveVersion(WorkStatus.SUBMITTED);
        assertEquals(409, assertThrows(ApiException.class, () -> service.createRevision(versionId, 31L, null, null)).getStatus().value());
    }

    @Test
    void 같은_검토_회차로_두_번_만들면_409다() {
        long versionId = saveVersion(WorkStatus.IN_REVIEW);
        service.createRevision(versionId, 31L, null, null);
        assertEquals(409, assertThrows(ApiException.class, () -> service.createRevision(versionId, 31L, null, null)).getStatus().value());
    }

    @Test
    void 없는_버전은_404다() {
        assertEquals(404, assertThrows(ApiException.class, () -> service.createRevision(999L, 31L, null, null)).getStatus().value());
    }
}
