package have.work;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 서버 전체로 보는 수정 요청 · 반려 → 재제출 → 재검토 (UC05, S2 · S3 · S4, 묶음 5 · 6). 대역 없이 DemoFlow로 만든다. */
@SpringBootTest
@AutoConfigureMockMvc
class ResubmitFlowTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String ANSWER = "바뀐 근거에 맞춰 다시 설명해요. 승인은 그 버전의 파일에만 연결돼요.";

    @DynamicPropertySource
    static void setDirs(DynamicPropertyRegistry registry) {
        DemoFlow.setDataDirs(registry);
    }

    @Autowired
    MockMvc mvc;

    private DemoFlow flow;

    @BeforeEach
    void setUp() {
        flow = new DemoFlow(mvc);
    }

    private JsonNode read(String path, String token) throws Exception {
        return JSON.readTree(mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray());
    }

    /** 검토자가 보완 항목 하나로 수정을 요청한다. 보완 항목 ID를 돌려준다 */
    private long requestRevision(DemoWork work) throws Exception {
        JsonNode requested = flow.send(post("/api/review-requests/" + work.getRequestId() + "/review/revision-request"), flow.getReviewerToken(),
                Map.of("evaluations", List.of(), "checks", List.of(), "memo", "3장을 보완해 주세요.",
                        "feedbackItems", List.of(Map.of("targetSection", "3장 2절", "content", "출처 표기가 빠졌어요.")),
                        "dueDate", LocalDate.now(ZoneId.of("Asia/Seoul")).plusDays(2).toString()), 200);
        return requested.get("review").get("feedback").get("items").get(0).get("feedbackItemId").asLong();
    }

    private ResultActions resubmit(DemoWork work, byte[] pdf, Map<String, Object> values) throws Exception {
        Map<String, Object> data = new HashMap<>(Map.of("fileHash", HashTool.getSha256(pdf), "changeNote", "3장 2절의 출처를 보완했어요.", "response", "",
                "responses", List.of()));
        data.putAll(values);
        return mvc.perform(multipart("/api/works/" + work.getWorkId() + "/resubmissions")
                .file(new MockMultipartFile("file", "수정본.pdf", "application/pdf", pdf))
                .file(DemoFlow.getPart("data", data)).header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()));
    }

    private static Map<String, Object> getAnswer(long itemId) {
        return Map.of("responses", List.of(Map.of("feedbackItemId", itemId, "applied", true, "response", "출처 두 곳을 더했어요.")));
    }

    @Test
    void 근거를_그대로_재제출하면_답변이_이어지고_검토를_다시_해서_승인까지_간다() throws Exception {
        DemoWork work = flow.createWork("재제출 그대로", WorkStatus.IN_REVIEW);
        long itemId = requestRevision(work);
        JsonNode before = read("/api/works/" + work.getWorkId(), flow.getAuthorToken()).get("versions").get(0);
        assertEquals("REVIEW", before.get("revisionRound").get("source").asString());
        assertEquals("OPEN", before.get("revisionRound").get("state").asString());

        byte[] pdf = DemoFlow.getPdf("수정본 " + UUID.randomUUID());
        JsonNode result = JSON.readTree(resubmit(work, pdf, getAnswer(itemId)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.basisChanged").value(false))
                .andExpect(jsonPath("$.version.versionNo").value(2))
                .andExpect(jsonPath("$.version.status").value("REVIEW_PENDING"))
                .andExpect(jsonPath("$.version.evidences", hasSize(1)))
                .andExpect(jsonPath("$.version.contributions", hasSize(1)))
                .andExpect(jsonPath("$.version.aiDisclosure.tools", hasSize(1)))
                .andReturn().getResponse().getContentAsByteArray());
        long v2 = result.get("version").get("versionId").asLong();

        JsonNode versions = read("/api/works/" + work.getWorkId(), flow.getAuthorToken()).get("versions");
        assertEquals("REVISION_REQUIRED", versions.get(0).get("status").asString());
        assertEquals("SUBMITTED", versions.get(0).get("revisionRound").get("state").asString());
        assertEquals(v2, versions.get(0).get("revisionRound").get("submittedVersionId").asLong());

        JsonNode request = read("/api/versions/" + v2 + "/review-request", flow.getReviewerToken());
        assertEquals("REQUESTED", request.get("state").asString());
        assertEquals(DemoFlow.REVIEWER_ID, request.get("reviewer").get("userId").asLong());
        assertEquals(5, request.get("risk").get("total").asInt());
        long requestId = request.get("requestId").asLong();
        mvc.perform(get("/api/review-requests/" + requestId + "/challenges").header(HttpHeaders.AUTHORIZATION, flow.getReviewerToken()))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].response.answer", startsWith("버전 ID는")))
                .andExpect(jsonPath("$[0].response.submittedAt").isString())
                .andExpect(jsonPath("$[0].evaluation").isEmpty())
                .andExpect(jsonPath("$[0].reference").isEmpty());
        mvc.perform(get("/api/notifications").header(HttpHeaders.AUTHORIZATION, flow.getReviewerToken()))
                .andExpect(jsonPath("$[?(@.versionId == " + v2 + ")].type", hasItem("RESUBMITTED")));
        mvc.perform(get("/api/works/" + work.getWorkId() + "/history").header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(jsonPath("$[0].action").value("RESUBMIT"))
                .andExpect(jsonPath("$[0].reason").value("v1 피드백 1건 답변 · 3장 2절의 출처를 보완했어요."));

        // 재검토 → 통과 → 승인
        JsonNode started = flow.send(post("/api/review-requests/" + requestId + "/review/start"), flow.getReviewerToken(), Map.of(), 200);
        JsonNode challenges = read("/api/review-requests/" + requestId + "/challenges", flow.getReviewerToken());
        Object[] evaluations = new Object[challenges.size()];
        for (int i = 0; i < evaluations.length; i++) {
            evaluations[i] = Map.of("challengeId", challenges.get(i).get("challengeId").asLong(), "score", 2, "reason", "정확해요.", "critical", false);
        }
        Object[] checks = new Object[started.get("request").get("review").get("checks").size()];
        for (int i = 0; i < checks.length; i++) {
            checks[i] = Map.of("itemId", started.get("request").get("review").get("checks").get(i).get("itemId").asLong(), "checked", true);
        }
        flow.send(post("/api/review-requests/" + requestId + "/review/submit"), flow.getReviewerToken(),
                Map.of("evaluations", evaluations, "checks", checks, "memo", "보완됐어요."), 200);
        JsonNode item = read("/api/versions/" + v2 + "/approval-case", flow.getApproverToken());
        mvc.perform(post("/api/approval-cases/" + item.get("caseId").asLong() + "/approve").header(HttpHeaders.AUTHORIZATION, flow.getApproverToken())
                .header("Idempotency-Key", UUID.randomUUID().toString()).contentType("application/json")
                .content("{\"expectedRevision\":" + item.get("revision").asInt() + "}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("APPROVED"));
    }

    @Test
    void 근거를_바꾸면_이해_확인부터_다시_하고_이전_답변을_참고로_준다() throws Exception {
        DemoWork work = flow.createWork("재제출 근거 변경", WorkStatus.IN_REVIEW);
        long itemId = requestRevision(work);
        Map<String, Object> values = new HashMap<>(getAnswer(itemId));
        values.put("basis", Map.of("aiDisclosure", Map.of("noAiUsed", true, "usageScope", "", "tools", List.of()), "evidences", List.of()));
        JsonNode result = JSON.readTree(resubmit(work, DemoFlow.getPdf("근거 변경 " + UUID.randomUUID()), values).andExpect(status().isCreated())
                .andExpect(jsonPath("$.basisChanged").value(true))
                .andExpect(jsonPath("$.version.status").value("CHALLENGE_PENDING"))
                .andExpect(jsonPath("$.version.aiDisclosure.noAiUsed").value(true))
                .andReturn().getResponse().getContentAsByteArray());
        long v2 = result.get("version").get("versionId").asLong();
        long requestId = read("/api/versions/" + v2 + "/review-request", flow.getAuthorToken()).get("requestId").asLong();
        JsonNode challenges = read("/api/review-requests/" + requestId + "/challenges", flow.getAuthorToken());
        assertEquals(1, challenges.get(0).get("reference").get("versionNo").asInt());
        assertEquals("HIGH", challenges.get(0).get("reference").get("confidence").asString());
        Object[] answers = new Object[challenges.size()];
        for (int i = 0; i < answers.length; i++) {
            answers[i] = Map.of("challengeId", challenges.get(i).get("challengeId").asLong(), "answer", ANSWER, "confidence", "MEDIUM");
        }
        mvc.perform(get("/api/notifications").header(HttpHeaders.AUTHORIZATION, flow.getReviewerToken()))
                .andExpect(jsonPath("$[?(@.versionId == " + v2 + ")]", hasSize(0)));
        flow.send(post("/api/review-requests/" + requestId + "/answers/submit"), flow.getAuthorToken(), Map.of("answers", answers), 200);
        mvc.perform(get("/api/notifications").header(HttpHeaders.AUTHORIZATION, flow.getReviewerToken()))
                .andExpect(jsonPath("$[?(@.versionId == " + v2 + ")].type", hasItem("RESUBMITTED")));
    }

    @Test
    void 반려하면_사유에_답해_재제출하고_승인은_새_버전으로_넘어가지_않는다() throws Exception {
        DemoWork work = flow.createWork("반려 재제출", WorkStatus.APPROVAL_PENDING);
        JsonNode item = read("/api/versions/" + work.getVersionId() + "/approval-case", flow.getApproverToken());
        mvc.perform(post("/api/approval-cases/" + item.get("caseId").asLong() + "/reject").header(HttpHeaders.AUTHORIZATION, flow.getApproverToken())
                .header("Idempotency-Key", UUID.randomUUID().toString()).contentType("application/json")
                .content("{\"expectedRevision\":" + item.get("revision").asInt() + ",\"reason\":\"결론의 수치가 근거자료와 달라요.\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.state").value("REJECTED"));
        JsonNode round = read("/api/works/" + work.getWorkId(), flow.getAuthorToken()).get("versions").get(0).get("revisionRound");
        assertEquals("REJECTION", round.get("source").asString());
        mvc.perform(get("/api/notifications").header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(jsonPath("$[?(@.versionId == " + work.getVersionId() + ")].type", hasItem("REJECTED")));

        byte[] pdf = DemoFlow.getPdf("반려 수정 " + UUID.randomUUID());
        resubmit(work, pdf, Map.of("response", " ")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.response").value("반려 사유에 대한 답변을 2,000자 이내로 입력해 주세요."));
        JsonNode result = JSON.readTree(resubmit(work, pdf, Map.of("response", "수치를 고쳤어요.")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.version.status").value("REVIEW_PENDING")).andReturn().getResponse().getContentAsByteArray());
        mvc.perform(get("/api/versions/" + result.get("version").get("versionId").asLong() + "/approval-case")
                .header(HttpHeaders.AUTHORIZATION, flow.getApproverToken())).andExpect(status().isNotFound());
        mvc.perform(get("/api/works/" + work.getWorkId() + "/history").header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(jsonPath("$[0].reason").value("v1 반려 사유 답변 · 3장 2절의 출처를 보완했어요."));
    }

    @Test
    void 수정_요청을_받지_않았거나_같은_파일이면_409다() throws Exception {
        DemoWork pending = flow.createWork("재제출 거절", WorkStatus.REVIEW_PENDING);
        resubmit(pending, DemoFlow.getPdf("x"), Map.of()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("수정 요청을 받은 버전만 재제출할 수 있어요."));
        DemoWork work = flow.createWork("같은 파일", WorkStatus.IN_REVIEW);
        long itemId = requestRevision(work);
        resubmit(work, work.getFile(), getAnswer(itemId)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("직전 버전과 같은 파일이에요. 수정한 파일을 선택해 주세요."));
    }
}
