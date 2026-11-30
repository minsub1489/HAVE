package have.audit;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import have.common.code.WorkStatus;
import have.persistence.IPersistence;
import have.persistence.audit.HistoryRepository;
import have.support.DemoFlow;
import have.support.DemoWork;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 서버 전체로 보는 이력과 알림 (UC09, S12, 묶음 7). 한 행을 고쳐 사슬 경고도 본다. */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext
class HistoryFlowTest {

    @DynamicPropertySource
    static void setDirs(DynamicPropertyRegistry registry) {
        DemoFlow.setDataDirs(registry);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    HistoryRepository history;

    @Autowired
    IPersistence persistence;

    @Test
    void 이력은_시간_역순이고_사슬이_이어지며_한_행을_고치면_이상을_알린다() throws Exception {
        DemoFlow flow = new DemoFlow(mvc);
        DemoWork work = flow.createWork("이력 흐름", WorkStatus.APPROVAL_PENDING);
        String token = flow.getAuthorToken();
        String path = "/api/works/" + work.getWorkId();
        mvc.perform(get(path + "/history").header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].action", contains("PASS_REVIEW", "START_REVIEW", "SUBMIT_ANSWERS", "REQUEST_REVIEW", "ASSESS_RISK",
                        "ADD_CONTRIBUTION", "UPLOAD_VERSION", "CREATE_WORK")))
                .andExpect(jsonPath("$[0].actor.name").value("김지은"))
                .andExpect(jsonPath("$[7].versionNo").isEmpty());
        mvc.perform(get(path + "/history?type=review").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(jsonPath("$[*].action", contains("PASS_REVIEW", "START_REVIEW")));
        mvc.perform(get(path + "/history?versionNo=1").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(jsonPath("$[*].versionNo", everyItem(is(1))));
        mvc.perform(get(path + "/status").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(jsonPath("$.eventCount").value(8))
                .andExpect(jsonPath("$.lastEvent.action").value("PASS_REVIEW"));
        mvc.perform(get(path + "/history/chain").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.eventCount").value(8));
        mvc.perform(get(path + "/history").header(HttpHeaders.AUTHORIZATION, flow.getToken(DemoFlow.OUTSIDER))).andExpect(status().isForbidden());

        AuditEvent original = history.getByWork(work.getWorkId()).get(2);
        // Repository는 새 행만 받으므로 저장소를 직접 고쳐 DB에서 한 행이 바뀐 것을 흉내 낸다
        persistence.save(new AuditEvent(original.getEventId(), original.getWorkId(), original.getVersionNo(), original.getActorId(), original.getAction(),
                "고친 사유", original.getOccurredAt(), original.getPrevHash(), original.getEventHash()));
        mvc.perform(get(path + "/history/chain").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.brokenEventId").value(original.getEventId()));
    }

    @Test
    void 알림을_읽으면_읽은_시각이_남고_남의_알림은_404다() throws Exception {
        DemoFlow flow = new DemoFlow(mvc);
        DemoWork work = flow.createWork("알림 흐름", WorkStatus.REVIEW_PENDING);
        JsonNode list = new JsonMapper().readTree(mvc.perform(get("/api/notifications?unread=true").header(HttpHeaders.AUTHORIZATION, flow.getReviewerToken()))
                .andReturn().getResponse().getContentAsByteArray());
        JsonNode first = list.get(0);
        assertEquals("ANSWERS_SUBMITTED", first.get("type").asString());
        assertEquals(work.getVersionId(), first.get("versionId").asLong());
        long id = first.get("notificationId").asLong();
        mvc.perform(post("/api/notifications/" + id + "/read").header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken())).andExpect(status().isNotFound());
        JsonNode read = flow.send(post("/api/notifications/" + id + "/read"), flow.getReviewerToken(), Map.of(), 200);
        assertEquals(read.get("readAt").asString(),
                flow.send(post("/api/notifications/" + id + "/read"), flow.getReviewerToken(), Map.of(), 200).get("readAt").asString(), "이미 읽은 알림은 그대로");
        mvc.perform(get("/api/notifications?unread=true").header(HttpHeaders.AUTHORIZATION, flow.getReviewerToken()))
                .andExpect(jsonPath("$[?(@.notificationId == " + id + ")]").isEmpty());
        mvc.perform(get("/api/notifications").header(HttpHeaders.AUTHORIZATION, flow.getReviewerToken()))
                .andExpect(jsonPath("$[0].readAt", startsWith("20")));
    }
}
