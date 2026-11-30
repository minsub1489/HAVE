package have.work.service;

import java.util.List;

import have.common.code.MemberRole;

/** 작업 상세 (docs/api.md 4.3, 4.1의 응답). 02의 데이터만 담는다. */
public class WorkDetail {

    private final long workId;
    private final String title;
    private final UserRef owner;
    private final List<MemberRole> myRoles;
    private final UserRef reviewer;
    private final UserRef approver;
    private final DisclosureDetail aiDisclosureDraft;
    private final List<VersionDetail> versions;

    public WorkDetail(long workId, String title, UserRef owner, List<MemberRole> myRoles, UserRef reviewer, UserRef approver, DisclosureDetail aiDisclosureDraft, List<VersionDetail> versions) {
        this.workId = workId;
        this.title = title;
        this.owner = owner;
        this.myRoles = myRoles;
        this.reviewer = reviewer;
        this.approver = approver;
        this.aiDisclosureDraft = aiDisclosureDraft;
        this.versions = versions;
    }

    public long getWorkId() {
        return workId;
    }

    public String getTitle() {
        return title;
    }

    public UserRef getOwner() {
        return owner;
    }

    public List<MemberRole> getMyRoles() {
        return myRoles;
    }

    /** 지정 검토자. 첫 검토 요청 전이면 null */
    public UserRef getReviewer() {
        return reviewer;
    }

    /** 지정 최종 승인자. 첫 검토 요청 전이면 null */
    public UserRef getApprover() {
        return approver;
    }

    /** 버전이 생기기 전의 신고 초안. 없으면 null */
    public DisclosureDetail getAiDisclosureDraft() {
        return aiDisclosureDraft;
    }

    /** 버전 번호 순 */
    public List<VersionDetail> getVersions() {
        return versions;
    }
}
