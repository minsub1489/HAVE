package have.approval;

import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import have.certificate.CertificateIssuer;
import have.common.HashTool;
import have.common.code.WorkStatus;
import have.support.DemoFlow;
import have.support.DemoWork;
import have.work.IWorkVersion;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** 서버 전체로 보는 승인 철회 → 새 버전 → 공개 검증 (UC10, S7, 묶음 6). */
@SpringBootTest
@AutoConfigureMockMvc
class RevokeFlowTest {

    @DynamicPropertySource
    static void setDirs(DynamicPropertyRegistry registry) {
        DemoFlow.setDataDirs(registry);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    CertificateIssuer issuer;

    @Autowired
    IWorkVersion workVersion;

    private DemoFlow flow;

    @BeforeEach
    void setUp() {
        flow = new DemoFlow(mvc);
    }

    private ResultActions revoke(DemoWork work, String token, String key, String reason) throws Exception {
        return mvc.perform(post("/api/approvals/" + work.getApprovalId() + "/revoke").header(HttpHeaders.AUTHORIZATION, token)
                .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(DemoFlow.getText(Map.of("reason", reason))));
    }

    @Test
    void 철회해도_작업_상태는_그대로이고_공개_검증에_철회와_후속_버전이_함께_보인다() throws Exception {
        DemoWork work = flow.createWork("철회", WorkStatus.APPROVED);
        issuer.issue(work.getApprovalId());
        String shareToken = flow.send(post("/api/certificates/" + work.getCertificateId() + "/share-links"), flow.getAuthorToken(),
                java.util.Collections.singletonMap("expiresAt", null), 201).get("token").asString();

        String key = UUID.randomUUID().toString();
        revoke(work, flow.getApproverToken(), key, "원본 데이터의 오류가 확인됐어요.").andExpect(status().isOk())
                .andExpect(jsonPath("$.effect").value("REVOKED"))
                .andExpect(jsonPath("$.revocation.reason").value("원본 데이터의 오류가 확인됐어요."));
        revoke(work, flow.getApproverToken(), key, "원본 데이터의 오류가 확인됐어요.").andExpect(status().isOk());
        revoke(work, flow.getApproverToken(), UUID.randomUUID().toString(), "또 철회").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 철회한 승인이에요."));
        assertEquals(WorkStatus.APPROVED, workVersion.getReviewTarget(work.getVersionId()).getStatus());

        mvc.perform(get("/api/versions/" + work.getVersionId() + "/approval-case").header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(jsonPath("$.approval.effect").value("REVOKED"))
                .andExpect(jsonPath("$.approval.revocation.actor.name").value("박서연"));
        mvc.perform(get("/api/works/" + work.getWorkId() + "/history").header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(jsonPath("$[0].action").value("REVOKE"))
                .andExpect(jsonPath("$[0].reason").value("원본 데이터의 오류가 확인됐어요."));
        for (String token : new String[] {flow.getAuthorToken(), flow.getReviewerToken()}) {
            mvc.perform(get("/api/notifications").header(HttpHeaders.AUTHORIZATION, token))
                    .andExpect(jsonPath("$[?(@.versionId == " + work.getVersionId() + ")].type", hasItem("APPROVAL_REVOKED")));
        }

        byte[] pdf = DemoFlow.getPdf("철회 뒤 " + UUID.randomUUID());
        mvc.perform(multipart("/api/works/" + work.getWorkId() + "/versions")
                .file(new MockMultipartFile("file", "v2.pdf", "application/pdf", pdf))
                .file(DemoFlow.getPart("data", Map.of("fileHash", HashTool.getSha256(pdf), "changeReason", "원본 데이터를 고쳤어요.")))
                .header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.versionNo").value(2));
        mvc.perform(post("/api/public/verifications").contentType(MediaType.APPLICATION_JSON)
                .content(DemoFlow.getText(Map.of("token", shareToken, "fileHash", HashTool.getSha256(work.getFile())))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.effect").value("REVOKED"))
                .andExpect(jsonPath("$.isLatest").value(false))
                .andExpect(jsonPath("$.latestVersionNo").value(2))
                .andExpect(jsonPath("$.signature").value("PASS"))
                .andExpect(jsonPath("$.file").value("MATCH"))
                .andExpect(jsonPath("$.revocationReason").value("원본 데이터의 오류가 확인됐어요."));
    }

    @Test
    void 승인한_사람만_사유를_적어_철회한다() throws Exception {
        DemoWork work = flow.createWork("철회 거절", WorkStatus.APPROVED);
        for (String token : new String[] {flow.getAuthorToken(), flow.getReviewerToken(), flow.getToken(DemoFlow.OUTSIDER)}) {
            revoke(work, token, UUID.randomUUID().toString(), "사유").andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").value("이 버전을 승인한 최종 승인자만 철회할 수 있어요."));
        }
        revoke(work, flow.getApproverToken(), UUID.randomUUID().toString(), " ").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("철회 사유를 2,000자 이내로 입력해 주세요."));
        mvc.perform(post("/api/approvals/999999/revoke").header(HttpHeaders.AUTHORIZATION, flow.getApproverToken())
                .header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"사유\"}"))
                .andExpect(status().isNotFound());
    }
}
