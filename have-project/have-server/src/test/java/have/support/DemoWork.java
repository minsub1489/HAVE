package have.support;

/** DemoFlow가 만든 작업의 ID 묶음. 아직 그 단계에 이르지 않은 ID는 null이다. */
public class DemoWork {

    private final byte[] file;
    private Long workId;
    private Long versionId;
    private Long requestId;
    private Long caseId;
    private Long approvalId;
    private Long certificateId;

    DemoWork(byte[] file) {
        this.file = file;
    }

    /** v1으로 올린 PDF 바이트 */
    public byte[] getFile() {
        return file;
    }

    public Long getWorkId() {
        return workId;
    }

    void setWorkId(Long workId) {
        this.workId = workId;
    }

    public Long getVersionId() {
        return versionId;
    }

    void setVersionId(Long versionId) {
        this.versionId = versionId;
    }

    /** 검토 요청 ID. CHALLENGE_PENDING부터 있다 */
    public Long getRequestId() {
        return requestId;
    }

    void setRequestId(Long requestId) {
        this.requestId = requestId;
    }

    /** 승인 건 ID. APPROVED에서만 있다(승인 건은 처음 조회할 때 만들어진다) */
    public Long getCaseId() {
        return caseId;
    }

    void setCaseId(Long caseId) {
        this.caseId = caseId;
    }

    public Long getApprovalId() {
        return approvalId;
    }

    void setApprovalId(Long approvalId) {
        this.approvalId = approvalId;
    }

    public Long getCertificateId() {
        return certificateId;
    }

    void setCertificateId(Long certificateId) {
        this.certificateId = certificateId;
    }
}
