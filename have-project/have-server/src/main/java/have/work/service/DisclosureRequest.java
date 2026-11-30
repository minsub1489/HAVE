package have.work.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.common.CanonicalJson;
import have.work.model.AiDisclosure;
import have.work.model.AiToolUsage;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * AI 사용 신고 (요청 본문 aiDisclosureDraft · aiDisclosure, docs/api.md 4.1).
 * 작업을 만들 때는 WORK.ai_disclosure_draft에 JSON으로 두고(getJson), 버전을 등록할 때 AI_DISCLOSURE · AI_TOOL_USAGE로 고정한다.
 * "AI 미사용"이면 사용 범위는 빈 문자열, 도구는 없음으로 맞춘다.
 */
public class DisclosureRequest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private Boolean noAiUsed;
    private String usageScope;
    private List<ToolRequest> tools = new ArrayList<>();

    public DisclosureRequest() {
    }

    public DisclosureRequest(Boolean noAiUsed, String usageScope, List<ToolRequest> tools) {
        this.noAiUsed = noAiUsed;
        this.usageScope = usageScope;
        this.tools = tools == null ? new ArrayList<>() : new ArrayList<>(tools);
    }

    public Boolean getNoAiUsed() {
        return noAiUsed;
    }

    public void setNoAiUsed(Boolean noAiUsed) {
        this.noAiUsed = noAiUsed;
    }

    public String getUsageScope() {
        return usageScope;
    }

    public void setUsageScope(String usageScope) {
        this.usageScope = usageScope;
    }

    public List<ToolRequest> getTools() {
        return tools;
    }

    public void setTools(List<ToolRequest> tools) {
        this.tools = tools == null ? new ArrayList<>() : tools;
    }

    /**
     * 칸별 오류 문장. 비면 올바르다 (WorkService.isValidDisclosure의 내용, 등록 마법사 2단계의 규칙).
     * 길이 제한은 AI_DISCLOSURE · AI_TOOL_USAGE 열의 형식과 같다.
     */
    public Map<String, String> getErrors() {
        Map<String, String> errors = new LinkedHashMap<>();
        if (noAiUsed == null) {
            errors.put("noAiUsed", "AI 사용 여부를 선택해 주세요.");
            return errors;
        }
        if (noAiUsed) {
            return errors;
        }
        if (!TextRules.isText(usageScope, 5000)) {
            errors.put("usageScope", "AI 사용 범위를 5,000자 이내로 입력해 주세요.");
        }
        if (tools.isEmpty()) {
            errors.put("tools", "AI 도구·모델을 100자 이내로 입력해 주세요.");
        }
        for (int i = 0; i < tools.size(); i++) {
            ToolRequest tool = tools.get(i);
            if (tool == null || !TextRules.isText(tool.getToolName(), 100) || !TextRules.isShortText(tool.getModelName(), 100)) {
                errors.put("tools[" + i + "].toolName", "AI 도구·모델을 100자 이내로 입력해 주세요.");
            } else if (!TextRules.isShortText(tool.getUsageMethod(), 100)) {
                errors.put("tools[" + i + "].usageMethod", "AI 사용 방식을 100자 이내로 골라 주세요.");
            } else if (!TextRules.isShortText(tool.getContribution(), 2000)) {
                errors.put("tools[" + i + "].contribution", "AI 기여 내용을 2,000자 이내로 입력해 주세요.");
            }
        }
        return errors;
    }

    /** AI_DISCLOSURE 행 (검사를 통과한 뒤에 부른다) */
    public AiDisclosure getDisclosure(long versionId) {
        boolean none = Boolean.TRUE.equals(noAiUsed);
        return new AiDisclosure(versionId, none ? "" : TextRules.getTrimmed(usageScope), none);
    }

    /** AI_TOOL_USAGE 행들, 순번 1부터. 모델 이름이 비면 도구 이름을 그대로 쓴다(열린 항목 4) */
    public List<AiToolUsage> getToolUsages(long versionId) {
        List<AiToolUsage> rows = new ArrayList<>();
        if (Boolean.TRUE.equals(noAiUsed)) {
            return rows;
        }
        for (int i = 0; i < tools.size(); i++) {
            ToolRequest tool = tools.get(i);
            String toolName = TextRules.getTrimmed(tool.getToolName());
            String modelName = TextRules.getTrimmed(tool.getModelName());
            rows.add(new AiToolUsage(versionId, i + 1, toolName, modelName.isEmpty() ? toolName : modelName,
                    TextRules.getTrimmed(tool.getUsageMethod()), TextRules.getTrimmed(tool.getContribution())));
        }
        return rows;
    }

    /** WORK.ai_disclosure_draft에 둘 JSON (검사를 통과한 뒤에 부른다). 키 순서가 정해진 정규화 JSON이다 */
    public String getJson() {
        List<Object> rows = new ArrayList<>();
        for (AiToolUsage tool : getToolUsages(0)) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("toolName", tool.getToolName());
            row.put("modelName", tool.getModelName());
            row.put("usageMethod", tool.getUsageMethod());
            row.put("contribution", tool.getContribution());
            rows.add(row);
        }
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("noAiUsed", Boolean.TRUE.equals(noAiUsed));
        value.put("usageScope", getDisclosure(0).getUsageScope());
        value.put("tools", rows);
        return CanonicalJson.getCanonical(value);
    }

    /** WORK.ai_disclosure_draft의 JSON을 다시 읽는다. null이면 null */
    public static DisclosureRequest getFromJson(String json) {
        if (json == null) {
            return null;
        }
        try {
            return JSON.readValue(json, DisclosureRequest.class);
        } catch (JacksonException e) {
            throw new IllegalStateException("AI 신고 초안을 읽지 못했습니다", e);
        }
    }

    /** 이미 고정한 사본(직전 버전)에서 만든다. 새 버전에 그대로 복사할 때 쓴다 */
    public static DisclosureRequest getFromCopy(AiDisclosure disclosure, List<AiToolUsage> tools) {
        List<ToolRequest> rows = new ArrayList<>();
        for (AiToolUsage tool : tools) {
            rows.add(new ToolRequest(tool.getToolName(), tool.getModelName(), tool.getUsageMethod(), tool.getContribution()));
        }
        return new DisclosureRequest(disclosure.isNoAiUsed(), disclosure.getUsageScope(), rows);
    }
}
