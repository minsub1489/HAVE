package have.work.service;

/** 기여 기록 추가 요청 본문 (POST /api/versions/{versionId}/contributions, docs/api.md 4.5). 코드 값은 서비스가 검사한다. */
public class ContributionRequest {

    private String stage;
    private String actorType;
    private String note;

    public ContributionRequest() {
    }

    public ContributionRequest(String stage, String actorType, String note) {
        this.stage = stage;
        this.actorType = actorType;
        this.note = note;
    }

    /** IDEA · DRAFT · REVISION · SOURCE_VERIFICATION */
    public String getStage() {
        return stage;
    }

    public void setStage(String stage) {
        this.stage = stage;
    }

    /** AI · HUMAN · MIXED */
    public String getActorType() {
        return actorType;
    }

    public void setActorType(String actorType) {
        this.actorType = actorType;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
