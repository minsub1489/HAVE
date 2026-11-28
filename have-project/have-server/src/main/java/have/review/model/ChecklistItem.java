package have.review.model;

/** 검토 체크리스트 항목 (클래스 다이어그램 v3의 ChecklistItem, 테이블 checklist_item). 담당 B. 시드 4항목. */
public class ChecklistItem {

    private Long itemId;
    private final String criterion;
    private final boolean required;

    public ChecklistItem(Long itemId, String criterion, boolean required) {
        this.itemId = itemId;
        this.criterion = criterion;
        this.required = required;
    }

    public Long getItemId() {
        return itemId;
    }

    public void setItemId(long itemId) {
        this.itemId = itemId;
    }

    public String getCriterion() {
        return criterion;
    }

    public boolean isRequired() {
        return required;
    }
}
