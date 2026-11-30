package have.verification;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import have.auth.IAuthorization;
import have.auth.TokenService;
import have.common.ApiException;
import have.common.code.ApprovalEffect;
import have.verification.VerificationResult.FileVerdict;
import have.verification.VerificationResult.SignatureVerdict;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** 공개 검증 진입점 (docs/api.md 8.1). 로그인 토큰 없이 부른다. */
@WebMvcTest(VerificationController.class)
class VerificationControllerTest {

    private static final String TOKEN = "3f9c2a7d5b1e4c0f8a6d2b9e7c4f1a3d";
    private static final Instant AT = Instant.parse("2026-12-01T02:40:15Z");

    @Autowired
    MockMvc mvc;

    @MockitoBean
    VerificationService verification;

    @MockitoBean
    IAuthorization authorization;

    @MockitoBean
    TokenService tokenService;

    private static VerificationResult getResult(FileVerdict file) {
        return new VerificationResult("HAVE 설계 보고서", 1, "보고서.pdf", "9f".repeat(32), "HAVE-2612-9F3A1C", "박서연", AT, AT,
                SignatureVerdict.PASS, ApprovalEffect.REVOKED, 2, false, AT, "원본 오류", file, AT);
    }

    @Test
    void 토큰으로_세_판정을_따로_준다() throws Exception {
        when(verification.verify(TOKEN, "9f".repeat(32))).thenReturn(getResult(FileVerdict.MATCH));
        mvc.perform(post("/api/public/verifications").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + TOKEN + "\",\"fileHash\":\"" + "9f".repeat(32) + "\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.signature").value("PASS"))
                .andExpect(jsonPath("$.effect").value("REVOKED"))
                .andExpect(jsonPath("$.isLatest").value(false))
                .andExpect(jsonPath("$.latestVersionNo").value(2))
                .andExpect(jsonPath("$.file").value("MATCH"))
                .andExpect(jsonPath("$.approver").value("박서연"));
    }

    @Test
    void 번호로도_검증하고_토큰과_함께_보내면_400이다() throws Exception {
        when(verification.verifyBySerial("HAVE-2612-9F3A1C", null)).thenReturn(getResult(FileVerdict.NOT_CHECKED));
        mvc.perform(post("/api/public/verifications").contentType(MediaType.APPLICATION_JSON).content("{\"serial\":\"HAVE-2612-9F3A1C\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.file").value("NOT_CHECKED"));
        verify(verification, never()).verify(any(), any());
        mvc.perform(post("/api/public/verifications").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + TOKEN + "\",\"serial\":\"HAVE-2612-9F3A1C\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("공유 토큰과 증명서 번호 중 하나만 보내 주세요."));
    }

    @Test
    void 대상이_없으면_404이고_본문이_없어도_404다() throws Exception {
        when(verification.verify(any(), any())).thenThrow(ApiException.notFound("승인 기록을 찾을 수 없어요"));
        mvc.perform(post("/api/public/verifications").contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"" + TOKEN + "\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("승인 기록을 찾을 수 없어요"));
        mvc.perform(post("/api/public/verifications")).andExpect(status().isNotFound());
    }
}
