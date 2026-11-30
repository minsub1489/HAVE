package have.work.service;

/** 버전 등록 요청의 data 파트 (POST /api/works/{workId}/versions, docs/api.md 4.4). */
public class VersionRequest {

    private String fileHash;
    private String changeReason;
    private DisclosureRequest aiDisclosure;

    public VersionRequest() {
    }

    public VersionRequest(String fileHash, String changeReason, DisclosureRequest aiDisclosure) {
        this.fileHash = fileHash;
        this.changeReason = changeReason;
        this.aiDisclosure = aiDisclosure;
    }

    /** 화면이 계산한 SHA-256. 서버가 다시 계산해 비교한다 */
    public String getFileHash() {
        return fileHash;
    }

    public void setFileHash(String fileHash) {
        this.fileHash = fileHash;
    }

    /** v2부터 필수 */
    public String getChangeReason() {
        return changeReason;
    }

    public void setChangeReason(String changeReason) {
        this.changeReason = changeReason;
    }

    /** 새 버전에서 AI 신고를 바꿀 때만. 없으면 초안 또는 직전 버전의 신고를 복사한다 */
    public DisclosureRequest getAiDisclosure() {
        return aiDisclosure;
    }

    public void setAiDisclosure(DisclosureRequest aiDisclosure) {
        this.aiDisclosure = aiDisclosure;
    }
}
