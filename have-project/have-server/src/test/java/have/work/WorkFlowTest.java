package have.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import have.audit.IAuditLog;
import have.auth.AuthAction;
import have.auth.IAuthorization;
import have.auth.TokenService;
import have.auth.User;
import have.common.HashTool;
import have.common.code.MemberRole;
import have.common.code.WorkStatus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A13: 02 전체를 서버에 띄워(stub 프로필, StubPersistence + StorageFileStore) UC01 · UC02 흐름을 진입점부터 확인한다.
 * 01(IAuthorization)과 07(IAuditLog)은 1단계라 Mockito로 대신한다. 통합 뒤에는 대역을 빼고 진짜 구현으로 다시 돌린다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class WorkFlowTest {

    @TempDir
    static Path files;

    @DynamicPropertySource
    static void setFileStore(DynamicPropertyRegistry registry) {
        registry.add("have.file-store.path", () -> files.toString());
    }

    static final byte[] PDF = "%PDF-1.7 HAVE 설계 보고서".getBytes(StandardCharsets.UTF_8);
    static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired
    MockMvc mvc;

    @Autowired
    IWorkVersion workVersion;

    @MockitoBean
    IAuthorization authorization;

    @MockitoBean
    IAuditLog auditLog;

    @MockitoBean
    TokenService tokenService;

    @BeforeEach
    void setUp() {
        User author = new User(1L, "김하늘", "author@have.test", "x");
        when(tokenService.getCurrentUserId()).thenReturn(1L);
        when(authorization.getCurrentUser()).thenReturn(author);
        when(authorization.isAuthorized(eq(1L), anyLong(), eq(AuthAction.EDIT_WORK))).thenReturn(true);
        when(authorization.isAuthorized(eq(1L), anyLong(), eq(AuthAction.VIEW))).thenReturn(true);
        when(authorization.getMemberRole(anyLong(), eq(1L))).thenReturn(Set.of(MemberRole.AUTHOR));
        when(authorization.getMembers(anyLong(), eq(MemberRole.AUTHOR))).thenReturn(List.of(author));
    }

    JsonNode getJson(String body) {
        return JSON.readTree(body);
    }

    @Test
    void 작업_생성부터_버전_등록_기여_근거_조회_내려받기까지() throws Exception {
        String created = mvc.perform(post("/api/works").contentType(MediaType.APPLICATION_JSON).content("""
                        { "title": "HAVE 설계 보고서",
                          "aiDisclosureDraft": { "noAiUsed": false, "usageScope": "초안 작성에 사용했습니다.",
                            "tools": [ { "toolName": "ChatGPT", "modelName": "ChatGPT", "usageMethod": "초안 작성", "contribution": "" } ] } }"""))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        long workId = getJson(created).get("workId").asLong();
        when(authorization.getWorkIds(1L, null)).thenReturn(List.of(workId));

        String version = mvc.perform(multipart("/api/works/" + workId + "/versions")
                        .file(new MockMultipartFile("file", "HAVE 설계 보고서.pdf", "application/pdf", PDF))
                        .file(new MockMultipartFile("data", "", "application/json",
                                ("{\"fileHash\":\"" + HashTool.getSha256(PDF) + "\"}").getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.aiDisclosure.tools[0].toolName").value("ChatGPT"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        long versionId = getJson(version).get("versionId").asLong();

        mvc.perform(post("/api/versions/" + versionId + "/contributions").contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"stage\": \"DRAFT\", \"actorType\": \"AI\", \"note\": \"목차와 1차 초안\" }"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.recordId").value(1));
        mvc.perform(multipart("/api/versions/" + versionId + "/evidences").file(new MockMultipartFile("data", "", "application/json",
                        "{ \"type\": \"WEB_SOURCE\", \"title\": \"공식 문서\", \"uri\": \"https://developer.chrome.com\" }".getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/works/" + workId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.owner.name").value("김하늘"))
                .andExpect(jsonPath("$.aiDisclosureDraft").value((Object) null))
                .andExpect(jsonPath("$.versions[0].contributions[0].note").value("목차와 1차 초안"))
                .andExpect(jsonPath("$.versions[0].evidences[0].uri").value("https://developer.chrome.com"));
        mvc.perform(get("/api/works").param("status", "SUBMITTED"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].latestVersion.versionId").value(versionId));
        mvc.perform(get("/api/versions/" + versionId + "/file")).andExpect(status().isOk()).andExpect(content().bytes(PDF));

        // 03이 통합 뒤에 부를 IWorkVersion: 검토 대상 정보와 상태 변경
        ReviewTarget target = workVersion.getReviewTarget(versionId);
        assertEquals(target.getFileHash(), target.getCurrentFileHash());
        assertEquals("HAVE 설계 보고서.pdf", target.getFileName());
        workVersion.setWorkStatus(workId, WorkStatus.CHALLENGE_PENDING);
        assertEquals(WorkStatus.CHALLENGE_PENDING, workVersion.getReviewTarget(versionId).getStatus());
        mvc.perform(multipart("/api/versions/" + versionId + "/evidences").file(new MockMultipartFile("data", "", "application/json",
                        "{ \"type\": \"WEB_SOURCE\", \"title\": \"늦은 근거\", \"uri\": \"https://a.b\" }".getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isConflict());
    }
}
