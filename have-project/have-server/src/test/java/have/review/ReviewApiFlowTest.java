package have.review;

import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;

import have.common.code.WorkStatus;
import have.persistence.FileStore;
import have.support.DemoFlow;
import have.support.DemoWork;
import have.work.IWorkVersion;
import have.work.service.WorkFileKey;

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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

/**
 * stub 프로필로 서버 전체를 띄우고 REST 주소로 UC03 · UC04를 확인한다(docs/api.md 5.1 → 5.2 → 5.5 → 5.7 → 5.8 → 5.9 → 5.10 → 5.11 · 5.12).
 * 2단계 묶음 3에서 다른 서브시스템의 대역을 없애고 DemoFlow로 진짜 흐름을 만든다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ReviewApiFlowTest {

    private static final String ANSWER = "버전 ID는 승인 대상을 식별하고, SHA-256은 파일 바이트가 같은지 비교해요.";
    private static final String CHECKS = "[{\"itemId\":1,\"checked\":true},{\"itemId\":2,\"checked\":true},{\"itemId\":3,\"checked\":true},{\"itemId\":4,\"checked\":true}]";

    @DynamicPropertySource
    static void setDirs(DynamicPropertyRegistry registry) {
        DemoFlow.setDataDirs(registry);
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private IWorkVersion workVersion;

    @Autowired
    private FileStore fileStore;

    private DemoFlow flow;

    @BeforeEach
    void setUp() {
        flow = new DemoFlow(mvc);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token, String body) {
        return request.header(HttpHeaders.AUTHORIZATION, token).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private int[] getChallengeIds(long requestId) throws Exception {
        MvcResult result = mvc.perform(get("/api/review-requests/" + requestId + "/challenges").header(HttpHeaders.AUTHORIZATION, flow.getReviewerToken()))
                .andExpect(status().isOk()).andReturn();
        java.util.List<Integer> ids = JsonPath.read(result.getResponse().getContentAsString(), "$[*].challengeId");
        return ids.stream().mapToInt(Integer::intValue).toArray();
    }

    @Test
    void 위험_분석부터_검토_통과까지_REST로_진행된다() throws Exception {
        String author = flow.getAuthorToken();
        String reviewer = flow.getReviewerToken();
        long versionId = flow.createWork("검토 흐름", WorkStatus.SUBMITTED).getVersionId();
        String due = LocalDate.now(ZoneId.of("Asia/Seoul")).plusDays(2).toString();

        mvc.perform(json(post("/api/versions/" + versionId + "/risk-assessments"), author,
                "{\"aiUsageScore\":2,\"importanceScore\":2,\"evidenceGapScore\":1,\"pastFailureScore\":0,\"rationale\":\"핵심 장의 초안을 AI가 작성했어요.\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.assessmentSeq").value(1))
                .andExpect(jsonPath("$.total").value(5))
                .andExpect(jsonPath("$.level").value("MEDIUM"))
                .andExpect(jsonPath("$.gate.strategy").value("MediumRiskGate"))
                .andExpect(jsonPath("$.gate.kinds[1]").value("WHAT_IF"));

        MvcResult requested = mvc.perform(json(post("/api/versions/" + versionId + "/review-requests"), author,
                "{\"reviewerId\":2,\"approverId\":4,\"message\":\"3장 근거를 중심으로 봐 주세요.\",\"dueDate\":\"" + due + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.state").value("REQUESTED"))
                .andExpect(jsonPath("$.reviewer.userId").value(2))
                .andExpect(jsonPath("$.reviewer.name").value("김지은"))
                .andExpect(jsonPath("$.approver.name").value("박서연"))
                .andExpect(jsonPath("$.dueDate").value(due))
                .andExpect(jsonPath("$.requestedAt").isString())
                .andExpect(jsonPath("$.risk.level").value("MEDIUM"))
                .andExpect(jsonPath("$.review").isEmpty())
                .andReturn();
        int requestId = JsonPath.read(requested.getResponse().getContentAsString(), "$.requestId");
        String path = "/api/review-requests/" + requestId;

        MvcResult challenges = mvc.perform(get(path + "/challenges").header(HttpHeaders.AUTHORIZATION, author))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].kind").value("TEACH_BACK"))
                .andExpect(jsonPath("$[0].rubric").isEmpty())
                .andExpect(jsonPath("$[0].response").isEmpty())
                .andReturn();
        int c1 = JsonPath.read(challenges.getResponse().getContentAsString(), "$[0].challengeId");
        int c2 = JsonPath.read(challenges.getResponse().getContentAsString(), "$[1].challengeId");

        mvc.perform(json(post(path + "/answers/submit"), author, "{\"answers\":[{\"challengeId\":" + c1 + ",\"answer\":\"짧아요\",\"confidence\":\"HIGH\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fields['answers[0]']").value("1번 답변을 20자 이상 입력해 주세요."));
        mvc.perform(json(post(path + "/answers/submit"), author, "{\"answers\":[{\"challengeId\":" + c1 + ",\"answer\":\"" + ANSWER
                + "\",\"confidence\":\"HIGH\"},{\"challengeId\":" + c2 + ",\"answer\":\"" + ANSWER + "\",\"confidence\":\"MEDIUM\"}]}"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/review-requests").param("assignee", "me").header(HttpHeaders.AUTHORIZATION, reviewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].requestId").value(requestId))
                .andExpect(jsonPath("$[0].status").value("REVIEW_PENDING"))
                .andExpect(jsonPath("$[0].author.name").value("김하늘"))
                .andExpect(jsonPath("$[0].level").value("MEDIUM"));

        mvc.perform(post(path + "/review/start").header(HttpHeaders.AUTHORIZATION, reviewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.halted").value(false))
                .andExpect(jsonPath("$.request.state").value("IN_REVIEW"))
                .andExpect(jsonPath("$.request.review.state").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.request.review.checks[0].criterion").value("등록된 버전의 파일을 직접 열어 확인했어요"))
                .andExpect(jsonPath("$.request.review.checks[0].required").value(true));

        mvc.perform(json(put(path + "/review/draft"), reviewer, "{\"evaluations\":[{\"challengeId\":" + c1 + ",\"score\":1,\"reason\":\"쓰는 중\",\"critical\":false}],"
                + "\"checks\":[{\"itemId\":1,\"checked\":true}],\"memo\":\"쓰는 중\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.review.state").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.review.memo").value("쓰는 중"))
                .andExpect(jsonPath("$.review.checks[0].checked").value(true));
        mvc.perform(get(path + "/challenges").header(HttpHeaders.AUTHORIZATION, reviewer))
                .andExpect(jsonPath("$[0].evaluation.score").value(1))
                .andExpect(jsonPath("$[0].rubric").isString());

        mvc.perform(json(post(path + "/review/submit"), reviewer, "{\"evaluations\":[{\"challengeId\":" + c1 + ",\"score\":1,\"reason\":\"보통\",\"critical\":false},"
                + "{\"challengeId\":" + c2 + ",\"score\":1,\"reason\":\"보통\",\"critical\":false}],\"checks\":" + CHECKS + ",\"memo\":\"메모\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("통과하려면 4점 중 3점 이상이어야 해요 (위험 보통)."));
        mvc.perform(json(post(path + "/review/submit"), reviewer, "{\"evaluations\":[{\"challengeId\":" + c1 + ",\"score\":2,\"reason\":\"핵심을 정확히 설명했어요.\",\"critical\":false},"
                + "{\"challengeId\":" + c2 + ",\"score\":2,\"reason\":\"조건 변화를 구체적으로 적었어요.\",\"critical\":false}],"
                + "\"checks\":" + CHECKS + ",\"memo\":\"근거와 답변이 결과물 내용과 맞아요.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("CLOSED"))
                .andExpect(jsonPath("$.review.state").value("COMPLETED"))
                .andExpect(jsonPath("$.review.feedback.decision").value("PASS"))
                .andExpect(jsonPath("$.review.feedback.evaluationSummary").value("4/4점 · 치명 오류 없음"))
                .andExpect(jsonPath("$.review.reviewDigest").isString());
        assertEquals(WorkStatus.APPROVAL_PENDING, workVersion.getReviewTarget(versionId).getStatus());
    }

    @Test
    void 수정을_요청하면_작성자에게_알리고_보완_항목을_조회할_수_있다() throws Exception {
        DemoWork work = flow.createWork("수정 요청 흐름", WorkStatus.IN_REVIEW);
        String path = "/api/review-requests/" + work.getRequestId();
        String due = LocalDate.now(ZoneId.of("Asia/Seoul")).plusDays(2).toString();
        mvc.perform(json(post(path + "/review/revision-request"), flow.getReviewerToken(), "{\"evaluations\":[{\"challengeId\":" + getChallengeIds(work.getRequestId())[0]
                + ",\"score\":1,\"reason\":\"근거 설명이 부족해요.\",\"critical\":false}],\"checks\":[{\"itemId\":1,\"checked\":true}],\"memo\":\"3장의 출처를 보완해 주세요.\","
                + "\"feedbackItems\":[{\"targetSection\":\"3장 2절\",\"content\":\"출처 표기가 빠졌어요.\"}],\"dueDate\":\"" + due + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("CLOSED"))
                .andExpect(jsonPath("$.review.feedback.decision").value("REVISION_REQUIRED"))
                .andExpect(jsonPath("$.review.feedback.items[0].targetSection").value("3장 2절"));
        assertEquals(WorkStatus.REVISION_REQUIRED, workVersion.getReviewTarget(work.getVersionId()).getStatus());

        mvc.perform(get("/api/versions/" + work.getVersionId() + "/review-request").header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(jsonPath("$.review.feedback.items[0].content").value("출처 표기가 빠졌어요."));
        mvc.perform(get("/api/notifications").header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(jsonPath("$[*].type", hasItem("REVISION_REQUESTED")));
        mvc.perform(get("/api/works/" + work.getWorkId() + "/history").header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(jsonPath("$[0].action").value("REQUEST_REVISION"))
                .andExpect(jsonPath("$[0].reason").value("보완 항목 1건 · 기한 " + due));
    }

    @Test
    void 저장된_파일이_바뀌면_검토를_시작하지_않고_중지를_기록한다() throws Exception {
        DemoWork work = flow.createWork("변조 흐름", WorkStatus.REVIEW_PENDING);
        fileStore.put(WorkFileKey.getVersionKey(work.getWorkId(), 1, "변조 흐름.pdf"), DemoFlow.getPdf("바뀐 파일"));
        mvc.perform(post("/api/review-requests/" + work.getRequestId() + "/review/start").header(HttpHeaders.AUTHORIZATION, flow.getReviewerToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.halted").value(true))
                .andExpect(jsonPath("$.message").value("등록된 파일의 해시가 등록 당시 값과 달라요."))
                .andExpect(jsonPath("$.request.review.state").value("HALTED"));
        assertEquals(WorkStatus.REVIEW_PENDING, workVersion.getReviewTarget(work.getVersionId()).getStatus());
        mvc.perform(get("/api/works/" + work.getWorkId() + "/history").header(HttpHeaders.AUTHORIZATION, flow.getReviewerToken()))
                .andExpect(jsonPath("$[0].action").value("HALT_REVIEW"));
    }

    @Test
    void 없는_요청은_404이고_assignee가_me가_아니면_400이다() throws Exception {
        String author = flow.getAuthorToken();
        mvc.perform(get("/api/review-requests/999999/challenges").header(HttpHeaders.AUTHORIZATION, author))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("검토 요청을 찾을 수 없어요."));
        mvc.perform(get("/api/review-requests").param("assignee", "someone").header(HttpHeaders.AUTHORIZATION, author))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/review-requests").param("state", "NOPE").header(HttpHeaders.AUTHORIZATION, author))
                .andExpect(status().isBadRequest());
    }
}
