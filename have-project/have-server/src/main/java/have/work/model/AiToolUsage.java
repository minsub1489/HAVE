package have.work.model;

/**
 * AI 신고의 도구 한 줄 (AI_TOOL_USAGE). 화면 값을 담는 방법은 열린 항목 4의 결정을 따른다.
 * 저장 대응은 have.persistence.work.AiToolUsageMapping이다(가이드라인 5.5).
 */
public class AiToolUsage {

    private final long versionId;
    private final int toolSeq;
    private final String toolName;
    private final String modelName;
    private final String usageMethod;
    private final String contribution;

    public AiToolUsage(long versionId, int toolSeq, String toolName, String modelName, String usageMethod, String contribution) {
        this.versionId = versionId;
        this.toolSeq = toolSeq;
        this.toolName = toolName;
        this.modelName = modelName;
        this.usageMethod = usageMethod;
        this.contribution = contribution;
    }

    public long getVersionId() {
        return versionId;
    }

    /** 1부터 */
    public int getToolSeq() {
        return toolSeq;
    }

    public String getToolName() {
        return toolName;
    }

    public String getModelName() {
        return modelName;
    }

    /** 고른 사용 방식을 쉼표로 이은 값 */
    public String getUsageMethod() {
        return usageMethod;
    }

    public String getContribution() {
        return contribution;
    }
}
