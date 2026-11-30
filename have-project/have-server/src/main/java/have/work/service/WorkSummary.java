package have.work.service;

import java.util.List;

import have.common.code.MemberRole;

/** 작업 목록의 한 줄 (docs/api.md 4.2). */
public class WorkSummary {

    private final long workId;
    private final String title;
    private final UserRef owner;
    private final List<MemberRole> myRoles;
    private final VersionSummary latestVersion;
    private final List<VersionSummary> versions;

    public WorkSummary(long workId, String title, UserRef owner, List<MemberRole> myRoles, VersionSummary latestVersion, List<VersionSummary> versions) {
        this.workId = workId;
        this.title = title;
        this.owner = owner;
        this.myRoles = myRoles;
        this.latestVersion = latestVersion;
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

    /** 버전이 없으면 null */
    public VersionSummary getLatestVersion() {
        return latestVersion;
    }

    /** 모든 버전의 ID · 번호 · 상태. 알림 화면이 versionId로 작업을 찾을 때 쓴다 */
    public List<VersionSummary> getVersions() {
        return versions;
    }
}
