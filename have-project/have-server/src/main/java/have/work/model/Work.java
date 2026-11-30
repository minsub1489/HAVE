package have.work.model;

/**
 * 작업 (WORK). UC01에서 만들고 버전은 WorkVersion으로 이어진다. 클래스 v3 ②.
 * 저장 대응은 have.persistence.work.WorkMapping이다(가이드라인 5.5).
 */
public class Work {

    private final Long workId;
    private final long ownerId;
    private final String title;
    private final String aiDisclosureDraft;

    public Work(Long workId, long ownerId, String title, String aiDisclosureDraft) {
        this.workId = workId;
        this.ownerId = ownerId;
        this.title = title;
        this.aiDisclosureDraft = aiDisclosureDraft;
    }

    /** 자동 번호. 저장 전에는 null */
    public Long getWorkId() {
        return workId;
    }

    /** 작성자(USER.user_id) */
    public long getOwnerId() {
        return ownerId;
    }

    /** 작업명 1~100자 */
    public String getTitle() {
        return title;
    }

    /** 버전이 생기기 전의 AI 사용 신고 초안(JSON 문자열). 없으면 null */
    public String getAiDisclosureDraft() {
        return aiDisclosureDraft;
    }
}
