package have.work.model;

/**
 * 수정 회차의 초안 파일 (REVISION_DRAFT_FILE).
 * 저장 대응은 have.persistence.work.RevisionDraftFileMapping이다(가이드라인 5.5).
 */
public class RevisionDraftFile {

    private final long revisionId;
    private final int fileSeq;
    private final String fileUri;

    public RevisionDraftFile(long revisionId, int fileSeq, String fileUri) {
        this.revisionId = revisionId;
        this.fileSeq = fileSeq;
        this.fileUri = fileUri;
    }

    public long getRevisionId() {
        return revisionId;
    }

    /** 1부터 */
    public int getFileSeq() {
        return fileSeq;
    }

    /** 파일 저장 키 */
    public String getFileUri() {
        return fileUri;
    }
}
