package have.auth;

import java.util.Objects;

import have.common.code.MemberRole;

/**
 * 작업 멤버 (클래스 다이어그램 v3의 WorkMember, 테이블 work_member). 담당 B.
 * 역할은 계정이 아니라 작업마다 정해진다. 기본 키는 (work_id, user_id, role)이라 한 사람이 한 작업에서 역할을 여럿 가질 수 있다.
 * 검토자(REVIEWER)와 최종 승인자(APPROVER)는 작업마다 한 명이다(가이드라인 5.4, DB의 uq_work_member_designated).
 */
public class WorkMember {

    private final long workId;
    private final long userId;
    private final MemberRole role;

    public WorkMember(long workId, long userId, MemberRole role) {
        this.workId = workId;
        this.userId = userId;
        this.role = Objects.requireNonNull(role, "role");
    }

    public long getWorkId() {
        return workId;
    }

    public long getUserId() {
        return userId;
    }

    public MemberRole getRole() {
        return role;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof WorkMember m && m.workId == workId && m.userId == userId && m.role == role;
    }

    @Override
    public int hashCode() {
        return Objects.hash(workId, userId, role);
    }
}
