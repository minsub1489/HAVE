package have.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import have.common.HashTool;
import have.common.code.WorkStatus;
import have.support.DemoFlow;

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

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A13: 서버 전체를 띄워(stub 프로필, StubPersistence + StorageFileStore) UC01 · UC02 흐름을 진입점부터 확인한다.
 * 2단계 묶음 5에서 다른 서브시스템의 대역을 없애고 DemoFlow의 로그인으로 진짜 구현을 쓴다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class WorkFlowTest {

    static final byte[] PDF = "%PDF-1.7 HAVE 설계 보고서".getBytes(StandardCharsets.UTF_8);
    static final JsonMapper JSON = JsonMapper.builder().build();

    @DynamicPropertySource
    static void setDirs(DynamicPropertyRegistry registry) {
        DemoFlow.setDataDirs(registry);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    IWorkVersion workVersion;

    private static MockMultipartFile getPart(String json) {
        return new MockMultipartFile("data", "", "application/json", json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void 작업_생성부터_버전_등록_기여_근거_조회_내려받기까지() throws Exception {
        String token = new DemoFlow(mvc).getAuthorToken();
        JsonNode created = JSON.readTree(mvc.perform(post("/api/works").header(HttpHeaders.AUTHORIZATION, token).contentType(MediaType.APPLICATION_JSON).content("""
                        { "title": "HAVE 설계 보고서",
                          "aiDisclosureDraft": { "noAiUsed": false, "usageScope": "초안 작성에 사용했습니다.",
                            "tools": [ { "toolName": "ChatGPT", "modelName": "ChatGPT", "usageMethod": "초안 작성", "contribution": "" } ] } }"""))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsByteArray());
        long workId = created.get("workId").asLong();

        JsonNode version = JSON.readTree(mvc.perform(multipart("/api/works/" + workId + "/versions")
                        .file(new MockMultipartFile("file", "HAVE 설계 보고서.pdf", "application/pdf", PDF))
                        .file(getPart("{\"fileHash\":\"" + HashTool.getSha256(PDF) + "\"}")).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.aiDisclosure.tools[0].toolName").value("ChatGPT"))
                .andReturn().getResponse().getContentAsByteArray());
        long versionId = version.get("versionId").asLong();

        mvc.perform(post("/api/versions/" + versionId + "/contributions").header(HttpHeaders.AUTHORIZATION, token).contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"stage\": \"DRAFT\", \"actorType\": \"AI\", \"note\": \"목차와 1차 초안\" }"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.recordId").value(1));
        mvc.perform(multipart("/api/versions/" + versionId + "/evidences").file(getPart(
                        "{ \"type\": \"WEB_SOURCE\", \"title\": \"공식 문서\", \"uri\": \"https://developer.chrome.com\" }"))
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/works/" + workId).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.owner.name").value("김하늘"))
                .andExpect(jsonPath("$.aiDisclosureDraft").value((Object) null))
                .andExpect(jsonPath("$.versions[0].contributions[0].note").value("목차와 1차 초안"))
                .andExpect(jsonPath("$.versions[0].evidences[0].uri").value("https://developer.chrome.com"))
                .andExpect(jsonPath("$.versions[0].revisionRound").isEmpty());
        mvc.perform(get("/api/works").param("status", "SUBMITTED").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].latestVersion.versionId").value(versionId));
        mvc.perform(get("/api/versions/" + versionId + "/file").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk()).andExpect(content().bytes(PDF));
        mvc.perform(get("/api/versions/" + versionId + "/file")).andExpect(status().isUnauthorized());

        // 03이 부르는 IWorkVersion: 검토 대상 정보
        ReviewTarget target = workVersion.getReviewTarget(versionId);
        assertEquals(target.getFileHash(), target.getCurrentFileHash());
        assertEquals("HAVE 설계 보고서.pdf", target.getFileName());
        assertEquals(WorkStatus.SUBMITTED, target.getStatus());
        assertEquals(null, workVersion.getBaseVersionId(versionId));
    }

    @Test
    void 검토를_요청한_뒤에는_근거자료를_바꿀_수_없다() throws Exception {
        DemoFlow flow = new DemoFlow(mvc);
        long versionId = flow.createWork("근거 잠금", WorkStatus.CHALLENGE_PENDING).getVersionId();
        mvc.perform(multipart("/api/versions/" + versionId + "/evidences").file(getPart(
                        "{ \"type\": \"WEB_SOURCE\", \"title\": \"늦은 근거\", \"uri\": \"https://a.b\" }")).header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("검토 요청 뒤에는 근거자료를 바꿀 수 없어요."));
    }
}
