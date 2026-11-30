package have.certificate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import have.common.HashTool;
import have.common.code.WorkStatus;
import have.support.DemoFlow;
import have.support.DemoWork;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import tools.jackson.databind.JsonNode;

/** 서버 전체로 보는 승인 → 발급 → 공유 링크 → 공개 검증 (UC06 · UC07 · UC08, S1 · S8, 묶음 4). 증명서 발급은 서명 작업자가 하는 일을 직접 부른다. */
@SpringBootTest
@AutoConfigureMockMvc
class CertificateFlowTest {

    @DynamicPropertySource
    static void setDirs(DynamicPropertyRegistry registry) {
        DemoFlow.setDataDirs(registry);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    CertificateIssuer issuer;

    private DemoFlow flow;

    @BeforeEach
    void setUp() {
        flow = new DemoFlow(mvc);
    }

    private DemoWork createIssued(String title) throws Exception {
        DemoWork work = flow.createWork(title, WorkStatus.APPROVED);
        issuer.issue(work.getApprovalId());
        return work;
    }

    private JsonNode createLink(DemoWork work, Instant expiresAt) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("expiresAt", expiresAt == null ? null : expiresAt.toString());
        return flow.send(post("/api/certificates/" + work.getCertificateId() + "/share-links"), flow.getAuthorToken(), body, 201);
    }

    private ResultActions verify(String token, String fileHash) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("token", token);
        body.put("fileHash", fileHash);
        return mvc.perform(post("/api/public/verifications").contentType(MediaType.APPLICATION_JSON).content(DemoFlow.getText(body)));
    }

    @Test
    void 발급된_증명서를_공유하면_로그인_없이_세_판정을_확인한다() throws Exception {
        DemoWork work = createIssued("공개 검증");
        mvc.perform(get("/api/certificates/" + work.getCertificateId()).header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.signingState").value("READY"))
                .andExpect(jsonPath("$.serial").isString())
                .andExpect(jsonPath("$.effect").value("VALID"))
                .andExpect(jsonPath("$.isLatest").value(true))
                .andExpect(jsonPath("$.shareLinks").isEmpty());

        JsonNode link = createLink(work, Instant.now().plus(7, ChronoUnit.DAYS));
        assertTrue(link.get("url").asString().endsWith("/verify/index.html#" + link.get("token").asString()));
        assertTrue(link.get("qrCode").asString().startsWith("data:image/png;base64,"));
        verify(link.get("token").asString(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.signature").value("PASS"))
                .andExpect(jsonPath("$.effect").value("VALID"))
                .andExpect(jsonPath("$.file").value("NOT_CHECKED"))
                .andExpect(jsonPath("$.approver").value("박서연"));
        verify(link.get("token").asString(), HashTool.getSha256(work.getFile())).andExpect(jsonPath("$.file").value("MATCH"));
        verify(link.get("token").asString(), "0".repeat(64)).andExpect(jsonPath("$.file").value("DIFFERENT"))
                .andExpect(jsonPath("$.signature").value("PASS"));
        mvc.perform(get("/api/certificates?approvalId=" + work.getApprovalId()).header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(jsonPath("$.shareLinks[0].state").value("ACTIVE"))
                .andExpect(jsonPath("$.shareLinks[0].token").doesNotExist());
    }

    @Test
    void 링크_하나를_중지해도_다른_링크와_승인_효력은_그대로다() throws Exception {
        DemoWork work = createIssued("링크 중지");
        JsonNode first = createLink(work, null);
        JsonNode second = createLink(work, null);
        flow.send(post("/api/share-links/" + first.get("linkId").asLong() + "/disable"), flow.getAuthorToken(), Map.of(), 200);
        verify(first.get("token").asString(), null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("승인 기록을 찾을 수 없어요"));
        verify(second.get("token").asString(), null).andExpect(status().isOk()).andExpect(jsonPath("$.effect").value("VALID"));
        mvc.perform(post("/api/share-links/" + first.get("linkId").asLong() + "/disable").header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 중지했거나 없는 링크예요."));
        mvc.perform(get("/api/certificates/" + work.getCertificateId()).header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(jsonPath("$.shareLinks[0].state").value("DISABLED"))
                .andExpect(jsonPath("$.shareLinks[1].state").value("ACTIVE"));
        verify("f".repeat(32), null).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value("승인 기록을 찾을 수 없어요"));
    }

    @Test
    void 발급_전에는_공유할_수_없고_발급된_증명서는_재시도할_수_없으며_구성원만_본다() throws Exception {
        DemoWork work = flow.createWork("발급 전", WorkStatus.APPROVED);
        mvc.perform(post("/api/certificates/" + work.getCertificateId() + "/retry-issue").header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("발급에 실패한 증명서만 다시 시도할 수 있어요."));
        mvc.perform(get("/api/certificates/" + work.getCertificateId()).header(HttpHeaders.AUTHORIZATION, flow.getToken(DemoFlow.OUTSIDER)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/certificates/999999").header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(status().isNotFound());
    }

    @Test
    void 같은_멱등_키로_다시_승인하면_같은_결과이고_다른_키면_409다() throws Exception {
        DemoWork work = flow.createWork("멱등", WorkStatus.APPROVAL_PENDING);
        JsonNode item = new tools.jackson.databind.json.JsonMapper().readTree(mvc.perform(get("/api/versions/" + work.getVersionId() + "/approval-case")
                .header(HttpHeaders.AUTHORIZATION, flow.getApproverToken())).andReturn().getResponse().getContentAsByteArray());
        String path = "/api/approval-cases/" + item.get("caseId").asLong() + "/approve";
        String body = "{\"expectedRevision\":" + item.get("revision").asInt() + "}";
        String key = UUID.randomUUID().toString();
        long[] approvalIds = new long[2];
        for (int i = 0; i < 2; i++) {
            JsonNode approved = new tools.jackson.databind.json.JsonMapper().readTree(mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, flow.getApproverToken())
                    .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
            approvalIds[i] = approved.get("approval").get("approvalId").asLong();
        }
        assertEquals(approvalIds[0], approvalIds[1]);
        mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, flow.getApproverToken()).header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isConflict());
        mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()).header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, flow.getApproverToken()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }
}
