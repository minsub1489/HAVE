package have.review;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;

import have.audit.IAuditLog;
import have.auth.IAuthorization;
import have.auth.TokenService;
import have.common.code.MemberRole;
import have.common.code.WorkStatus;
import have.work.IWorkVersion;
import have.work.ReviewTarget;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.jayway.jsonpath.JsonPath;

/**
 * stub 프로필로 서버 전체를 띄우고 REST 주소로 UC03 · UC04의 정상 흐름을 확인한다(docs/api.md 5.1 → 5.2 → 5.5 → 5.7 → 5.8 → 5.9 → 5.11).
 * B의 빈(진입점 · 서비스 · 저장 대응 · 시드)이 실제로 연결되고, 응답 JSON이 약속한 모양인지 본다.
 * A의 IWorkVersion, D의 IAuditLog · TokenService는 @MockitoBean으로 대신한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext
class ReviewApiFlowTest {

    private static final long WORK = 12L;
    private static final long VERSION = 21L;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private IAuthorization authorization;

    @MockitoBean
    private have.work.service.VersionService works;

    @MockitoBean
    private IAuditLog auditLog;

    @MockitoBean
    private TokenService tokens;

    private WorkStatus status = WorkStatus.SUBMITTED;

    @BeforeEach
    void setUp() {
        when(works.getReviewTarget(anyLong())).thenAnswer(call -> new ReviewTarget(WORK, VERSION, 1, 1, 1L, "HAVE 설계 보고서",
                "report.pdf", status, "ab".repeat(32), "ab".repeat(32), 0, false));
        doAnswer(call -> {
            status = call.getArgument(1);
            return null;
        }).when(works).setWorkStatus(anyLong(), any(WorkStatus.class));
        authorization.addMember(WORK, 1L, MemberRole.AUTHOR);
        when(tokens.getCurrentUserId()).thenReturn(1L);
    }

    @Test
    void 위험_분석부터_검토_통과까지_REST로_진행된다() throws Exception {
        String due = LocalDate.now(ZoneId.of("Asia/Seoul")).plusDays(2).toString();

        mvc.perform(post("/api/versions/21/risk-assessments").contentType(MediaType.APPLICATION_JSON)
                .content("{\"aiUsageScore\":2,\"importanceScore\":2,\"evidenceGapScore\":1,\"pastFailureScore\":0,\"rationale\":\"핵심 장의 초안을 AI가 작성했어요.\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.assessmentSeq").value(1))
                .andExpect(jsonPath("$.total").value(5))
                .andExpect(jsonPath("$.level").value("MEDIUM"))
                .andExpect(jsonPath("$.gate.strategy").value("MediumRiskGate"))
                .andExpect(jsonPath("$.gate.kinds[1]").value("WHAT_IF"));

        MvcResult requested = mvc.perform(post("/api/versions/21/review-requests").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reviewerId\":2,\"approverId\":4,\"message\":\"3장 근거를 중심으로 봐 주세요.\",\"dueDate\":\"" + due + "\"}"))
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

        MvcResult challenges = mvc.perform(get("/api/review-requests/" + requestId + "/challenges"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].kind").value("TEACH_BACK"))
                .andExpect(jsonPath("$[0].rubric").isEmpty())
                .andExpect(jsonPath("$[0].response").isEmpty())
                .andReturn();
        int c1 = JsonPath.read(challenges.getResponse().getContentAsString(), "$[0].challengeId");
        int c2 = JsonPath.read(challenges.getResponse().getContentAsString(), "$[1].challengeId");

        mvc.perform(post("/api/review-requests/" + requestId + "/answers/submit").contentType(MediaType.APPLICATION_JSON)
                .content("{\"answers\":[{\"challengeId\":" + c1 + ",\"answer\":\"짧아요\",\"confidence\":\"HIGH\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fields['answers[0]']").value("1번 답변을 20자 이상 입력해 주세요."));

        String answer = "버전 ID는 승인 대상을 식별하고, SHA-256은 파일 바이트가 같은지 비교해요.";
        mvc.perform(post("/api/review-requests/" + requestId + "/answers/submit").contentType(MediaType.APPLICATION_JSON)
                .content("{\"answers\":[{\"challengeId\":" + c1 + ",\"answer\":\"" + answer + "\",\"confidence\":\"HIGH\"},"
                        + "{\"challengeId\":" + c2 + ",\"answer\":\"" + answer + "\",\"confidence\":\"MEDIUM\"}]}"))
                .andExpect(status().isOk());

        when(tokens.getCurrentUserId()).thenReturn(2L);
        mvc.perform(get("/api/review-requests").param("assignee", "me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].requestId").value(requestId))
                .andExpect(jsonPath("$[0].status").value("REVIEW_PENDING"))
                .andExpect(jsonPath("$[0].author.name").value("김하늘"))
                .andExpect(jsonPath("$[0].level").value("MEDIUM"));

        mvc.perform(post("/api/review-requests/" + requestId + "/review/start"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.halted").value(false))
                .andExpect(jsonPath("$.request.state").value("IN_REVIEW"))
                .andExpect(jsonPath("$.request.review.state").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.request.review.checks[0].criterion").value("등록된 버전의 파일을 직접 열어 확인했어요"))
                .andExpect(jsonPath("$.request.review.checks[0].required").value(true));

        String checks = "[{\"itemId\":1,\"checked\":true},{\"itemId\":2,\"checked\":true},{\"itemId\":3,\"checked\":true},{\"itemId\":4,\"checked\":true}]";
        mvc.perform(post("/api/review-requests/" + requestId + "/review/submit").contentType(MediaType.APPLICATION_JSON)
                .content("{\"evaluations\":[{\"challengeId\":" + c1 + ",\"score\":1,\"reason\":\"보통\",\"critical\":false},"
                        + "{\"challengeId\":" + c2 + ",\"score\":1,\"reason\":\"보통\",\"critical\":false}],\"checks\":" + checks + ",\"memo\":\"메모\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("통과하려면 4점 중 3점 이상이어야 해요 (위험 보통)."));

        mvc.perform(post("/api/review-requests/" + requestId + "/review/submit").contentType(MediaType.APPLICATION_JSON)
                .content("{\"evaluations\":[{\"challengeId\":" + c1 + ",\"score\":2,\"reason\":\"핵심을 정확히 설명했어요.\",\"critical\":false},"
                        + "{\"challengeId\":" + c2 + ",\"score\":2,\"reason\":\"조건 변화를 구체적으로 적었어요.\",\"critical\":false}],"
                        + "\"checks\":" + checks + ",\"memo\":\"근거와 답변이 결과물 내용과 맞아요.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("CLOSED"))
                .andExpect(jsonPath("$.review.state").value("COMPLETED"))
                .andExpect(jsonPath("$.review.feedback.decision").value("PASS"))
                .andExpect(jsonPath("$.review.feedback.evaluationSummary").value("4/4점 · 치명 오류 없음"))
                .andExpect(jsonPath("$.review.reviewDigest").isString());

        org.junit.jupiter.api.Assertions.assertEquals(WorkStatus.APPROVAL_PENDING, status);
    }

    @Test
    void 없는_요청은_404이고_assignee가_me가_아니면_400이다() throws Exception {
        mvc.perform(get("/api/review-requests/999/challenges"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("검토 요청을 찾을 수 없어요."));
        mvc.perform(get("/api/review-requests").param("assignee", "someone"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/review-requests").param("state", "NOPE"))
                .andExpect(status().isBadRequest());
    }
}
