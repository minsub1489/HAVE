package have.work.service;

import java.time.Instant;

import have.common.code.ActorType;
import have.common.code.ContributionStage;

/** 기여 기록 (docs/api.md 2.2의 contributions, 4.5의 응답). */
public class ContributionDetail {

    private final int recordId;
    private final ContributionStage stage;
    private final ActorType actorType;
    private final String note;
    private final Instant createdAt;

    public ContributionDetail(int recordId, ContributionStage stage, ActorType actorType, String note, Instant createdAt) {
        this.recordId = recordId;
        this.stage = stage;
        this.actorType = actorType;
        this.note = note;
        this.createdAt = createdAt;
    }

    public int getRecordId() {
        return recordId;
    }

    public ContributionStage getStage() {
        return stage;
    }

    public ActorType getActorType() {
        return actorType;
    }

    public String getNote() {
        return note;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
