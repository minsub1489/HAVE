package have.review.service;

import java.util.LinkedHashMap;
import java.util.Map;

import have.audit.AuditPayload;
import have.audit.IAuditLog;
import have.auth.AuthAction;
import have.common.ApiException;
import have.common.code.AuditAction;
import have.common.code.RiskLevel;
import have.common.code.WorkStatus;
import have.persistence.review.ReviewRepository;
import have.review.gate.GatePolicy;
import have.review.model.RiskAssessment;
import have.work.IWorkVersion;
import have.work.ReviewTarget;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 위험 분석 (클래스 다이어그램 v3의 RiskService, IReviewAPI.assessRisk, UC03). 담당 B, B4.
 * 지표 4개를 저장하고 등급(저장하지 않음)과 이해 확인 규칙을 돌려준다. 상태가 바뀌지 않으므로 ASSESS_RISK 이력을 직접 남긴다(가이드라인 5.4).
 */
@Service
public class RiskService {

    static final String SCORES_REQUIRED = "위험 분석 4개 지표를 모두 선택해 주세요.";
    static final String RATIONALE_REQUIRED = "점수를 매긴 근거를 2,000자 이내로 적어 주세요.";
    static final String NOT_SUBMITTED = "제출 완료 상태에서만 위험 분석을 할 수 있어요.";
    static final int RATIONALE_MAX = 2000;

    /** 등급의 화면 이름(확장 프로그램 1.1.0의 LEVEL). 이력 사유에 쓴다 */
    static final Map<RiskLevel, String> LEVEL_LABEL = Map.of(RiskLevel.LOW, "낮음", RiskLevel.MEDIUM, "보통", RiskLevel.HIGH, "높음");

    private final IWorkVersion works;
    private final IAuditLog auditLog;
    private final ReviewRepository reviews;
    private final ReviewQuery query;

    public RiskService(IWorkVersion works, IAuditLog auditLog, ReviewRepository reviews, ReviewQuery query) {
        this.works = works;
        this.auditLog = auditLog;
        this.reviews = reviews;
        this.query = query;
    }

    /**
     * 위험 분석 (docs/api.md 5.1). 작성자만, 버전이 SUBMITTED일 때만. 다시 분석하면 순번이 늘어난다.
     * "AI 미사용"으로 신고한 버전이면 AI 사용 비중을 0으로 바꾼다.
     *
     * @return 저장한 위험 평가와 계산한 합계 · 등급 · 이해 확인 규칙
     */
    @Transactional
    public RiskInfo assessRisk(long versionId, RiskForm form) {
        ReviewTarget target = works.getReviewTarget(versionId);
        long userId = query.getCurrentUserId();
        query.setAuthorized(userId, target.getWorkId(), AuthAction.EDIT_WORK);
        if (target.getStatus() != WorkStatus.SUBMITTED) {
            throw ApiException.conflict(NOT_SUBMITTED);
        }
        setValid(form);

        RiskAssessment latest = reviews.getLatestRisk(versionId);
        int seq = latest == null ? 1 : latest.getAssessmentSeq() + 1;
        GatePolicy policy = query.getPolicy(GatePolicy.CURRENT_VERSION);
        int aiUsage = target.isNoAiUsed() ? 0 : form.getAiUsageScore();
        RiskAssessment risk = reviews.saveRisk(new RiskAssessment(versionId, seq, policy.getPolicyVersion(), aiUsage,
                form.getImportanceScore(), form.getEvidenceGapScore(), form.getPastFailureScore(), form.getRationale().trim()));

        RiskLevel level = policy.getLevel(risk.getTotal());
        auditLog.record(target.getWorkId(), userId, AuditAction.ASSESS_RISK,
                AuditPayload.of(target.getVersionNo(), risk.getTotal() + "/10점 · " + LEVEL_LABEL.get(level)));
        return new RiskInfo(risk, policy);
    }

    /** 점수 범위와 근거 길이를 확인한다. 틀리면 400과 칸별 문장. */
    static void setValid(RiskForm form) {
        Map<String, String> fields = new LinkedHashMap<>();
        if (form == null || !isInRange(form.getAiUsageScore(), 3) || !isInRange(form.getImportanceScore(), 3)
                || !isInRange(form.getEvidenceGapScore(), 2) || !isInRange(form.getPastFailureScore(), 2)) {
            fields.put("risk", SCORES_REQUIRED);
        }
        String rationale = form == null ? null : form.getRationale();
        if (rationale == null || rationale.isBlank() || rationale.length() > RATIONALE_MAX) {
            fields.put("rationale", RATIONALE_REQUIRED);
        }
        if (!fields.isEmpty()) {
            throw ApiException.badRequest(fields.values().iterator().next(), fields);
        }
    }

    private static boolean isInRange(Integer score, int max) {
        return score != null && score >= 0 && score <= max;
    }
}
