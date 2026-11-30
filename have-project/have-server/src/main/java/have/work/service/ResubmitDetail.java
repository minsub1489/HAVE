package have.work.service;

/** 수정본 재제출 응답 (docs/api.md 4.7). UC05, A14. */
public class ResubmitDetail {

    private final boolean basisChanged;
    private final VersionDetail version;

    public ResubmitDetail(boolean basisChanged, VersionDetail version) {
        this.basisChanged = basisChanged;
        this.version = version;
    }

    public boolean isBasisChanged() {
        return basisChanged;
    }

    public VersionDetail getVersion() {
        return version;
    }
}
