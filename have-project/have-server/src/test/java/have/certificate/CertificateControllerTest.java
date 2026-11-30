package have.certificate;

import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import have.approval.ApprovalCaseResponse.UserRef;
import have.auth.IAuthorization;
import have.auth.TokenService;
import have.certificate.CertificateService.CertificateView;
import have.certificate.CertificateService.CreatedShareLink;
import have.certificate.CertificateService.ShareLinkView;
import have.common.ApiException;
import have.common.code.ApprovalEffect;
import have.common.code.SigningState;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** 증명서 · 공유 링크 진입점 (docs/api.md 7.1 ~ 7.4, 묶음 4). */
@WebMvcTest(CertificateController.class)
class CertificateControllerTest {

    private static final Instant AT = Instant.parse("2026-12-01T02:40:15Z");
    private static final String TOKEN = "3f9c2a7d5b1e4c0f8a6d2b9e7c4f1a3d";

    @Autowired
    MockMvc mvc;

    @MockitoBean
    CertificateService certificates;

    @MockitoBean
    IAuthorization authorization;

    @MockitoBean
    TokenService tokenService;

    @BeforeEach
    void setUp() {
        when(tokenService.getCurrentUserId()).thenReturn(1L);
    }

    private static CertificateView getView(SigningState state) {
        boolean ready = state == SigningState.READY;
        return new CertificateView(51L, 45L, 12L, 21L, 1, "HAVE 설계 보고서", "보고서.pdf", "9f".repeat(32), state,
                ready ? "HAVE-2612-9F3A1C" : null, ready ? "have-key-1" : null, ready ? AT : null, ready ? "9f".repeat(32) : null,
                new UserRef(4L, "박서연"), AT, new UserRef(2L, "김지은"), ApprovalEffect.VALID, 1, true, null, ready ? 0 : 1,
                List.of(new ShareLinkView(61L, "ACTIVE", null, null)));
    }

    @Test
    void 증명서_조회는_ID와_승인_ID로_된다() throws Exception {
        when(certificates.getCertificate(51L)).thenReturn(getView(SigningState.READY));
        when(certificates.getCertificateByApproval(45L)).thenReturn(getView(SigningState.READY));
        for (String path : List.of("/api/certificates/51", "/api/certificates?approvalId=45")) {
            mvc.perform(get(path)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.certificateId").value(51))
                    .andExpect(jsonPath("$.signingState").value("READY"))
                    .andExpect(jsonPath("$.serial").value("HAVE-2612-9F3A1C"))
                    .andExpect(jsonPath("$.isLatest").value(true))
                    .andExpect(jsonPath("$.approver.name").value("박서연"))
                    .andExpect(jsonPath("$.shareLinks[0].state").value("ACTIVE"))
                    .andExpect(jsonPath("$.signature").doesNotExist())
                    .andExpect(jsonPath("$.shareLinks[0].tokenHash").doesNotExist());
        }
    }

    @Test
    void 없는_증명서는_404다() throws Exception {
        when(certificates.getCertificate(99L)).thenThrow(ApiException.notFound("증명서를 찾을 수 없어요."));
        mvc.perform(get("/api/certificates/99")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("증명서를 찾을 수 없어요."));
    }

    @Test
    void 공유_링크는_201이고_토큰과_주소와_QR을_한_번만_준다() throws Exception {
        when(certificates.createShareLink(51L, null)).thenReturn(new CreatedShareLink(61L, TOKEN, null));
        mvc.perform(post("/api/certificates/51/share-links").contentType(MediaType.APPLICATION_JSON).content("{\"expiresAt\":null}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.linkId").value(61))
                .andExpect(jsonPath("$.token").value(TOKEN))
                .andExpect(jsonPath("$.url").value(endsWith("/verify/index.html#" + TOKEN)))
                .andExpect(jsonPath("$.state").value("ACTIVE"))
                .andExpect(jsonPath("$.expiresAt").isEmpty())
                .andExpect(jsonPath("$.qrCode").value(startsWith("data:image/png;base64,")));
    }

    @Test
    void 발급_전_공유는_409이고_지난_만료는_400이다() throws Exception {
        when(certificates.createShareLink(51L, null)).thenThrow(ApiException.conflict("발급이 끝난 증명서만 공유할 수 있어요."));
        mvc.perform(post("/api/certificates/51/share-links").contentType(MediaType.APPLICATION_JSON).content("{\"expiresAt\":null}"))
                .andExpect(status().isConflict());
        when(certificates.createShareLink(51L, AT)).thenThrow(ApiException.badRequest("공유 링크 만료 시각은 현재보다 뒤여야 해요."));
        mvc.perform(post("/api/certificates/51/share-links").contentType(MediaType.APPLICATION_JSON)
                .content("{\"expiresAt\":\"2026-12-01T02:40:15Z\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("공유 링크 만료 시각은 현재보다 뒤여야 해요."));
    }

    @Test
    void 발급_재시도는_발급_중인_증명서를_준다() throws Exception {
        when(certificates.retryIssue(51L)).thenReturn(getView(SigningState.PENDING));
        mvc.perform(post("/api/certificates/51/retry-issue")).andExpect(status().isOk())
                .andExpect(jsonPath("$.signingState").value("PENDING"))
                .andExpect(jsonPath("$.serial").isEmpty())
                .andExpect(jsonPath("$.retryCount").value(1));
        when(certificates.retryIssue(52L)).thenThrow(ApiException.conflict("발급에 실패한 증명서만 다시 시도할 수 있어요."));
        mvc.perform(post("/api/certificates/52/retry-issue")).andExpect(status().isConflict());
    }

    @Test
    void 공유_링크_중지는_중지_시각을_준다() throws Exception {
        when(certificates.disableShareLink(61L)).thenReturn(new ShareLinkView(61L, "DISABLED", null, AT));
        mvc.perform(post("/api/share-links/61/disable")).andExpect(status().isOk())
                .andExpect(jsonPath("$.linkId").value(61))
                .andExpect(jsonPath("$.state").value("DISABLED"))
                .andExpect(jsonPath("$.disabledAt").value("2026-12-01T02:40:15Z"));
        when(certificates.disableShareLink(62L)).thenThrow(ApiException.conflict("이미 중지했거나 없는 링크예요."));
        mvc.perform(post("/api/share-links/62/disable")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 중지했거나 없는 링크예요."));
    }
}
