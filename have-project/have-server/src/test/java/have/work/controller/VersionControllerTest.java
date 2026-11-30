package have.work.controller;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import have.auth.IAuthorization;
import have.auth.TokenService;
import have.auth.User;
import have.common.code.WorkStatus;
import have.work.service.DisclosureDetail;
import have.work.service.VersionDetail;
import have.work.service.VersionFile;
import have.work.service.VersionRequest;
import have.work.service.VersionService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** A4 진입점: multipart(file, data)를 받아 서비스에 넘기고 201과 Version을 돌려준다(docs/api.md 4.4). */
@WebMvcTest(VersionController.class)
class VersionControllerTest {

    static final byte[] PDF = "%PDF-1.7 보고서".getBytes(StandardCharsets.UTF_8);

    @Autowired
    MockMvc mvc;

    @MockitoBean
    VersionService versionService;

    @MockitoBean
    IAuthorization authorization;

    @MockitoBean
    TokenService tokenService;

    @BeforeEach
    void setUp() {
        when(tokenService.getCurrentUserId()).thenReturn(1L);
        when(authorization.getCurrentUser()).thenReturn(new User(1L, "김하늘", "author@have.test", "x"));
    }

    static VersionDetail getDetail() {
        return new VersionDetail(21L, 12L, 1, WorkStatus.SUBMITTED, "보고서.pdf", "a".repeat(64), null, Instant.parse("2026-11-30T05:12:44Z"),
                1, new DisclosureDetail(true, "", List.of()), List.of(), List.of(), null);
    }

    @Test
    void 버전_등록은_파일과_data를_넘기고_201이다() throws Exception {
        when(versionService.createVersion(eq(1L), eq(12L), eq("보고서.pdf"), any(), any())).thenReturn(getDetail());

        mvc.perform(multipart("/api/works/12/versions")
                        .file(new MockMultipartFile("file", "보고서.pdf", "application/pdf", PDF))
                        .file(new MockMultipartFile("data", "", "application/json",
                                ("{\"fileHash\":\"" + "a".repeat(64) + "\",\"changeReason\":null}").getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versionId").value(21))
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.fileName").value("보고서.pdf"))
                .andExpect(jsonPath("$.fileUri").doesNotExist())
                .andExpect(jsonPath("$.createdAt").value("2026-11-30T05:12:44Z"))
                .andExpect(jsonPath("$.aiDisclosure.noAiUsed").value(true))
                .andExpect(jsonPath("$.revisionRound").value((Object) null));

        ArgumentCaptor<byte[]> file = ArgumentCaptor.forClass(byte[].class);
        ArgumentCaptor<VersionRequest> data = ArgumentCaptor.forClass(VersionRequest.class);
        verify(versionService).createVersion(eq(1L), eq(12L), eq("보고서.pdf"), file.capture(), data.capture());
        assertArrayEquals(PDF, file.getValue());
        assertEquals("a".repeat(64), data.getValue().getFileHash());
    }

    @Test
    void 파트가_빠져도_서비스가_검사하도록_넘긴다() throws Exception {
        when(versionService.createVersion(eq(1L), eq(12L), isNull(), isNull(), isNull()))
                .thenThrow(have.common.ApiException.badRequest("검토할 PDF 파일을 선택해 주세요."));
        mvc.perform(multipart("/api/works/12/versions")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("검토할 PDF 파일을 선택해 주세요."));
    }

    @Test
    void 파일_내려받기는_PDF_바이트와_UTF8_파일_이름을_준다() throws Exception {
        when(versionService.getVersionFile(1L, 21L)).thenReturn(new VersionFile("HAVE 설계 보고서.pdf", PDF));

        mvc.perform(get("/api/versions/21/file"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString(
                        "filename*=UTF-8''HAVE%20%EC%84%A4%EA%B3%84%20%EB%B3%B4%EA%B3%A0%EC%84%9C.pdf")))
                .andExpect(content().bytes(PDF));
    }

    @Test
    void 구성원이_아니면_403이다() throws Exception {
        when(versionService.getVersionFile(1L, 21L)).thenThrow(have.common.ApiException.forbidden("이 작업의 구성원만 파일을 열 수 있어요."));
        mvc.perform(get("/api/versions/21/file")).andExpect(status().isForbidden());
    }
}
