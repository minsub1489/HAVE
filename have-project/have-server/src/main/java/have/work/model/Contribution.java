package have.work.model;

import java.time.Instant;

import have.common.code.ActorType;
import have.common.code.ContributionStage;

/**
 * 기여 기록 한 건 (CONTRIBUTION). UC01.
 * 저장 대응은 have.persistence.work.ContributionMapping이다(가이드라인 5.5).
 */
public class Contribution {

    private final long versionId;
    private final int recordId;
    private final ContributionStage stage;
    private final ActorType actorType;
    private final String note;
    private final Instant createdAt;

    public Contribution(long versionId, int recordId, ContributionStage stage, ActorType actorType, String note, Instant createdAt) {
        this.versionId = versionId;
        this.recordId = recordId;
        this.stage = stage;
        this.actorType = actorType;
        this.note = note;
        this.createdAt = createdAt;
    }

    public long getVersionId() {
        return versionId;
    }

    /** 버전 안에서 1부터 */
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
