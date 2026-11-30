package have.review.service;

/** 검토 요청 취소 본문 (docs/api.md 5.4). UC03, B15. */
public class CancelForm {

    private String reason;

    public CancelForm() {
    }

    public CancelForm(String reason) {
        this.reason = reason;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
