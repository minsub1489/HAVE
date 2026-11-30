package have.work.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import have.auth.AuthAction;
import have.auth.IAuthorization;
import have.auth.User;
import have.common.ApiException;
import have.common.HashTool;
import have.common.code.WorkStatus;
import have.persistence.StubPersistence;
import have.persistence.work.RevisionRepository;
import have.persistence.work.WorkMappings;
import have.persistence.work.WorkRepository;
import have.work.model.AiDisclosure;
import have.work.model.AiToolUsage;
import have.work.model.Work;
import have.work.model.WorkVersion;
import have.work.status.StatusChange;
import have.work.status.WorkStatusSubject;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A4: 버전 등록(VersionService.createVersion). 상태 변경은 진짜 WorkStatusSubject로 확인한다. */
class CreateVersionTest {

    static final byte[] PDF = "%PDF-1.7 HAVE 보고서 v1".getBytes(StandardCharsets.UTF_8);
    static final byte[] PDF2 = "%PDF-1.7 HAVE 보고서 v2".getBytes(StandardCharsets.UTF_8);
    static final String DRAFT = "{\"noAiUsed\":false,\"tools\":[{\"contribution\":\"\",\"modelName\":\"ChatGPT\",\"toolName\":\"ChatGPT\","
            + "\"usageMethod\":\"초안 작성\"}],\"usageScope\":\"초안 작성에 사용\"}";

    WorkRepository works;
    MemoryFileStore fileStore;
    IAuthorization authorization;
    VersionService service;
    List<StatusChange> changes;
    long workId;

    @BeforeEach
    void setUp() {
        StubPersistence persistence = new StubPersistence(WorkMappings.getAll());
        works = new WorkRepository(persistence);
        RevisionRepository revisions = new RevisionRepository(persistence);
        fileStore = new MemoryFileStore();
        authorization = mock(IAuthorization.class);
        when(authorization.getCurrentUser()).thenReturn(new User(1L, "김하늘", "author@have.test", "x"));
        when(authorization.isAuthorized(1L, 1L, AuthAction.EDIT_WORK)).thenReturn(true);
        WorkStatusSubject subject = new WorkStatusSubject(works, revisions, authorization);
        changes = new ArrayList<>();
        subject.addObserver(s -> changes.add(s.getState()));
        service = new VersionService(works, fileStore, subject, new RevisionService(works, revisions, fileStore, subject, authorization, null), authorization);
        workId = works.save(new Work(null, 1L, "HAVE 설계 보고서", DRAFT)).getWorkId();
    }

    int getStatus(Runnable action) {
        return assertThrows(ApiException.class, action::run).getStatus().value();
    }

    @Test
    void 첫_버전은_초안의_AI_신고를_고정하고_SUBMITTED가_된다() {
        VersionDetail detail = service.createVersion(1L, workId, "HAVE 설계 보고서.pdf", PDF, new VersionRequest(HashTool.getSha256(PDF), null, null));

        assertEquals(1, detail.getVersionNo());
        assertEquals(WorkStatus.SUBMITTED, detail.getStatus());
        assertEquals(1, detail.getRevision());
        assertEquals("HAVE 설계 보고서.pdf", detail.getFileName());
        assertEquals(HashTool.getSha256(PDF), detail.getFileHash());
        assertNull(detail.getChangeReason());
        assertFalse(detail.getAiDisclosure().isNoAiUsed());
        assertEquals("ChatGPT", detail.getAiDisclosure().getTools().get(0).getToolName());
        assertEquals(1, detail.getAiDisclosure().getTools().get(0).getToolSeq());
        assertTrue(detail.getContributions().isEmpty());
        assertNull(detail.getRevisionRound());
        assertTrue(fileStore.files.containsKey("w" + workId + "/v1/HAVE 설계 보고서.pdf"));
        assertTrue(changes.get(0).isNewVersion());
        assertEquals("HAVE 설계 보고서.pdf", changes.get(0).getReason());
    }

    @Test
    void 파일_검사는_확장_프로그램과_같은_순서와_문장이다() {
        assertEquals("검토할 PDF 파일을 선택해 주세요.",
                assertThrows(ApiException.class, () -> service.createVersion(1L, workId, "a.pdf", null, null)).getMessage());
        assertEquals("20 MB 이하의 PDF를 선택해 주세요.", assertThrows(ApiException.class,
                () -> service.createVersion(1L, workId, "a.pdf", new byte[VersionService.MAX_PDF_BYTES + 1], null)).getMessage());
        assertEquals("PDF 파일만 등록할 수 있어요. 파일 형식을 확인해 주세요.",
                assertThrows(ApiException.class, () -> service.createVersion(1L, workId, "a.txt", PDF, null)).getMessage());
        assertEquals("PDF 파일만 등록할 수 있어요. 파일 형식을 확인해 주세요.", assertThrows(ApiException.class,
                () -> service.createVersion(1L, workId, "a.pdf", "hello".getBytes(StandardCharsets.UTF_8), null)).getMessage());
        assertEquals("파일 이름을 255자 이내로 줄여 주세요.", assertThrows(ApiException.class,
                () -> service.createVersion(1L, workId, "a".repeat(252) + ".pdf", PDF, null)).getMessage());
        assertTrue(fileStore.files.isEmpty());
    }

