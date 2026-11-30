package have.work.service;

/** 근거자료 추가 요청의 data 파트 (POST /api/versions/{versionId}/evidences, docs/api.md 4.6). 코드 값은 서비스가 검사한다. */
public class EvidenceRequest {

    private String type;
    private String title;
    private String uri;

    public EvidenceRequest() {
    }

    public EvidenceRequest(String type, String title, String uri) {
        this.type = type;
        this.title = title;
        this.uri = uri;
    }

    /** WEB_SOURCE · REFERENCE · PROMPT_LOG · SUPPORT_FILE */
    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    /** SUPPORT_FILE은 쓰지 않는다 */
    public String getUri() {
        return uri;
    }

    public void setUri(String uri) {
        this.uri = uri;
    }
}
