package have.review.model;

/**
 * 위험 평가 (클래스 다이어그램 v3의 RiskAssessment, 테이블 risk_assessment). 담당 B.
 * 버전마다 다시 분석하면 assessmentSeq가 1, 2, …로 늘어난다. 등급은 저장하지 않고 합계와 GATE_POLICY의 경계로 계산한다.
 */
public class RiskAssessment {

    private final long versionId;
    private final int assessmentSeq;
    private final String policyVersion;
    private final int aiUsageScore;
    private final int importanceScore;
    private final int evidenceGapScore;
    private final int pastFailureScore;
    private final String rationale;

    public RiskAssessment(long versionId, int assessmentSeq, String policyVersion, int aiUsageScore, int importanceScore,
            int evidenceGapScore, int pastFailureScore, String rationale) {
        this.versionId = versionId;
        this.assessmentSeq = assessmentSeq;
        this.policyVersion = policyVersion;
        this.aiUsageScore = aiUsageScore;
        this.importanceScore = importanceScore;
        this.evidenceGapScore = evidenceGapScore;
        this.pastFailureScore = pastFailureScore;
        this.rationale = rationale;
    }

    public long getVersionId() {
        return versionId;
    }

    public int getAssessmentSeq() {
        return assessmentSeq;
    }

    public String getPolicyVersion() {
        return policyVersion;
    }

    public int getAiUsageScore() {
        return aiUsageScore;
    }

    public int getImportanceScore() {
        return importanceScore;
    }

    public int getEvidenceGapScore() {
        return evidenceGapScore;
    }

    public int getPastFailureScore() {
        return pastFailureScore;
    }

    public String getRationale() {
        return rationale;
    }

    /** 지표 4개의 합계(0~10). 저장하지 않는다 */
    public int getTotal() {
        return aiUsageScore + importanceScore + evidenceGapScore + pastFailureScore;
    }
}
