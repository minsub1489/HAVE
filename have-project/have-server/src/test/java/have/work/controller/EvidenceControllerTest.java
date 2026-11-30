package have.work.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import have.auth.IAuthorization;
import have.auth.TokenService;
import have.auth.User;
import have.common.code.EvidenceType;
import have.work.service.EvidenceDetail;
import have.work.service.EvidenceRequest;
import have.work.service.EvidenceService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** A5 진입점 (docs/api.md 4.6). */
@WebMvcTest(EvidenceController.class)
class EvidenceControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    EvidenceService evidenceService;

    @MockitoBean
    IAuthorization authorization;

    @MockitoBean
    TokenService tokenService;

    @BeforeEach
    void setUp() {
        when(tokenService.getCurrentUserId()).thenReturn(1L);
        when(authorization.getCurrentUser()).thenReturn(new User(1L, "김하늘", "author@have.test", "x"));
    }

    static MockMultipartFile getData(String json) {
        return new MockMultipartFile("data", "", "application/json", json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void 웹_주소_근거는_data만으로_201이다() throws Exception {
        when(evidenceService.addEvidence(eq(1L), eq(21L), any(), isNull(), isNull())).thenReturn(
                new EvidenceDetail(7L, EvidenceType.WEB_SOURCE, "Chrome 확장 프로그램 공식 문서", "https://developer.chrome.com/docs/extensions", null));

        mvc.perform(multipart("/api/versions/21/evidences").file(getData(
                        "{ \"type\": \"WEB_SOURCE\", \"title\": \"Chrome 확장 프로그램 공식 문서\", \"uri\": \"https://developer.chrome.com/docs/extensions\" }")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.evidenceId").value(7))
                .andExpect(jsonPath("$.type").value("WEB_SOURCE"))
                .andExpect(jsonPath("$.fileHash").value((Object) null));

        ArgumentCaptor<EvidenceRequest> data = ArgumentCaptor.forClass(EvidenceRequest.class);
        verify(evidenceService).addEvidence(eq(1L), eq(21L), data.capture(), isNull(), isNull());
        assertEquals("https://developer.chrome.com/docs/extensions", data.getValue().getUri());
    }

    @Test
    void 파일_근거는_파일을_함께_넘긴다() throws Exception {
        when(evidenceService.addEvidence(eq(1L), eq(21L), any(), eq("결과.xlsx"), any())).thenReturn(
                new EvidenceDetail(8L, EvidenceType.SUPPORT_FILE, "실험 결과 표", null, "b".repeat(64)));

        mvc.perform(multipart("/api/versions/21/evidences")
                        .file(getData("{ \"type\": \"SUPPORT_FILE\", \"title\": \"실험 결과 표\" }"))
                        .file(new MockMultipartFile("file", "결과.xlsx", "application/octet-stream", new byte[] {1, 2, 3})))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.uri").value((Object) null))
                .andExpect(jsonPath("$.fileHash").value("b".repeat(64)));
    }
}
