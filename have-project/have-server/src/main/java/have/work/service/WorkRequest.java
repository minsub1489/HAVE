package have.work.service;

/** 작업 생성 요청 본문 (POST /api/works, docs/api.md 4.1). */
public class WorkRequest {

    private String title;
    private DisclosureRequest aiDisclosureDraft;

    public WorkRequest() {
    }

    public WorkRequest(String title, DisclosureRequest aiDisclosureDraft) {
        this.title = title;
        this.aiDisclosureDraft = aiDisclosureDraft;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    /** AI 사용 신고 초안 */
    public DisclosureRequest getAiDisclosureDraft() {
        return aiDisclosureDraft;
    }

    public void setAiDisclosureDraft(DisclosureRequest aiDisclosureDraft) {
        this.aiDisclosureDraft = aiDisclosureDraft;
    }
}
