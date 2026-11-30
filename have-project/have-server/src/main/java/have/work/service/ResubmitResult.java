package have.work.service;

/** 수정본 재제출의 결과 (RevisionService.resubmit). 진입점이 이것으로 응답(ResubmitDetail)을 만든다. UC05, A14. */
public class ResubmitResult {

    private final long versionId;
    private final boolean basisChanged;

    public ResubmitResult(long versionId, boolean basisChanged) {
        this.versionId = versionId;
        this.basisChanged = basisChanged;
    }

    /** 재제출로 생긴 새 버전 */
    public long getVersionId() {
        return versionId;
    }

    /** 근거자료나 AI 사용 신고가 직전 버전과 다른가 */
    public boolean isBasisChanged() {
        return basisChanged;
    }
}
