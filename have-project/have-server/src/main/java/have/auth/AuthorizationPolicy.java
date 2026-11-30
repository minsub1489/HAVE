package have.auth;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import have.common.ApiException;
import have.common.code.MemberRole;
import have.persistence.auth.UserRepository;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 01 Auth의 사용자 · 권한 정책 (클래스 다이어그램 v3의 AuthorizationPolicy, IAuthorization 구현). 담당 B, B1 · B2.
 * 역할은 계정이 아니라 작업마다 정해진다(WORK_MEMBER). 사용자 ID는 토큰(TokenService)에서만 얻는다.
 * 검토자(REVIEWER)와 최종 승인자(APPROVER)는 작업마다 한 명이다(가이드라인 5.4, docs/design-changes.md 1.1의 13 · 14번).
 * 토큰 형식 · 확인과 진입점(AuthController)은 D(D19)가 만든다.
 */
@Service
public class AuthorizationPolicy implements IAuthorization {

    static final String LOGIN_FAILED = "이메일 또는 비밀번호가 맞지 않아요.";
    static final String LOGIN_REQUIRED = "로그인이 필요해요.";
    static final String DESIGNATED_FIXED = "이 작업의 검토자와 최종 승인자는 바꿀 수 없어요. 처음 지정한 사람에게 요청해 주세요.";
    static final String USER_NOT_FOUND = "사용자를 찾을 수 없어요. 목록에서 다시 골라 주세요.";

    /** 사용자 찾기(getUsers)가 돌려주는 최대 인원(docs/api.md 3.4) */
    static final int USER_LIMIT = 20;

    /** 작업마다 한 명만 둘 수 있는 역할 */
    private static final Set<MemberRole> DESIGNATED = EnumSet.of(MemberRole.REVIEWER, MemberRole.APPROVER);

    private final UserRepository users;
    private final TokenService tokens;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public AuthorizationPolicy(UserRepository users, TokenService tokens) {
        this.users = users;
        this.tokens = tokens;
    }

    /**
     * 이메일과 비밀번호를 BCrypt로 대조하고 토큰을 돌려준다(docs/api.md 3.1).
     * 어느 쪽이 틀렸는지 구분하지 않고 401 하나로 알린다.
     */
    @Override
    public String login(Credential credential) {
        if (credential == null || isBlank(credential.getEmail()) || credential.getPassword() == null) {
            throw ApiException.unauthorized(LOGIN_FAILED);
        }
        User user = users.getByEmail(credential.getEmail().trim().toLowerCase(Locale.ROOT));
        if (user == null || !passwordEncoder.matches(credential.getPassword(), user.getPasswordHash())) {
            throw ApiException.unauthorized(LOGIN_FAILED);
        }
        return tokens.createToken(user.getUserId());
    }

    /** 세션 테이블이 없어 서버는 기록하지 않는다. 클라이언트가 토큰을 지운다(docs/api.md 3.2). */
    @Override
    public void logout() {
        // 서버에 남길 것이 없다.
    }

    /** 지금 요청의 로그인 사용자. 토큰이 없거나 틀렸거나, 그 사용자가 없으면 401(docs/api.md 3.3). */
    @Override
    public User getCurrentUser() {
        Long userId = tokens.getCurrentUserId();
        User user = userId == null ? null : users.getById(userId);
        if (user == null) {
            throw ApiException.unauthorized(LOGIN_REQUIRED);
        }
        return user;
    }

    /**
     * 구성원이고 그 행동에 필요한 역할을 가졌는가. 필요한 역할이 없는 행동(VIEW)은 구성원이기만 하면 된다.
     * 자기 검토 · 자기 승인 금지처럼 버전의 내용을 봐야 하는 규칙은 각 서비스가 따로 확인한다.
     */
    @Override
    public User getUser(long userId) {
        return users.getById(userId);
    }

    @Override
    public boolean isAuthorized(long userId, long target, AuthAction action) {
        Set<MemberRole> roles = getMemberRole(target, userId);
        if (roles.isEmpty()) {
            return false;
        }
        MemberRole required = action.getRequiredRole();
        return required == null || roles.contains(required);
    }

    @Override
    public Set<MemberRole> getMemberRole(long workId, long userId) {
        Set<MemberRole> roles = EnumSet.noneOf(MemberRole.class);
        for (WorkMember member : users.getMembers(workId, userId)) {
            roles.add(member.getRole());
        }
        return roles;
    }

    /**
     * 작업에 역할을 준다. 같은 사람이 이미 그 역할이면 그대로 둔다.
     * REVIEWER · APPROVER에 다른 사람이 이미 있으면 409(바꾸려면 setMember).
     */
    @Override
    @Transactional
    public void addMember(long workId, long userId, MemberRole role) {
        if (role == null) {
            throw ApiException.badRequest("역할을 선택해 주세요.");
        }
        requireUser(userId);
        if (DESIGNATED.contains(role)) {
            for (WorkMember member : users.getMembers(workId, role)) {
                if (member.getUserId() == userId) {
                    return;
                }
                throw ApiException.conflict(DESIGNATED_FIXED);
            }
        }
        users.saveMember(new WorkMember(workId, userId, role));
    }

    @Override
    public List<User> getMembers(long workId, MemberRole role) {
        return users.getMembers(workId, role).stream()
                .map(member -> users.getById(member.getUserId()))
                .filter(user -> user != null)
                .toList();
    }

    /**
     * 검토자 · 최종 승인자를 이 사람으로 바꾼다. 이전 사람의 그 역할 행은 지운다.
     * 바꿔도 되는지(v1 취소 뒤 다시 요청)는 부르는 쪽(ReviewRequestService)이 먼저 확인한다. AUTHOR는 400.
     */
    @Override
    @Transactional
    public void setMember(long workId, MemberRole role, long userId) {
        if (role == null || !DESIGNATED.contains(role)) {
            throw ApiException.badRequest("검토자나 최종 승인자만 바꿀 수 있어요.");
        }
        requireUser(userId);
        users.deleteMembers(workId, role);
        users.saveMember(new WorkMember(workId, userId, role));
    }

    /** 없는 사용자를 구성원으로 둘 수 없다(묶음 9) */
    private void requireUser(long userId) {
        if (users.getById(userId) == null) {
            throw ApiException.badRequest(USER_NOT_FOUND);
        }
    }

    /** 사용자가 구성원인 작업의 ID(작은 번호부터, 중복 없음). role이 null이면 역할과 상관없이 모두. */
    @Override
    public List<Long> getWorkIds(long userId, MemberRole role) {
        return users.getMembersByUser(userId, role).stream()
                .map(WorkMember::getWorkId)
                .distinct()
                .sorted()
                .toList();
    }

    /**
     * 이름이나 이메일에 keyword가 든 사용자(대소문자 무시). 비우면 전체.
     * 로그인한 본인은 빼고 사용자 ID 순으로 최대 20명(docs/api.md 3.4).
     */
    @Override
    public List<User> getUsers(String keyword) {
        Long me = tokens.getCurrentUserId();
        String word = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        return users.getUsers().stream()
                .filter(user -> me == null || user.getUserId() != me)
                .filter(user -> word.isEmpty()
                        || user.getName().toLowerCase(Locale.ROOT).contains(word)
                        || user.getEmail().toLowerCase(Locale.ROOT).contains(word))
                .limit(USER_LIMIT)
                .toList();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
