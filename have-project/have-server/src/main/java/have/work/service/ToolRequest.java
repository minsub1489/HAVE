package have.work.service;

/** AI 신고의 도구 한 줄 (요청 본문). 화면 값을 담는 법은 열린 항목 4의 결정: toolName = 입력값, modelName = 같은 값, usageMethod = 고른 사용 방식을 쉼표로 이은 값. */
public class ToolRequest {

    private String toolName;
    private String modelName;
    private String usageMethod;
    private String contribution;

    public ToolRequest() {
    }

    public ToolRequest(String toolName, String modelName, String usageMethod, String contribution) {
        this.toolName = toolName;
        this.modelName = modelName;
        this.usageMethod = usageMethod;
        this.contribution = contribution;
    }

    public String getToolName() {
        return toolName;
    }

    public void setToolName(String toolName) {
        this.toolName = toolName;
    }

    public String getModelName() {
        return modelName;
    }

    public void setModelName(String modelName) {
        this.modelName = modelName;
    }

    public String getUsageMethod() {
        return usageMethod;
    }

    public void setUsageMethod(String usageMethod) {
        this.usageMethod = usageMethod;
    }

    public String getContribution() {
        return contribution;
    }

    public void setContribution(String contribution) {
        this.contribution = contribution;
    }
}
