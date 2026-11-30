package have.work.controller;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import have.auth.IAuthorization;
import have.auth.TokenService;
import have.auth.User;
import have.common.ApiException;
import have.common.code.WorkStatus;
import have.work.service.ResubmitRequest;
import have.work.service.ResubmitResult;
import have.work.service.RevisionService;
import have.work.service.VersionDetail;
import have.work.service.VersionFile;
import have.work.service.VersionService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** 수정본 재제출 진입점 (docs/api.md 4.7, 묶음 5). */
@WebMvcTest(RevisionController.class)
class RevisionControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    RevisionService revisionService;

    @MockitoBean
    VersionService versionService;

    @MockitoBean
    IAuthorization authorization;

    @MockitoBean
    TokenService tokenService;

    @BeforeEach
    void setUp() {
        when(tokenService.getCurrentUserId()).thenReturn(1L);
        when(authorization.getCurrentUser()).thenReturn(new User(1L, "김하늘", "haneul@have.test", "x"));
    }

    private static MockMultipartFile getPart(String json) {
        return new MockMultipartFile("data", "", "application/json", json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void 재제출은_201이고_근거_변경_여부와_새_버전을_준다() throws Exception {
        when(revisionService.resubmit(eq(1L), eq(12L), any(), any(), any())).thenReturn(new ResubmitResult(22L, true));
        when(versionService.getVersionDetail(22L)).thenReturn(new VersionDetail(22L, 12L, 2, WorkStatus.CHALLENGE_PENDING, "보고서.pdf", "77".repeat(32), null,
                Instant.parse("2026-12-01T02:00:00Z"), 1, null, List.of(), List.of(), null));
        mvc.perform(multipart("/api/works/12/resubmissions")
                .file(new MockMultipartFile("file", "보고서.pdf", "application/pdf", "%PDF-2".getBytes(StandardCharsets.UTF_8)))
                .file(new MockMultipartFile("evidenceFiles", "a.csv", "text/csv", "1".getBytes(StandardCharsets.UTF_8)))
                .file(new MockMultipartFile("evidenceFiles", "b.csv", "text/csv", "2".getBytes(StandardCharsets.UTF_8)))
                .file(getPart("{\"fileHash\":\"" + "77".repeat(32) + "\",\"changeNote\":\"보완\",\"response\":\"\",\"responses\":[{\"feedbackItemId\":9,\"applied\":true,"
                        + "\"response\":\"더했어요.\"}],\"basis\":{\"aiDisclosure\":{\"noAiUsed\":true,\"usageScope\":\"\",\"tools\":[]},"
                        + "\"evidences\":[{\"evidenceId\":7},{\"type\":\"SUPPORT_FILE\",\"title\":\"실험\",\"fileHash\":\"5e\"}]}}")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.basisChanged").value(true))
                .andExpect(jsonPath("$.version.versionId").value(22))
                .andExpect(jsonPath("$.version.versionNo").value(2))
                .andExpect(jsonPath("$.version.status").value("CHALLENGE_PENDING"));

        ArgumentCaptor<VersionFile> file = ArgumentCaptor.forClass(VersionFile.class);
        ArgumentCaptor<ResubmitRequest> data = ArgumentCaptor.forClass(ResubmitRequest.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<VersionFile>> evidences = ArgumentCaptor.forClass(List.class);
        verify(revisionService).resubmit(eq(1L), eq(12L), file.capture(), data.capture(), evidences.capture());
        assertEquals("보고서.pdf", file.getValue().getFileName());
        assertArrayEquals("%PDF-2".getBytes(StandardCharsets.UTF_8), file.getValue().getContent());
        assertEquals(9L, data.getValue().getResponses().get(0).getFeedbackItemId());
        assertEquals(true, data.getValue().getResponses().get(0).getApplied());
        assertEquals(7L, data.getValue().getBasis().getEvidences().get(0).getEvidenceId());
        assertEquals("SUPPORT_FILE", data.getValue().getBasis().getEvidences().get(1).getType());
        assertEquals("5e", data.getValue().getBasis().getEvidences().get(1).getFileHash());
        assertEquals(List.of("a.csv", "b.csv"), evidences.getValue().stream().map(VersionFile::getFileName).toList());
    }

    @Test
    void basis가_null이고_근거_파일이_없어도_된다() throws Exception {
        when(revisionService.resubmit(eq(1L), eq(12L), any(), any(), eq(List.of()))).thenReturn(new ResubmitResult(22L, false));
        mvc.perform(multipart("/api/works/12/resubmissions")
                .file(new MockMultipartFile("file", "a.pdf", "application/pdf", "%PDF-2".getBytes(StandardCharsets.UTF_8)))
                .file(getPart("{\"changeNote\":\"보완\",\"response\":\"답\",\"responses\":[],\"basis\":null}")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.basisChanged").value(false));
        ArgumentCaptor<ResubmitRequest> data = ArgumentCaptor.forClass(ResubmitRequest.class);
        verify(revisionService).resubmit(eq(1L), eq(12L), any(), data.capture(), any());
        assertNull(data.getValue().getBasis());
        assertEquals("답", data.getValue().getResponse());
    }

    @Test
    void 답하지_않은_항목이_있으면_400_수정_요청_상태가_아니면_409다() throws Exception {
        when(revisionService.resubmit(eq(1L), eq(12L), any(), any(), any())).thenThrow(ApiException.badRequest("모든 피드백 항목에 반영 여부와 답변을 입력해 주세요.",
                Map.of("responses", "모든 피드백 항목에 반영 여부와 답변을 입력해 주세요.")));
        mvc.perform(multipart("/api/works/12/resubmissions").file(getPart("{}"))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.responses").value("모든 피드백 항목에 반영 여부와 답변을 입력해 주세요."));
        when(revisionService.resubmit(eq(1L), eq(13L), any(), any(), any())).thenThrow(ApiException.conflict("수정 요청을 받은 버전만 재제출할 수 있어요."));
        mvc.perform(multipart("/api/works/13/resubmissions").file(getPart("{}"))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("수정 요청을 받은 버전만 재제출할 수 있어요."));
    }
}
