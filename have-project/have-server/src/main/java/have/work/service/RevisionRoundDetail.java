package have.work.service;

import java.time.LocalDate;

import have.common.code.RevisionState;

/** 버전에 걸린 수정 회차 (docs/api.md 2.2의 revisionRound). source는 저장하지 않고 계산한다(REVIEW · REJECTION). */
public class RevisionRoundDetail {

    private final long revisionId;
    private final String source;
    private final RevisionState state;
    private final LocalDate dueDate;
    private final String changeNote;
    private final String response;
    private final Long submittedVersionId;

    public RevisionRoundDetail(long revisionId, String source, RevisionState state, LocalDate dueDate, String changeNote, String response, Long submittedVersionId) {
        this.revisionId = revisionId;
        this.source = source;
        this.state = state;
        this.dueDate = dueDate;
        this.changeNote = changeNote;
        this.response = response;
        this.submittedVersionId = submittedVersionId;
    }

    public long getRevisionId() {
        return revisionId;
    }

    public String getSource() {
        return source;
    }

    public RevisionState getState() {
        return state;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public String getChangeNote() {
        return changeNote;
    }

    public String getResponse() {
        return response;
    }

    public Long getSubmittedVersionId() {
        return submittedVersionId;
    }
}
