package have.support;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import have.common.code.WorkStatus;
import have.review.ConfirmedResult;
import have.review.FeedbackPoint;
import have.review.IReviewResult;
import have.work.IWorkVersion;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * DemoFlow가 대역 없이 네 서브시스템의 진짜 구현으로 각 상태를 만드는지 확인한다(2단계 기반).
 * 2단계에 더한 계약(수정 회차의 버전, 보완 항목 조회, 주소 형식 오류 400)도 여기서 본다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class DemoFlowTest {

    @DynamicPropertySource
    static void setDirs(DynamicPropertyRegistry registry) {
        DemoFlow.setDataDirs(registry);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    IWorkVersion workVersion;

    @Autowired
    IReviewResult reviewResult;

    @Test
    void 상태마다_진짜_흐름으로_작업을_만든다() throws Exception {
        DemoFlow flow = new DemoFlow(mvc);
        for (WorkStatus status : List.of(WorkStatus.SUBMITTED, WorkStatus.CHALLENGE_PENDING, WorkStatus.REVIEW_PENDING,
                WorkStatus.IN_REVIEW, WorkStatus.APPROVAL_PENDING, WorkStatus.APPROVED)) {
            DemoWork work = flow.createWork("상태 " + status, status);
            assertEquals(status, workVersion.getReviewTarget(work.getVersionId()).getStatus());
        }
    }

    @Test
    void 승인까지_가면_승인_건과_증명서_ID가_있다() throws Exception {
        DemoFlow flow = new DemoFlow(mvc);
        DemoWork work = flow.createWork("승인 완료", WorkStatus.APPROVED);

        assertNotNull(work.getCaseId());
        assertNotNull(work.getApprovalId());
        mvc.perform(get("/api/certificates/" + work.getCertificateId()).header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.approvalId").value(work.getApprovalId()));
        mvc.perform(get("/api/works/" + work.getWorkId()).header(HttpHeaders.AUTHORIZATION, flow.getToken(DemoFlow.OUTSIDER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void 수정_회차는_받은_버전과_함께_저장되고_보완_항목은_빈_목록이다() throws Exception {
        DemoFlow flow = new DemoFlow(mvc);
        DemoWork work = flow.createWork("수정 회차", WorkStatus.APPROVAL_PENDING);
        ConfirmedResult result = reviewResult.getConfirmedResult(work.getVersionId());

        // 통과한 검토에는 보완 항목이 없다. 수정 요청(B13)이 생기면 항목이 나온다.
        assertTrue(reviewResult.getFeedbackItems(result.getReviewId()).isEmpty());
        // 승인 조건 문구에 붙는 점수 · 체크리스트 요약(C, PR #6)
        assertTrue(result.getSummary().contains("체크리스트"));

        List<FeedbackPoint> none = reviewResult.getFeedbackItems(999_999L);
        assertTrue(none.isEmpty());
    }

    @Test
    void 주소의_숫자_자리에_글자가_오면_400이다() throws Exception {
        DemoFlow flow = new DemoFlow(mvc);
        mvc.perform(get("/api/works/abc").header(HttpHeaders.AUTHORIZATION, flow.getAuthorToken()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
}
