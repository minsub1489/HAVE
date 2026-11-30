package have.work.model;

/**
 * 버전에 고정한 AI 사용 신고 사본 (AI_DISCLOSURE). 클래스 v3 ⑲.
 * 저장 대응은 have.persistence.work.AiDisclosureMapping이다(가이드라인 5.5).
 */
public class AiDisclosure {

    private final long versionId;
    private final String usageScope;
    private final boolean noAiUsed;

    public AiDisclosure(long versionId, String usageScope, boolean noAiUsed) {
        this.versionId = versionId;
        this.usageScope = usageScope;
        this.noAiUsed = noAiUsed;
    }

    public long getVersionId() {
        return versionId;
    }

    /** AI 사용 범위. AI 미사용이면 빈 문자열 */
    public String getUsageScope() {
        return usageScope;
    }

    /** AI를 사용하지 않았다고 신고했는가 */
    public boolean isNoAiUsed() {
        return noAiUsed;
    }
}
