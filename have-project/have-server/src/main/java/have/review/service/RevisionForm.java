package have.review.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** 수정 요청 본문 (docs/api.md 5.12): 검토 본문(5.11)에 보완 항목과 보완 기한을 더한다. UC04, B13. */
public class RevisionForm extends ReviewForm {

    private List<FeedbackInput> feedbackItems = new ArrayList<>();
    private LocalDate dueDate;

    public RevisionForm() {
    }

    public RevisionForm(List<EvaluationInput> evaluations, List<CheckInput> checks, String memo, List<FeedbackInput> feedbackItems,
            LocalDate dueDate) {
        super(evaluations, checks, memo);
        this.feedbackItems = feedbackItems;
        this.dueDate = dueDate;
    }

    public List<FeedbackInput> getFeedbackItems() {
        return feedbackItems;
    }

    public void setFeedbackItems(List<FeedbackInput> feedbackItems) {
        this.feedbackItems = feedbackItems;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDate dueDate) {
        this.dueDate = dueDate;
    }

    /** 보완 요청 항목 하나 */
    public static class FeedbackInput {

        private String targetSection;
        private String content;

        public FeedbackInput() {
        }

        public FeedbackInput(String targetSection, String content) {
            this.targetSection = targetSection;
            this.content = content;
        }

        public String getTargetSection() {
            return targetSection;
        }

        public void setTargetSection(String targetSection) {
            this.targetSection = targetSection;
        }

        public String getContent() {
            return content;
        }

        public void setContent(String content) {
            this.content = content;
        }
    }
}
