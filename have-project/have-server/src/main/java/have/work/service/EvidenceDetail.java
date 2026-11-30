package have.work.service;

import have.common.code.EvidenceType;

/** 근거자료 (docs/api.md 2.2의 evidences, 4.6의 응답). SUPPORT_FILE의 uri는 내부 저장 키라 null로 준다. */
public class EvidenceDetail {

    private final long evidenceId;
    private final EvidenceType type;
    private final String title;
    private final String uri;
    private final String fileHash;

    public EvidenceDetail(long evidenceId, EvidenceType type, String title, String uri, String fileHash) {
        this.evidenceId = evidenceId;
        this.type = type;
        this.title = title;
        this.uri = uri;
        this.fileHash = fileHash;
    }

    public long getEvidenceId() {
        return evidenceId;
    }

    public EvidenceType getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public String getUri() {
        return uri;
    }

    public String getFileHash() {
        return fileHash;
    }
}
