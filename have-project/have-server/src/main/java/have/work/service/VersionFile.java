package have.work.service;

/** 내려받을 결과물 파일 (IWorkAPI.getVersionFile의 결과). 원래 이름과 바이트만 담고 저장 위치는 담지 않는다. */
public class VersionFile {

    private final String fileName;
    private final byte[] content;

    public VersionFile(String fileName, byte[] content) {
        this.fileName = fileName;
        this.content = content;
    }

    public String getFileName() {
        return fileName;
    }

    public byte[] getContent() {
        return content;
    }
}
