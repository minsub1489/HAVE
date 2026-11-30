package have.review.service;

import java.time.LocalDate;

/** 검토 요청 본문 (docs/api.md 5.2). 담당 B, B5. */
public class ReviewRequestForm {

    private Long reviewerId;
    private Long approverId;
    private String message;
    private LocalDate dueDate;

    public ReviewRequestForm() {
    }

    public ReviewRequestForm(Long reviewerId, Long approverId, String message, LocalDate dueDate) {
        this.reviewerId = reviewerId;
        this.approverId = approverId;
        this.message = message;
        this.dueDate = dueDate;
    }

    public Long getReviewerId() {
        return reviewerId;
    }

    public void setReviewerId(Long reviewerId) {
        this.reviewerId = reviewerId;
    }

    public Long getApproverId() {
        return approverId;
    }

    public void setApproverId(Long approverId) {
        this.approverId = approverId;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDate dueDate) {
        this.dueDate = dueDate;
    }
}
