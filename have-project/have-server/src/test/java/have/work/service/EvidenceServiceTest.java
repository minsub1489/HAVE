package have.work.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import have.auth.AuthAction;
import have.auth.IAuthorization;
import have.common.ApiException;
import have.common.HashTool;
import have.common.code.EvidenceType;
import have.common.code.WorkStatus;
import have.persistence.StubPersistence;
import have.persistence.work.WorkMappings;
import have.persistence.work.WorkRepository;
import have.work.model.WorkVersion;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A5: 근거자료 추가. */
class EvidenceServiceTest {

    WorkRepository works;
    MemoryFileStore fileStore;
    IAuthorization authorization;
    EvidenceService service;

    @BeforeEach
    void setUp() {
        works = new WorkRepository(new StubPersistence(WorkMappings.getAll()));
        fileStore = new MemoryFileStore();
        authorization = mock(IAuthorization.class);
        when(authorization.isAuthorized(1L, 12L, AuthAction.EDIT_WORK)).thenReturn(true);
        service = new EvidenceService(works, fileStore, authorization);
    }

    long saveVersion(WorkStatus status) {
        return works.saveVersion(new WorkVersion(null, 12L, 1, "a".repeat(64), "w12/v1/a.pdf", status, null, Instant.now(), 1)).getVersionId();
    }

    @Test
    void 웹_주소_근거를_더한다() {
        long versionId = saveVersion(WorkStatus.SUBMITTED);
        EvidenceDetail detail = service.addEvidence(1L, versionId,
                new EvidenceRequest("WEB_SOURCE", " Chrome 확장 프로그램 공식 문서 ", " https://developer.chrome.com/docs/extensions "), null, null);

        assertEquals(EvidenceType.WEB_SOURCE, detail.getType());
        assertEquals("Chrome 확장 프로그램 공식 문서", detail.getTitle());
        assertEquals("https://developer.chrome.com/docs/extensions", detail.getUri());
        assertNull(detail.getFileHash());
        assertEquals(1, works.getEvidences(versionId).size());
    }

    @Test
    void 참고_문헌과_프롬프트_기록은_주소_형식을_보지_않는다() {
        long versionId = saveVersion(WorkStatus.SUBMITTED);
        assertEquals("", service.addEvidence(1L, versionId, new EvidenceRequest("PROMPT_LOG", "프롬프트 기록", null), null, null).getUri());
        assertEquals("홍길동(2025), 소프트웨어공학", service.addEvidence(1L, versionId,
                new EvidenceRequest("REFERENCE", "교재", "홍길동(2025), 소프트웨어공학"), null, null).getUri());
    }

    @Test
    void 파일_근거는_서버가_해시를_계산하고_저장_키를_숨긴다() {
        long versionId = saveVersion(WorkStatus.SUBMITTED);
        byte[] file = "실험 결과".getBytes(StandardCharsets.UTF_8);

        EvidenceDetail detail = service.addEvidence(1L, versionId, new EvidenceRequest("SUPPORT_FILE", "실험 결과 표", null), "결과.xlsx", file);

        assertEquals(HashTool.getSha256(file), detail.getFileHash());
        assertNull(detail.getUri());
        String key = works.getEvidences(versionId).get(0).getUri();
        assertTrue(key.startsWith("w12/v1/evidence/") && key.endsWith("/결과.xlsx"));
        assertTrue(fileStore.files.containsKey(key));
    }

    @Test
    void 주소와_파일과_제목을_검사한다() {
        long versionId = saveVersion(WorkStatus.SUBMITTED);
        assertEquals("근거자료 1의 주소는 http 또는 https로 시작해야 해요.", assertThrows(ApiException.class,
                () -> service.addEvidence(1L, versionId, new EvidenceRequest("WEB_SOURCE", "문서", "ftp://a.b"), null, null)).getMessage());
        assertThrows(ApiException.class,
                () -> service.addEvidence(1L, versionId, new EvidenceRequest("WEB_SOURCE", "문서", "https://user:pw@a.b"), null, null));
        assertEquals("근거자료 1의 파일을 선택해 주세요.", assertThrows(ApiException.class,
                () -> service.addEvidence(1L, versionId, new EvidenceRequest("SUPPORT_FILE", "표", null), null, null)).getMessage());
        assertEquals("근거자료 1의 유형과 제목을 입력해 주세요.", assertThrows(ApiException.class,
                () -> service.addEvidence(1L, versionId, new EvidenceRequest("VIDEO", "영상", "https://a.b"), null, null)).getMessage());
        assertThrows(ApiException.class, () -> service.addEvidence(1L, versionId, null, null, null));
        assertTrue(works.getEvidences(versionId).isEmpty());
    }

    @Test
    void 검토_요청_뒤에는_409_작성자가_아니면_403이다() {
        long locked = saveVersion(WorkStatus.CHALLENGE_PENDING);
        EvidenceRequest request = new EvidenceRequest("WEB_SOURCE", "문서", "https://a.b");
        ApiException e = assertThrows(ApiException.class, () -> service.addEvidence(1L, locked, request, null, null));
        assertEquals(409, e.getStatus().value());
        assertEquals("검토 요청 뒤에는 근거자료를 바꿀 수 없어요.", e.getMessage());
        assertEquals(403, assertThrows(ApiException.class, () -> service.addEvidence(2L, locked, request, null, null)).getStatus().value());
        assertEquals(404, assertThrows(ApiException.class, () -> service.addEvidence(1L, 999L, request, null, null)).getStatus().value());
    }

    @Test
    void 주소_검사는_http와_https만_받는다() {
        assertTrue(EvidenceService.isValidUrl("http://example.com/a?b=1"));
        assertFalse(EvidenceService.isValidUrl("javascript:alert(1)"));
        assertFalse(EvidenceService.isValidUrl("https://"));
        assertFalse(EvidenceService.isValidUrl(""));
    }
}
