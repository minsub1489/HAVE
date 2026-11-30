package have.work.service;

/** AI 신고의 도구 한 줄 (docs/api.md 2.2의 aiDisclosure.tools). */
public class ToolDetail {

    private final int toolSeq;
    private final String toolName;
    private final String modelName;
    private final String usageMethod;
    private final String contribution;

    public ToolDetail(int toolSeq, String toolName, String modelName, String usageMethod, String contribution) {
        this.toolSeq = toolSeq;
        this.toolName = toolName;
        this.modelName = modelName;
        this.usageMethod = usageMethod;
        this.contribution = contribution;
    }

    public int getToolSeq() {
        return toolSeq;
    }

    public String getToolName() {
        return toolName;
    }

    public String getModelName() {
        return modelName;
    }

    public String getUsageMethod() {
        return usageMethod;
    }

    public String getContribution() {
        return contribution;
    }
}
