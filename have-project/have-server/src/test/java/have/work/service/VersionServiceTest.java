package have.work.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import have.auth.AuthAction;
import have.auth.IAuthorization;
import have.common.ApiException;
import have.common.HashTool;
import have.common.code.WorkStatus;
import have.persistence.FileStore;
import have.persistence.StubPersistence;
import have.persistence.work.WorkRepository;
import have.persistence.work.WorkMappings;
import have.work.ReviewTarget;
import have.work.model.AiDisclosure;
import have.work.model.Work;
import have.work.model.WorkVersion;
import have.work.status.WorkStatusSubject;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A8 · A7 · A17: IWorkVersion의 구현 VersionService. 상태 변경과 수정 회차는 맡긴 곳으로 넘기는지만 본다. */
class VersionServiceTest {

    static final byte[] PDF = "%PDF-1.7 보고서".getBytes(StandardCharsets.UTF_8);

    WorkRepository works;
    FileStore fileStore;
    WorkStatusSubject subject;
    RevisionService revisionService;
    IAuthorization authorization;
    VersionService service;
    long workId;

    @BeforeEach
    void setUp() {
        works = new WorkRepository(new StubPersistence(WorkMappings.getAll()));
        fileStore = mock(FileStore.class);
        subject = mock(WorkStatusSubject.class);
        revisionService = mock(RevisionService.class);
        authorization = mock(IAuthorization.class);
        service = new VersionService(works, fileStore, subject, revisionService, authorization);
        workId = works.save(new Work(null, 1L, "HAVE 설계 보고서", null)).getWorkId();
    }

    WorkVersion saveVersion(int versionNo, WorkStatus status) {
        return works.saveVersion(new WorkVersion(null, workId, versionNo, HashTool.getSha256(PDF),
                WorkFileKey.getVersionKey(workId, versionNo, "HAVE 설계 보고서 v" + versionNo + ".pdf"), status, null,
                Instant.parse("2026-11-30T05:12:44Z"), 3));
    }

    @Test
    void 검토_대상의_모든_필드를_채운다() {
        WorkVersion v1 = saveVersion(1, WorkStatus.APPROVED);
        saveVersion(2, WorkStatus.SUBMITTED);
        works.saveDisclosure(new AiDisclosure(v1.getVersionId(), "", true), List.of());
        when(fileStore.get(v1.getFileUri())).thenReturn(PDF);

        ReviewTarget target = service.getReviewTarget(v1.getVersionId());

        assertEquals(workId, target.getWorkId());
        assertEquals(v1.getVersionId(), target.getVersionId());
        assertEquals(1, target.getVersionNo());
        assertEquals(2, target.getLatestVersionNo());
        assertEquals(1L, target.getAuthorId());
        assertEquals("HAVE 설계 보고서", target.getTitle());
        assertEquals("HAVE 설계 보고서 v1.pdf", target.getFileName());
        assertEquals(WorkStatus.APPROVED, target.getStatus());
        assertEquals(HashTool.getSha256(PDF), target.getFileHash());
        assertEquals(target.getFileHash(), target.getCurrentFileHash());
        assertEquals(3, target.getRevision());
        assertTrue(target.isNoAiUsed());
    }

    @Test
    void 저장된_파일이_바뀌면_현재_해시가_달라지고_없어지면_null이다() {
        WorkVersion v1 = saveVersion(1, WorkStatus.REVIEW_PENDING);
        when(fileStore.get(v1.getFileUri())).thenReturn("%PDF-1.7 바뀐 내용".getBytes(StandardCharsets.UTF_8));
        assertNotEquals(v1.getFileHash(), service.getReviewTarget(v1.getVersionId()).getCurrentFileHash());
        assertFalse(service.getReviewTarget(v1.getVersionId()).isNoAiUsed());

        when(fileStore.get(v1.getFileUri())).thenReturn(null);
        assertNull(service.getReviewTarget(v1.getVersionId()).getCurrentFileHash());
    }

    @Test
    void 없는_버전은_404다() {
        assertEquals(404, assertThrows(ApiException.class, () -> service.getReviewTarget(999L)).getStatus().value());
        assertEquals(404, assertThrows(ApiException.class, () -> service.getVersionHash(999L)).getStatus().value());
    }

    @Test
    void 등록_당시의_해시를_돌려준다() {
        WorkVersion v1 = saveVersion(1, WorkStatus.SUBMITTED);
        assertEquals(HashTool.getSha256(PDF), service.getVersionHash(v1.getVersionId()));
    }

    @Test
    void 상태_변경과_수정_회차는_맡긴_곳으로_넘긴다() {
        when(revisionService.createRevision(21L, 31L, null, LocalDate.of(2026, 12, 2))).thenReturn(5L);

        service.setWorkStatus(workId, WorkStatus.CHALLENGE_PENDING);
        service.setWorkStatus(workId, WorkStatus.REVISION_REQUIRED, "출처 보완");

        verify(subject).setWorkStatus(workId, WorkStatus.CHALLENGE_PENDING);
        verify(subject).setWorkStatus(workId, WorkStatus.REVISION_REQUIRED, "출처 보완");
        assertEquals(5L, service.createRevision(21L, 31L, null, LocalDate.of(2026, 12, 2)));
    }

    @Test
    void 구성원은_결과물_파일을_원래_이름으로_받는다() {
        WorkVersion v1 = saveVersion(1, WorkStatus.REVIEW_PENDING);
        when(authorization.isAuthorized(2L, workId, AuthAction.VIEW)).thenReturn(true);
        when(fileStore.get(v1.getFileUri())).thenReturn(PDF);

        VersionFile file = service.getVersionFile(2L, v1.getVersionId());

        assertEquals("HAVE 설계 보고서 v1.pdf", file.getFileName());
        assertEquals(PDF.length, file.getContent().length);
    }

    @Test
    void 구성원이_아니면_403_파일이_없으면_404다() {
        WorkVersion v1 = saveVersion(1, WorkStatus.REVIEW_PENDING);
        assertEquals(403, assertThrows(ApiException.class, () -> service.getVersionFile(9L, v1.getVersionId())).getStatus().value());
        when(authorization.isAuthorized(2L, workId, AuthAction.VIEW)).thenReturn(true);
        assertEquals(404, assertThrows(ApiException.class, () -> service.getVersionFile(2L, v1.getVersionId())).getStatus().value());
        assertEquals(404, assertThrows(ApiException.class, () -> service.getVersionFile(2L, 999L)).getStatus().value());
    }
}
