package have.work.model;

/**
 * 버전과 근거자료의 연결 (VERSION_EVIDENCE).
 * 저장 대응은 have.persistence.work.VersionEvidenceMapping이다(가이드라인 5.5).
 */
public class VersionEvidence {

    private final long versionId;
    private final long evidenceId;

    public VersionEvidence(long versionId, long evidenceId) {
        this.versionId = versionId;
        this.evidenceId = evidenceId;
    }

    public long getVersionId() {
        return versionId;
    }

    public long getEvidenceId() {
        return evidenceId;
    }
}
