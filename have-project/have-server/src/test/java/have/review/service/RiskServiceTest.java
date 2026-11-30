package have.review.service;

import static have.review.ReviewFixture.AUTHOR;
import static have.review.ReviewFixture.REVIEWER;
import static have.review.ReviewFixture.WORK;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.List;

import have.audit.AuditPayload;
import have.common.ApiException;
import have.common.code.AuditAction;
import have.common.code.ChallengeKind;
import have.common.code.RiskLevel;
import have.common.code.WorkStatus;
import have.review.ReviewFixture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

/** 위험 분석(B4, docs/api.md 5.1)의 확인. */
class RiskServiceTest {

    private ReviewFixture f;
    private RiskService service;

    @BeforeEach
    void setUp() {
        f = new ReviewFixture();
        f.putVersion(21L, 1, WorkStatus.SUBMITTED);
        service = new RiskService(f.works, f.auditLog, f.reviews, f.query);
    }

    @Test
    void 점수를_저장하고_합계_등급_규칙을_돌려준다() {
        RiskInfo info = service.assessRisk(21L, new RiskForm(2, 2, 1, 0, "  핵심 장의 초안을 AI가 작성했어요.  "));
        assertEquals(1, info.getAssessmentSeq());
        assertEquals("GP-2026-1", info.getPolicyVersion());
        assertEquals(5, info.getTotal());
        assertEquals(RiskLevel.MEDIUM, info.getLevel());
        assertEquals("MediumRiskGate", info.getGate().getStrategy());
        assertEquals(List.of(ChallengeKind.TEACH_BACK, ChallengeKind.WHAT_IF), info.getGate().getKinds());
        assertEquals(3, info.getGate().getMinScore());
        assertEquals(4, info.getGate().getMaxScore());
        assertEquals("핵심 장의 초안을 AI가 작성했어요.", f.reviews.getLatestRisk(21L).getRationale());
    }

    @Test
    void 이력을_직접_남긴다() {
        service.assessRisk(21L, new RiskForm(2, 2, 1, 0, "근거"));
        ArgumentCaptor<AuditPayload> payload = ArgumentCaptor.forClass(AuditPayload.class);
        verify(f.auditLog).record(org.mockito.ArgumentMatchers.eq(WORK), org.mockito.ArgumentMatchers.eq(AUTHOR),
                org.mockito.ArgumentMatchers.eq(AuditAction.ASSESS_RISK), payload.capture());
        assertEquals(1, payload.getValue().getVersionNo());
        assertEquals("5/10점 · 보통", payload.getValue().getReason());
    }

    @Test
    void 다시_분석하면_순번이_늘어난다() {
        service.assessRisk(21L, new RiskForm(0, 0, 0, 0, "처음"));
        RiskInfo second = service.assessRisk(21L, new RiskForm(3, 3, 2, 2, "다시"));
        assertEquals(2, second.getAssessmentSeq());
        assertEquals(RiskLevel.HIGH, second.getLevel());
        assertEquals(2, f.reviews.getRisks(21L).size());
    }

    @Test
    void AI_미사용_버전이면_AI_사용_비중을_0으로_바꾼다() {
        f.putVersion(21L, 1, WorkStatus.SUBMITTED, true);
        RiskInfo info = service.assessRisk(21L, new RiskForm(3, 1, 0, 0, "AI를 쓰지 않았어요."));
        assertEquals(0, info.getAiUsageScore());
        assertEquals(1, info.getTotal());
        assertEquals(RiskLevel.LOW, info.getLevel());
    }

    @Test
    void 점수가_범위를_벗어나거나_비면_400이다() {
        ApiException e = assertThrows(ApiException.class, () -> service.assessRisk(21L, new RiskForm(4, 0, 0, 0, "근거")));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals("위험 분석 4개 지표를 모두 선택해 주세요.", e.getMessage());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class,
                () -> service.assessRisk(21L, new RiskForm(0, 0, 3, 0, "근거"))).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class,
                () -> service.assessRisk(21L, new RiskForm(0, null, 0, 0, "근거"))).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class,
                () -> service.assessRisk(21L, new RiskForm(0, 0, 0, -1, "근거"))).getStatus());
        verify(f.auditLog, never()).record(anyLong(), any(), any(), any());
    }

    @Test
    void 근거가_비거나_2000자를_넘으면_400이다() {
        ApiException blank = assertThrows(ApiException.class, () -> service.assessRisk(21L, new RiskForm(0, 0, 0, 0, "  ")));
        assertEquals("점수를 매긴 근거를 2,000자 이내로 적어 주세요.", blank.getFields().get("rationale"));
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class,
                () -> service.assessRisk(21L, new RiskForm(0, 0, 0, 0, "가".repeat(2001)))).getStatus());
    }

    @Test
    void 제출_완료_상태가_아니면_409다() {
        f.putVersion(21L, 1, WorkStatus.CHALLENGE_PENDING);
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> service.assessRisk(21L, new RiskForm(0, 0, 0, 0, "근거"))).getStatus());
    }

    @Test
    void 작성자가_아니면_403이다() {
        f.authorization.addMember(WORK, REVIEWER, have.common.code.MemberRole.REVIEWER);
        f.setLogin(REVIEWER);
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class,
                () -> service.assessRisk(21L, new RiskForm(0, 0, 0, 0, "근거"))).getStatus());
        f.setLogin(5L);
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class,
                () -> service.assessRisk(21L, new RiskForm(0, 0, 0, 0, "근거"))).getStatus());
    }
}