    @Test
    void 화면이_보낸_해시와_다르면_400이다() {
        ApiException e = assertThrows(ApiException.class,
                () -> service.createVersion(1L, workId, "a.pdf", PDF, new VersionRequest("0".repeat(64), null, null)));
        assertEquals("파일이 전송 중에 바뀌었어요. 다시 선택해 주세요.", e.getMessage());
    }

    @Test
    void 작성자가_아니면_403_없는_작업은_404다() {
        assertEquals(403, getStatus(() -> service.createVersion(2L, workId, "a.pdf", PDF, null)));
        assertEquals(404, getStatus(() -> service.createVersion(1L, 999L, "a.pdf", PDF, null)));
    }

    @Test
    void 새_버전은_승인된_뒤에만_받고_직전_신고를_복사한다() {
        long v1 = service.createVersion(1L, workId, "v1.pdf", PDF, null).getVersionId();
        assertEquals(409, getStatus(() -> service.createVersion(1L, workId, "v2.pdf", PDF2, new VersionRequest(null, "3장 보완", null))));

        WorkVersion first = works.getVersion(v1);
        first.setStatus(WorkStatus.APPROVED);
        works.saveVersion(first);
        works.saveDisclosure(new AiDisclosure(v1, "사용 범위 v1", false), List.of(new AiToolUsage(v1, 1, "Claude", "Claude", "교정·번역", "")));

        VersionDetail v2 = service.createVersion(1L, workId, "v2.pdf", PDF2, new VersionRequest(null, " 3장 보완 ", null));
        assertEquals(2, v2.getVersionNo());
        assertEquals("3장 보완", v2.getChangeReason());
        assertEquals("Claude", v2.getAiDisclosure().getTools().get(0).getToolName());
        assertEquals(v1, changes.get(1).getPreviousVersionId());
        assertEquals("3장 보완", changes.get(1).getReason());
    }

    @Test
    void 새_버전은_변경_사유가_필요하고_같은_파일이면_409다() {
        long v1 = service.createVersion(1L, workId, "v1.pdf", PDF, null).getVersionId();
        WorkVersion first = works.getVersion(v1);
        first.setStatus(WorkStatus.APPROVED);
        works.saveVersion(first);

        ApiException noReason = assertThrows(ApiException.class, () -> service.createVersion(1L, workId, "v2.pdf", PDF2, null));
        assertEquals("변경 사유를 2,000자 이내로 입력해 주세요.", noReason.getMessage());
        ApiException same = assertThrows(ApiException.class,
                () -> service.createVersion(1L, workId, "v2.pdf", PDF, new VersionRequest(null, "같은 파일", null)));
        assertEquals(409, same.getStatus().value());
        assertEquals("직전 버전과 같은 파일이에요. 수정한 파일을 선택해 주세요.", same.getMessage());
    }

    @Test
    void 요청에_새_AI_신고가_있으면_그것을_고정한다() {
        DisclosureRequest none = new DisclosureRequest(true, "무시됨", List.of(new ToolRequest("무시됨", "", "", "")));
        VersionDetail detail = service.createVersion(1L, workId, "v1.pdf", PDF, new VersionRequest(null, null, none));
        assertTrue(detail.getAiDisclosure().isNoAiUsed());
        assertEquals("", detail.getAiDisclosure().getUsageScope());
        assertTrue(detail.getAiDisclosure().getTools().isEmpty());
    }

    @Test
    void 버전_저장_뒤에_실패하면_저장한_파일을_지운다() {
        when(authorization.getCurrentUser()).thenThrow(ApiException.unauthorized("로그인이 필요해요."));
        assertThrows(ApiException.class, () -> service.createVersion(1L, workId, "v1.pdf", PDF, null));
        assertTrue(fileStore.files.isEmpty());
    }

    @Test
    void 초안이_없고_요청에도_신고가_없으면_400이다() {
        long other = works.save(new Work(null, 1L, "초안 없음", null)).getWorkId();
        when(authorization.isAuthorized(anyLong(), anyLong(), any())).thenReturn(true);
        assertEquals("AI 사용 여부를 선택해 주세요.",
                assertThrows(ApiException.class, () -> service.createVersion(1L, other, "v1.pdf", PDF, null)).getMessage());
        assertTrue(fileStore.files.isEmpty());
    }

    @Test
    void 저장_시각은_마이크로초까지다() {
        Instant now = VersionService.getNow();
        assertEquals(0, now.getNano() % 1000);
    }
}
