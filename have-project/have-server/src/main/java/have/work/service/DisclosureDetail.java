package have.work.service;

import java.util.List;

/** AI 사용 신고 (docs/api.md 2.2의 aiDisclosure, 4.3의 aiDisclosureDraft). */
public class DisclosureDetail {

    private final boolean noAiUsed;
    private final String usageScope;
    private final List<ToolDetail> tools;

    public DisclosureDetail(boolean noAiUsed, String usageScope, List<ToolDetail> tools) {
        this.noAiUsed = noAiUsed;
        this.usageScope = usageScope;
        this.tools = tools;
    }

    public boolean isNoAiUsed() {
        return noAiUsed;
    }

    public String getUsageScope() {
        return usageScope;
    }

    public List<ToolDetail> getTools() {
        return tools;
    }
}
