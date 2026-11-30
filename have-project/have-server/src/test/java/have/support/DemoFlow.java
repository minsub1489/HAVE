package have.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import have.common.HashTool;
import have.common.code.WorkStatus;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 서버 전체를 띄우는 테스트(@SpringBootTest)용 도우미 (2단계 가이드라인 3.1 · 7절 6번). 11/30 추가, 공용.
 * 시드 계정으로 로그인하고 진짜 REST 흐름으로 원하는 상태의 작업을 만든다. 다른 사람의 빈을 @MockitoBean으로 바꾸지 않아도 된다.
 *
 * <pre>
 * &#64;SpringBootTest
 * &#64;AutoConfigureMockMvc
 * class RejectFlowTest {
 *     &#64;DynamicPropertySource
 *     static void setDirs(DynamicPropertyRegistry registry) { DemoFlow.setDataDirs(registry); }
 *
 *     &#64;Autowired MockMvc mvc;
 *
 *     &#64;Test
 *     void 반려하면_수정_요청_상태가_된다() throws Exception {
 *         DemoFlow flow = new DemoFlow(mvc);
 *         DemoWork work = flow.createWork("반려 테스트", WorkStatus.APPROVAL_PENDING);
 *         mvc.perform(post("/api/approval-cases/" + work.getCaseId() + "/reject").header("Authorization", flow.getApproverToken()) …
 *     }
 * }
 * </pre>
 *
 * 계정: 작성자 김하늘(1), 검토자 김지은(2), 최종 승인자 박서연(4). 구성원이 아닌 사람은 이도현(3) · 정우진(5).
 * 만들 수 있는 상태: SUBMITTED · CHALLENGE_PENDING · REVIEW_PENDING · IN_REVIEW · APPROVAL_PENDING · APPROVED(1단계 서버의 정상 흐름).
 * REVISION_REQUIRED 등 2단계 상태는 자기 서비스를 이어서 불러 만든다.
 */
public class DemoFlow {

    public static final String PASSWORD = "have-demo-1128";
    public static final String AUTHOR = "haneul@have.test";
    public static final String REVIEWER = "jieun@have.test";
    public static final String APPROVER = "seoyeon@have.test";
    public static final String OUTSIDER = "dohyun@have.test";
    public static final long AUTHOR_ID = 1L;
    public static final long REVIEWER_ID = 2L;
    public static final long APPROVER_ID = 4L;

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final MockMvc mvc;
    private final Map<String, String> tokens = new HashMap<>();

    public DemoFlow(MockMvc mvc) {
        this.mvc = mvc;
    }

    /** 파일 저장 폴더와 서명 키 폴더를 임시 폴더로 돌린다. @DynamicPropertySource에서 부른다 */
    public static void setDataDirs(DynamicPropertyRegistry registry) {
        try {
            String files = Files.createTempDirectory("have-files").toString();
            String keys = Files.createTempDirectory("have-keys").toString();
            registry.add("have.file-store.path", () -> files);
            registry.add("have.signing-key.path", () -> keys);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 그 계정으로 로그인한 Authorization 헤더 값("Bearer …"). 같은 계정은 한 번만 로그인한다 */
    public String getToken(String email) throws Exception {
        String token = tokens.get(email);
        if (token == null) {
            JsonNode body = getJson(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}")), 200);
            token = "Bearer " + body.get("token").asString();
            tokens.put(email, token);
        }
        return token;
    }

    public String getAuthorToken() throws Exception {
        return getToken(AUTHOR);
    }

    public String getReviewerToken() throws Exception {
        return getToken(REVIEWER);
    }

    public String getApproverToken() throws Exception {
        return getToken(APPROVER);
    }

    /** 결과물로 쓸 작은 PDF. tag가 다르면 해시가 다르다 */
    public static byte[] getPdf(String tag) {
        return ("%PDF-1.7\nHAVE demo " + tag + "\n").getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 김하늘의 작업을 만들고 v1을 그 상태까지 진행한다. 검토자는 김지은, 최종 승인자는 박서연, 위험 등급은 보통(과제 2개)이다.
     *
     * @param until SUBMITTED · CHALLENGE_PENDING · REVIEW_PENDING · IN_REVIEW · APPROVAL_PENDING · APPROVED 중 하나
     */
    public DemoWork createWork(String title, WorkStatus until) throws Exception {
        String author = getAuthorToken();
        byte[] pdf = getPdf(title + " " + UUID.randomUUID());
        DemoWork work = new DemoWork(pdf);

        JsonNode created = getJson(mvc.perform(post("/api/works").header(HttpHeaders.AUTHORIZATION, author)
                .contentType(MediaType.APPLICATION_JSON).content(getText(Map.of("title", title, "aiDisclosureDraft",
                        Map.of("noAiUsed", false, "usageScope", "초안 작성에 사용했어요.", "tools", new Object[] {
                                Map.of("toolName", "ChatGPT", "modelName", "ChatGPT", "usageMethod", "초안 작성", "contribution", "") }))))), 201);
        work.setWorkId(created.get("workId").asLong());

        JsonNode version = getJson(mvc.perform(multipart("/api/works/" + work.getWorkId() + "/versions")
                .file(new MockMultipartFile("file", title + ".pdf", "application/pdf", pdf))
                .file(getPart("data", Map.of("fileHash", HashTool.getSha256(pdf))))
                .header(HttpHeaders.AUTHORIZATION, author)), 201);
        work.setVersionId(version.get("versionId").asLong());
        send(post("/api/versions/" + work.getVersionId() + "/contributions"), author,
                Map.of("stage", "DRAFT", "actorType", "AI", "note", "목차와 1차 초안을 생성했어요."), 201);
        getJson(mvc.perform(multipart("/api/versions/" + work.getVersionId() + "/evidences")
                .file(getPart("data", Map.of("type", "WEB_SOURCE", "title", "Chrome 확장 프로그램 공식 문서",
                        "uri", "https://developer.chrome.com/docs/extensions")))
                .header(HttpHeaders.AUTHORIZATION, author)), 201);
        if (until == WorkStatus.SUBMITTED) {
            return work;
        }

        send(post("/api/versions/" + work.getVersionId() + "/risk-assessments"), author, Map.of("aiUsageScore", 2, "importanceScore", 2,
                "evidenceGapScore", 1, "pastFailureScore", 0, "rationale", "핵심 장의 초안을 AI가 작성했고, 팀 제출 문서라 중요도가 높아요."), 201);
        JsonNode request = send(post("/api/versions/" + work.getVersionId() + "/review-requests"), author,
                Map.of("reviewerId", REVIEWER_ID, "approverId", APPROVER_ID, "message", "3장 근거를 중심으로 봐 주세요.",
                        "dueDate", LocalDate.now(ZoneId.of("Asia/Seoul")).plusDays(3).toString()), 201);
        work.setRequestId(request.get("requestId").asLong());
        if (until == WorkStatus.CHALLENGE_PENDING) {
            return work;
        }

        JsonNode challenges = getJson(mvc.perform(get("/api/review-requests/" + work.getRequestId() + "/challenges")
                .header(HttpHeaders.AUTHORIZATION, author)), 200);
        StringBuilder answers = new StringBuilder();
        StringBuilder evaluations = new StringBuilder();
        for (JsonNode challenge : challenges) {
            long challengeId = challenge.get("challengeId").asLong();
            answers.append(answers.isEmpty() ? "" : ",").append("{\"challengeId\":").append(challengeId)
                    .append(",\"answer\":\"버전 ID는 승인 대상을 식별하고, SHA-256은 파일 바이트가 같은지 비교해요.\",\"confidence\":\"HIGH\"}");
            evaluations.append(evaluations.isEmpty() ? "" : ",").append("{\"challengeId\":").append(challengeId)
                    .append(",\"score\":2,\"reason\":\"핵심 주장과 근거를 정확히 설명했어요.\",\"critical\":false}");
        }
        getJson(mvc.perform(post("/api/review-requests/" + work.getRequestId() + "/answers/submit").header(HttpHeaders.AUTHORIZATION, author)
                .contentType(MediaType.APPLICATION_JSON).content("{\"answers\":[" + answers + "]}")), 200);
        if (until == WorkStatus.REVIEW_PENDING) {
            return work;
        }

        String reviewer = getReviewerToken();
        JsonNode started = getJson(mvc.perform(post("/api/review-requests/" + work.getRequestId() + "/review/start")
                .header(HttpHeaders.AUTHORIZATION, reviewer)), 200);
        if (until == WorkStatus.IN_REVIEW) {
            return work;
        }

        StringBuilder checks = new StringBuilder();
        for (JsonNode check : started.get("request").get("review").get("checks")) {
            checks.append(checks.isEmpty() ? "" : ",").append("{\"itemId\":").append(check.get("itemId").asLong()).append(",\"checked\":true}");
        }
        getJson(mvc.perform(post("/api/review-requests/" + work.getRequestId() + "/review/submit").header(HttpHeaders.AUTHORIZATION, reviewer)
                .contentType(MediaType.APPLICATION_JSON).content("{\"evaluations\":[" + evaluations + "],\"checks\":[" + checks
                        + "],\"memo\":\"근거와 답변이 결과물 내용과 맞아요.\"}")), 200);
        if (until == WorkStatus.APPROVAL_PENDING) {
            return work;
        }

        String approver = getApproverToken();
        JsonNode approvalCase = getJson(mvc.perform(get("/api/versions/" + work.getVersionId() + "/approval-case")
                .header(HttpHeaders.AUTHORIZATION, approver)), 200);
        work.setCaseId(approvalCase.get("caseId").asLong());
        JsonNode approved = getJson(mvc.perform(post("/api/approval-cases/" + work.getCaseId() + "/approve")
                .header(HttpHeaders.AUTHORIZATION, approver).header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content("{\"expectedRevision\":" + approvalCase.get("revision").asInt() + "}")), 200);
        work.setApprovalId(approved.get("approval").get("approvalId").asLong());
        work.setCertificateId(approved.get("certificateId").asLong());
        if (until == WorkStatus.APPROVED) {
            return work;
        }
        throw new IllegalArgumentException("DemoFlow가 만들 수 없는 상태입니다: " + until);
    }

    /** JSON 본문으로 부르고 응답 JSON을 돌려준다. 상태 코드가 기대와 다르면 본문과 함께 실패한다 */
    public JsonNode send(MockHttpServletRequestBuilder request, String token, Object body, int expectedStatus) throws Exception {
        return getJson(mvc.perform(request.header(HttpHeaders.AUTHORIZATION, token).contentType(MediaType.APPLICATION_JSON)
                .content(getText(body))), expectedStatus);
    }

    /** multipart의 application/json 파트 */
    public static MockMultipartFile getPart(String name, Object value) {
        return new MockMultipartFile(name, "", "application/json", getText(value).getBytes(StandardCharsets.UTF_8));
    }

    public static String getText(Object value) {
        return JSON.writeValueAsString(value);
    }

    private static JsonNode getJson(org.springframework.test.web.servlet.ResultActions actions, int expectedStatus) throws Exception {
        MvcResult result = actions.andReturn();
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        if (result.getResponse().getStatus() != expectedStatus) {
            throw new AssertionError(result.getRequest().getMethod() + " " + result.getRequest().getRequestURI() + " → "
                    + result.getResponse().getStatus() + " (기대 " + expectedStatus + ") " + body);
        }
        return body.isEmpty() ? null : JSON.readTree(body);
    }
}
