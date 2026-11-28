package have.review.service;

import java.time.Instant;
import java.time.LocalDate;

import have.common.code.RequestState;
import have.common.code.RiskLevel;
import have.common.code.WorkStatus;

/** 내게 온 검토 요청의 한 줄 (docs/api.md 5.8). 담당 B, B7. */
public class AssignedRequest {

    private final long requestId;
    private final long workId;
    private final String title;
    private final long versionId;
    private final int versionNo;
    private final WorkStatus status;
    private final RequestState state;
    private final UserRef author;
    private final RiskLevel level;
    private final LocalDate dueDate;
    private final Instant requestedAt;

    public AssignedRequest(long requestId, long workId, String title, long versionId, int versionNo, WorkStatus status, RequestState state,
            UserRef author, RiskLevel level, LocalDate dueDate, Instant requestedAt) {
        this.requestId = requestId;
        this.workId = workId;
        this.title = title;
        this.versionId = versionId;
        this.versionNo = versionNo;
        this.status = status;
        this.state = state;
        this.author = author;
        this.level = level;
        this.dueDate = dueDate;
        this.requestedAt = requestedAt;
    }

    public long getRequestId() {
        return requestId;
    }

    public long getWorkId() {
        return workId;
    }

    public String getTitle() {
        return title;
    }

    public long getVersionId() {
        return versionId;
    }

    public int getVersionNo() {
        return versionNo;
    }

    public WorkStatus getStatus() {
        return status;
    }

    public RequestState getState() {
        return state;
    }

    public UserRef getAuthor() {
        return author;
    }

    public RiskLevel getLevel() {
        return level;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }
}
