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
import java.util.Map;

import have.common.code.WorkStatus;
import have.support.DemoFlow;
import have.support.DemoWork;
import have.work.IWorkVersion;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;

/** 서버 전체로 보는 답변 임시 저장과 검토 요청 취소 (UC03 대안 흐름, S5, 묶음 2). */
@SpringBootTest
@AutoConfigureMockMvc
class CancelFlowTest {

    @DynamicPropertySource
    static void setDirs(DynamicPropertyRegistry registry) {
        DemoFlow.setDataDirs(registry);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    IWorkVersion workVersion;

    @Test
    void 취소하면_제출_완료로_돌아가고_이력과_알림이_남으며_다시_요청할_수_있다() throws Exception {
        DemoFlow flow = new DemoFlow(mvc);
        DemoWork work = flow.createWork("취소 흐름", WorkStatus.REVIEW_PENDING);
        flow.send(post("/api/review-requests/" + work.getRequestId() + "/cancel"), flow.getAuthorToken(), Map.of("reason", "파일을 잘못 올렸어요."), 200);
        assertEquals(WorkStatus.SUBMITTED, workVersion.getReviewTarget(work.getVersionId()).getStatus());

        mvc.perform(get("/api/works/" + work.getWorkId() + "/history").header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].action").value("CANCEL_REQUEST"))
                .andExpect(jsonPath("$[0].reason").value("파일을 잘못 올렸어요."));
        mvc.perform(get("/api/notifications").header(HttpHeaders.AUTHORIZATION, flow.getReviewerToken()))
                .andExpect(jsonPath("$[*].type", hasItem("REQUEST_CANCELED")));
        mvc.perform(get("/api/versions/" + work.getVersionId() + "/review-request").header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(jsonPath("$.state").value("CANCELED"));

        flow.send(post("/api/versions/" + work.getVersionId() + "/risk-assessments"), flow.getAuthorToken(), Map.of("aiUsageScore", 1,
                "importanceScore", 1, "evidenceGapScore", 0, "pastFailureScore", 0, "rationale", "다시 봤어요."), 201);
        JsonNode again = flow.send(post("/api/versions/" + work.getVersionId() + "/review-requests"), flow.getAuthorToken(),
                Map.of("reviewerId", 3, "approverId", 5, "message", "", "dueDate", LocalDate.now(ZoneId.of("Asia/Seoul")).plusDays(1).toString()), 201);
        assertEquals("REQUESTED", again.get("state").asString());
        mvc.perform(get("/api/works/" + work.getWorkId()).header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(jsonPath("$.reviewer.userId").value(3))
                .andExpect(jsonPath("$.approver.userId").value(5))
                .andExpect(jsonPath("$.versions[0].status").value("CHALLENGE_PENDING"));
    }

    @Test
    void 검토가_시작되면_취소할_수_없다() throws Exception {
        DemoFlow flow = new DemoFlow(mvc);
        DemoWork work = flow.createWork("취소 거절", WorkStatus.IN_REVIEW);
        mvc.perform(post("/api/review-requests/" + work.getRequestId() + "/cancel").header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"사유\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("검토가 시작되기 전에만 요청을 취소할 수 있어요."));
    }

    @Test
    void 임시_저장한_답변은_다시_조회해도_남고_검토자에게는_제출_전_상태로_보인다() throws Exception {
        DemoFlow flow = new DemoFlow(mvc);
        DemoWork work = flow.createWork("임시 저장", WorkStatus.CHALLENGE_PENDING);
        String path = "/api/review-requests/" + work.getRequestId();
        JsonNode challenges = new tools.jackson.databind.json.JsonMapper().readTree(mvc.perform(get(path + "/challenges")
                .header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken())).andReturn().getResponse().getContentAsByteArray());
        flow.send(put(path + "/answers"), flow.getAuthorToken(), Map.of("answers", new Object[] {
                Map.of("challengeId", challenges.get(0).get("challengeId").asLong(), "answer", "쓰는 중", "confidence", "LOW") }), 200);
        mvc.perform(get(path + "/challenges").header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(jsonPath("$[0].response.answer").value("쓰는 중"))
                .andExpect(jsonPath("$[0].response.confidence").value("LOW"))
                .andExpect(jsonPath("$[0].response.submittedAt").isEmpty())
                .andExpect(jsonPath("$[1].response").isEmpty());
        assertEquals(WorkStatus.CHALLENGE_PENDING, workVersion.getReviewTarget(work.getVersionId()).getStatus());
    }
}
