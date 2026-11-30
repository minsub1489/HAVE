package have.persistence.auth;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import have.auth.User;
import have.auth.WorkMember;
import have.common.code.MemberRole;
import have.persistence.IPersistence;
import have.persistence.Repository;

import org.springframework.stereotype.Component;

/**
 * 01 Auth의 저장 계약 (브리지 패턴의 RefinedAbstraction, 디자인 패턴 문서 5장). 담당 B, B3.
 * 사용자("user")와 작업 멤버(work_member) 두 테이블을 다룬다. 업무 서비스(AuthorizationPolicy)는 이것만 쓴다.
 * 저장 구현은 순서를 보장하지 않으므로 목록은 여기서 정렬한다.
 */
@Component
public class UserRepository extends Repository<User> {

    public UserRepository(IPersistence impl) {
        super(impl, User.class);
    }

    /** 이메일이 같은 사용자. 없으면 null. 이메일은 UNIQUE다. */
    public User getByEmail(String email) {
        List<User> found = getByCondition(Map.of("email", email));
        return found.isEmpty() ? null : found.get(0);
    }

    /** 모든 사용자(사용자 ID 순). 사용자 찾기(getUsers)가 이름 · 이메일로 거른다. */
    public List<User> getUsers() {
        return getByCondition(Map.of()).stream().sorted(Comparator.comparingLong(User::getUserId)).toList();
    }

    /** 작업 멤버 행을 넣는다. 같은 행이 이미 있으면 그대로다(기본 키가 세 열 전부). */
    public WorkMember saveMember(WorkMember member) {
        return impl.save(member);
    }

    /** 그 작업의 멤버 행. role이 null이면 역할과 상관없이 모두. */
    public List<WorkMember> getMembers(long workId, MemberRole role) {
        Map<String, Object> condition = new HashMap<>();
        condition.put("work_id", workId);
        if (role != null) {
            condition.put("role", role.name());
        }
        return sorted(impl.getByCondition(WorkMember.class, condition));
    }

    /** 그 사용자가 그 작업에서 가진 멤버 행(역할마다 한 행). */
    public List<WorkMember> getMembers(long workId, long userId) {
        return sorted(impl.getByCondition(WorkMember.class, Map.of("work_id", workId, "user_id", userId)));
    }

    /** 그 사용자의 멤버 행. role이 null이면 역할과 상관없이 모두. */
    public List<WorkMember> getMembersByUser(long userId, MemberRole role) {
        Map<String, Object> condition = new HashMap<>();
        condition.put("user_id", userId);
        if (role != null) {
            condition.put("role", role.name());
        }
        return sorted(impl.getByCondition(WorkMember.class, condition));
    }

    /** 그 작업에서 그 역할의 멤버 행을 모두 지우고 지운 수를 돌려준다. 검토자 · 최종 승인자를 바꿀 때(setMember) 쓴다. */
    public int deleteMembers(long workId, MemberRole role) {
        return impl.delete(WorkMember.class, Map.of("work_id", workId, "role", role.name()));
    }

    private static List<WorkMember> sorted(List<WorkMember> members) {
        return members.stream()
                .sorted(Comparator.comparingLong(WorkMember::getWorkId)
                        .thenComparingLong(WorkMember::getUserId)
                        .thenComparing(WorkMember::getRole))
                .toList();
    }
}
