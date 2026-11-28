package have.review.service;

/** 위험 분석 요청 본문 (docs/api.md 5.1). 담당 B, B4. 점수 범위: AI 사용 비중 0~3, 중요도 0~3, 검증 근거 부족 0~2, 과거 실패 0~2. */
public class RiskForm {

    private Integer aiUsageScore;
    private Integer importanceScore;
    private Integer evidenceGapScore;
    private Integer pastFailureScore;
    private String rationale;

    public RiskForm() {
    }

    public RiskForm(Integer aiUsageScore, Integer importanceScore, Integer evidenceGapScore, Integer pastFailureScore, String rationale) {
        this.aiUsageScore = aiUsageScore;
        this.importanceScore = importanceScore;
        this.evidenceGapScore = evidenceGapScore;
        this.pastFailureScore = pastFailureScore;
        this.rationale = rationale;
    }

    public Integer getAiUsageScore() {
        return aiUsageScore;
    }

    public void setAiUsageScore(Integer aiUsageScore) {
        this.aiUsageScore = aiUsageScore;
    }

    public Integer getImportanceScore() {
        return importanceScore;
    }

    public void setImportanceScore(Integer importanceScore) {
        this.importanceScore = importanceScore;
    }

    public Integer getEvidenceGapScore() {
        return evidenceGapScore;
    }

    public void setEvidenceGapScore(Integer evidenceGapScore) {
        this.evidenceGapScore = evidenceGapScore;
    }

    public Integer getPastFailureScore() {
        return pastFailureScore;
    }

    public void setPastFailureScore(Integer pastFailureScore) {
        this.pastFailureScore = pastFailureScore;
    }

    public String getRationale() {
        return rationale;
    }

    public void setRationale(String rationale) {
        this.rationale = rationale;
    }
}
