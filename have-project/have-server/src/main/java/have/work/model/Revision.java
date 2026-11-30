package have.work.model;

import java.time.LocalDate;

import have.common.code.RevisionState;

/**
 * 수정 회차 (REVISION). 검토자의 수정 요청(reviewId) 또는 최종 승인자의 반려(caseId) 중 하나로 만들어진다. 클래스 v3 ⑨.
 * 저장 대응은 have.persistence.work.RevisionMapping이다(가이드라인 5.5).
 */
public class Revision {

    private final Long revisionId;
    private final long versionId;
    private final Long reviewId;
    private final Long caseId;
    private Long submittedVersionId;
    private RevisionState state;
    private final LocalDate dueDate;
    private String changeNote;
    private String response;

    public Revision(Long revisionId, long versionId, Long reviewId, Long caseId, Long submittedVersionId, RevisionState state, LocalDate dueDate, String changeNote, String response) {
        this.revisionId = revisionId;
        this.versionId = versionId;
        this.reviewId = reviewId;
        this.caseId = caseId;
        this.submittedVersionId = submittedVersionId;
        this.state = state;
        this.dueDate = dueDate;
        this.changeNote = changeNote;
        this.response = response;
    }

    /** 자동 번호. 저장 전에는 null */
    public Long getRevisionId() {
        return revisionId;
    }

    /** 수정 요청 · 반려를 받은 버전(WORK_VERSION.version_id). 재제출로 생기는 새 버전은 submittedVersionId다 */
    public long getVersionId() {
        return versionId;
    }

    /** 수정 요청으로 열렸으면 REVIEW.review_id, 아니면 null */
    public Long getReviewId() {
        return reviewId;
    }

    /** 반려로 열렸으면 APPROVAL_CASE.case_id, 아니면 null */
    public Long getCaseId() {
        return caseId;
    }

    /** 재제출로 생긴 버전. 제출 전에는 null */
    public Long getSubmittedVersionId() {
        return submittedVersionId;
    }

    public void setSubmittedVersionId(Long submittedVersionId) {
        this.submittedVersionId = submittedVersionId;
    }

    public RevisionState getState() {
        return state;
    }

    public void setState(RevisionState state) {
        this.state = state;
    }

    /** 보완 기한. 반려는 null */
    public LocalDate getDueDate() {
        return dueDate;
    }

    /** 변경 요약. 처음에는 빈 문자열 */
    public String getChangeNote() {
        return changeNote;
    }

    public void setChangeNote(String changeNote) {
        this.changeNote = changeNote;
    }

    /** 작성자의 답변. 처음에는 빈 문자열 */
    public String getResponse() {
        return response;
    }

    public void setResponse(String response) {
        this.response = response;
    }
}
