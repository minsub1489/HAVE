package have.approval;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import have.approval.ApprovalCaseResponse.ApprovalView;
import have.approval.ApprovalCaseResponse.Condition;
import have.approval.ApprovalCaseResponse.RevocationView;
import have.approval.ApprovalCaseResponse.UserRef;
import have.auth.IAuthorization;
import have.auth.TokenService;
import have.common.ApiException;
import have.common.code.ApprovalEffect;
import have.common.code.DecisionState;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** 최종 승인 · 반려 · 철회 진입점 (docs/api.md 6.1 ~ 6.4, 묶음 4 · 6). */
@WebMvcTest(ApprovalController.class)
class ApprovalControllerTest {

    private static final String KEY = "0192bf6a-7a5d-719a-bf7e-bfc1a1de7ef0";
    private static final UserRef APPROVER = new UserRef(4L, "박서연");
    private static final Instant AT = Instant.parse("2026-12-01T02:40:11Z");

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ApprovalService approvals;

    @MockitoBean
    IAuthorization authorization;

    @MockitoBean
    TokenService tokenService;

    @BeforeEach
    void setUp() {
        when(tokenService.getCurrentUserId()).thenReturn(4L);
    }

    private static ApprovalCaseResponse getCase(DecisionState state, String rejection) {
        boolean approved = state == DecisionState.APPROVED;
        return new ApprovalCaseResponse(41L, 12L, 21L, 1, 35L, state, rejection, state == DecisionState.PENDING ? null : AT, 5,
                state == DecisionState.PENDING ? List.of(new Condition("actor", true, "지정 최종 승인자이고 작성자·검토자가 아님")) : List.of(),
                approved ? new ApprovalView(45L, APPROVER, AT, ApprovalEffect.VALID, null) : null, approved ? 51L : null);
    }

    @Test
    void 승인_건_조회는_조건과_잠금_번호를_준다() throws Exception {
        when(approvals.getApprovalCase(21L)).thenReturn(getCase(DecisionState.PENDING, null));
        mvc.perform(get("/api/versions/21/approval-case"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.caseId").value(41))
                .andExpect(jsonPath("$.state").value("PENDING"))
                .andExpect(jsonPath("$.revision").value(5))
                .andExpect(jsonPath("$.conditions[0].key").value("actor"))
                .andExpect(jsonPath("$.conditions[0].ok").value(true))
                .andExpect(jsonPath("$.approval").isEmpty())
                .andExpect(jsonPath("$.certificateId").isEmpty());
    }

    @Test
    void 승인은_키와_잠금_번호를_넘기고_승인_기록을_준다() throws Exception {
        when(approvals.approve(41L, KEY, 5)).thenReturn(getCase(DecisionState.APPROVED, null));
        mvc.perform(post("/api/approval-cases/41/approve").header("Idempotency-Key", KEY.toUpperCase()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"expectedRevision\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approval.approvalId").value(45))
                .andExpect(jsonPath("$.approval.approver.name").value("박서연"))
                .andExpect(jsonPath("$.approval.approvedAt").value("2026-12-01T02:40:11Z"))
                .andExpect(jsonPath("$.approval.effect").value("VALID"))
                .andExpect(jsonPath("$.certificateId").value(51));
    }

    @Test
    void 키가_없거나_UUID가_아니거나_잠금_번호가_없으면_400이다() throws Exception {
        for (String key : new String[] {null, "", "abc"}) {
            var request = post("/api/approval-cases/41/approve").contentType(MediaType.APPLICATION_JSON).content("{\"expectedRevision\":5}");
            mvc.perform(key == null ? request : request.header("Idempotency-Key", key))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Idempotency-Key 헤더에 UUID를 넣어 주세요."));
        }
        mvc.perform(post("/api/approval-cases/41/approve").header("Idempotency-Key", KEY).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("잠금 번호를 확인해 주세요."));
        verify(approvals, never()).approve(anyLong(), any(), anyInt());
    }

    @Test
    void 동시에_온_같은_결정은_한_번_더_불러_결과를_확인한다() throws Exception {
        when(approvals.approve(41L, KEY, 5)).thenThrow(new DuplicateKeyException("uq_approval_case_decision_key"))
                .thenReturn(getCase(DecisionState.APPROVED, null));
        mvc.perform(post("/api/approval-cases/41/approve").header("Idempotency-Key", KEY).contentType(MediaType.APPLICATION_JSON)
                .content("{\"expectedRevision\":5}")).andExpect(status().isOk());
        verify(approvals, times(2)).approve(41L, KEY, 5);
    }

    @Test
    void 반려는_사유를_넘기고_반려된_승인_건을_준다() throws Exception {
        when(approvals.reject(41L, KEY, 5, "결론의 수치가 근거자료와 달라요."))
                .thenReturn(getCase(DecisionState.REJECTED, "결론의 수치가 근거자료와 달라요."));
        mvc.perform(post("/api/approval-cases/41/reject").header("Idempotency-Key", KEY).contentType(MediaType.APPLICATION_JSON)
                .content("{\"expectedRevision\":5,\"reason\":\"결론의 수치가 근거자료와 달라요.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("결론의 수치가 근거자료와 달라요."));

        when(approvals.reject(eq(41L), eq(KEY), eq(5), eq(""))).thenThrow(ApiException.badRequest("반려 사유를 2,000자 이내로 입력해 주세요."));
        mvc.perform(post("/api/approval-cases/41/reject").header("Idempotency-Key", KEY).contentType(MediaType.APPLICATION_JSON)
                .content("{\"expectedRevision\":5,\"reason\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("반려 사유를 2,000자 이내로 입력해 주세요."));
    }

    @Test
    void 철회는_철회가_채워진_승인을_주고_승인한_사람이_아니면_403이다() throws Exception {
        when(approvals.revoke(45L, KEY, "원본 오류")).thenReturn(new ApprovalView(45L, APPROVER, AT, ApprovalEffect.REVOKED,
                new RevocationView(3L, APPROVER, "원본 오류", AT)));
        mvc.perform(post("/api/approvals/45/revoke").header("Idempotency-Key", KEY).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"원본 오류\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.effect").value("REVOKED"))
                .andExpect(jsonPath("$.revocation.actor.userId").value(4))
                .andExpect(jsonPath("$.revocation.reason").value("원본 오류"));

        when(approvals.revoke(46L, KEY, "사유")).thenThrow(ApiException.forbidden("이 버전을 승인한 최종 승인자만 철회할 수 있어요."));
        mvc.perform(post("/api/approvals/46/revoke").header("Idempotency-Key", KEY).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"사유\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("이 버전을 승인한 최종 승인자만 철회할 수 있어요."));
    }
}
