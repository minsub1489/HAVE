package have.work.service;

import java.time.Instant;
import java.util.List;

import have.common.code.WorkStatus;

/** 작업 버전 (docs/api.md 2.2). 파일 저장 키(file_uri)는 싣지 않고 원래 이름(fileName)만 준다. */
public class VersionDetail {

    private final long versionId;
    private final long workId;
    private final int versionNo;
    private final WorkStatus status;
    private final String fileName;
    private final String fileHash;
    private final String changeReason;
    private final Instant createdAt;
    private final int revision;
    private final DisclosureDetail aiDisclosure;
    private final List<ContributionDetail> contributions;
    private final List<EvidenceDetail> evidences;
    private final RevisionRoundDetail revisionRound;

    public VersionDetail(long versionId, long workId, int versionNo, WorkStatus status, String fileName, String fileHash, String changeReason, Instant createdAt, int revision, DisclosureDetail aiDisclosure, List<ContributionDetail> contributions, List<EvidenceDetail> evidences, RevisionRoundDetail revisionRound) {
        this.versionId = versionId;
        this.workId = workId;
        this.versionNo = versionNo;
        this.status = status;
        this.fileName = fileName;
        this.fileHash = fileHash;
        this.changeReason = changeReason;
        this.createdAt = createdAt;
        this.revision = revision;
        this.aiDisclosure = aiDisclosure;
        this.contributions = contributions;
        this.evidences = evidences;
        this.revisionRound = revisionRound;
    }

    public long getVersionId() {
        return versionId;
    }

    public long getWorkId() {
        return workId;
    }

    public int getVersionNo() {
        return versionNo;
    }

    public WorkStatus getStatus() {
        return status;
    }

    public String getFileName() {
        return fileName;
    }

    public String getFileHash() {
        return fileHash;
    }

    public String getChangeReason() {
        return changeReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    /** 낙관적 잠금 번호 */
    public int getRevision() {
        return revision;
    }

    public DisclosureDetail getAiDisclosure() {
        return aiDisclosure;
    }

    public List<ContributionDetail> getContributions() {
        return contributions;
    }

    public List<EvidenceDetail> getEvidences() {
        return evidences;
    }

    /** 이 버전에 걸린 수정 회차. 없으면 null */
    public RevisionRoundDetail getRevisionRound() {
        return revisionRound;
    }
}
