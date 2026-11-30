package have.certificate;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import have.common.code.WorkStatus;
import have.support.DemoFlow;
import have.support.DemoWork;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 발급 실패 → 재시도 (UC07 예외, S9, 묶음 4). 서명 키 폴더 자리에 파일을 두어 서명을 실패시키고, 치운 뒤 재시도한다.
 * 떠 있는 서버에서는 서명을 일부러 실패시킬 수 없어 scenario-check 대신 여기서 본다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class IssueRetryFlowTest {

    private static Path keys;

    @DynamicPropertySource
    static void setDirs(DynamicPropertyRegistry registry) throws IOException {
        Path root = Files.createTempDirectory("have-retry");
        keys = Files.createFile(root.resolve("keys"));   // 폴더가 아니라 파일이라 키를 만들지 못한다
        registry.add("have.file-store.path", () -> root.resolve("files").toString());
        registry.add("have.signing-key.path", () -> keys.toString());
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    CertificateIssuer issuer;

    @Test
    void 발급에_실패해도_승인은_유효하고_재시도하면_발급된다() throws Exception {
        DemoFlow flow = new DemoFlow(mvc);
        DemoWork work = flow.createWork("발급 실패", WorkStatus.APPROVED);
        issuer.issue(work.getApprovalId());
        String path = "/api/certificates/" + work.getCertificateId();
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(jsonPath("$.signingState").value("FAILED"))
                .andExpect(jsonPath("$.effect").value("VALID"))
                .andExpect(jsonPath("$.retryCount").value(1));
        mvc.perform(get("/api/works/" + work.getWorkId()).header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(jsonPath("$.versions[0].status").value("APPROVED"));

        Files.delete(keys);
        flow.send(post(path + "/retry-issue"), flow.getAuthorToken(), Map.of(), 200);
        issuer.issue(work.getApprovalId());
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.signingState").value("READY"));
        mvc.perform(get("/api/works/" + work.getWorkId() + "/history?type=approval").header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(jsonPath("$[*].action", contains("ISSUE_CERTIFICATE", "RETRY_ISSUE", "ISSUE_FAILED", "APPROVE")));
    }
}
