package have.review.service;

/** 검토 시작 응답 (docs/api.md 5.9). 담당 B, B7. 파일 해시가 다르면 halted가 true이고 message에 이유가 있다. */
public class StartReviewResult {

    private final boolean halted;
    private final String message;
    private final ReviewRequestInfo request;

    public StartReviewResult(boolean halted, String message, ReviewRequestInfo request) {
        this.halted = halted;
        this.message = message;
        this.request = request;
    }

    public boolean isHalted() {
        return halted;
    }

    public String getMessage() {
        return message;
    }

    public ReviewRequestInfo getRequest() {
        return request;
    }
}
