package have.work.model;

import have.common.code.EvidenceType;

/**
 * 근거자료 (EVIDENCE_ITEM). 버전과는 VersionEvidence로 이어진다. UC02.
 * 저장 대응은 have.persistence.work.EvidenceItemMapping이다(가이드라인 5.5).
 */
public class EvidenceItem {

    private final Long evidenceId;
    private final EvidenceType type;
    private final String title;
    private final String uri;
    private final String fileHash;

    public EvidenceItem(Long evidenceId, EvidenceType type, String title, String uri, String fileHash) {
        this.evidenceId = evidenceId;
        this.type = type;
        this.title = title;
        this.uri = uri;
        this.fileHash = fileHash;
    }

    /** 자동 번호. 저장 전에는 null */
    public Long getEvidenceId() {
        return evidenceId;
    }

    public EvidenceType getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    /** 주소. SUPPORT_FILE은 내부 저장 키라 응답에 싣지 않는다 */
    public String getUri() {
        return uri;
    }

    /** SUPPORT_FILE의 SHA-256. 그 밖에는 null */
    public String getFileHash() {
        return fileHash;
    }
}
