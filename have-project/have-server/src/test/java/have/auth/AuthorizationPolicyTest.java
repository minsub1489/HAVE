package have.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;

import have.common.ApiException;
import have.common.code.MemberRole;
import have.persistence.StubPersistence;
import have.persistence.auth.UserMapping;
import have.persistence.auth.UserRepository;
import have.persistence.auth.WorkMemberMapping;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/**
 * AuthorizationPolicy(B1 · B2)의 확인. 저장은 StubPersistence(메모리)에 B의 대응을 넣어 쓰고,
 * D의 TokenService는 Mockito로 대신한다(가이드라인 5.3).
 */
class AuthorizationPolicyTest {

    private static final long WORK = 12L;

    private UserRepository users;
    private TokenService tokens;
    private AuthorizationPolicy policy;

    @BeforeEach
    void setUp() {
        users = new UserRepository(new StubPersistence(List.of(new UserMapping(), new WorkMemberMapping())));
        UserSeed.USERS.forEach(users::save);
        tokens = mock(TokenService.class);
        policy = new AuthorizationPolicy(users, tokens);
    }

    // ── B3 저장 대응 ──

    @Test
    void 새_사용자는_자동_번호가_시드_다음부터_붙는다() {
        User saved = users.save(new User(0, "새 사람", "new@have.test", "hash"));
        assertEquals(6L, saved.getUserId());
        assertEquals("새 사람", users.getById(6L).getName());
    }

    @Test
    void 이메일로_찾고_없으면_null이다() {
        assertEquals(3L, users.getByEmail("dohyun@have.test").getUserId());
        assertEquals(null, users.getByEmail("nobody@have.test"));
    }

    // ── B1 로그인 ──

    @Test
    void 맞는_비밀번호면_토큰을_돌려준다() {
        when(tokens.createToken(1L)).thenReturn("token-1");
        assertEquals("token-1", policy.login(new Credential("haneul@have.test", "have-demo-1128")));
    }

    @Test
    void 이메일의_대소문자와_앞뒤_공백은_무시한다() {
        when(tokens.createToken(4L)).thenReturn("token-4");
        assertEquals("token-4", policy.login(new Credential("  SeoYeon@have.test ", "have-demo-1128")));
    }

    @Test
    void 비밀번호가_틀리면_401이고_토큰을_만들지_않는다() {
        ApiException e = assertThrows(ApiException.class,
                () -> policy.login(new Credential("haneul@have.test", "wrong-password")));
        assertEquals(HttpStatus.UNAUTHORIZED, e.getStatus());
        assertEquals("이메일 또는 비밀번호가 맞지 않아요.", e.getMessage());
        verify(tokens, never()).createToken(1L);
    }

    @Test
    void 없는_이메일도_같은_401_문장이다() {
        ApiException e = assertThrows(ApiException.class, () -> policy.login(new Credential("nobody@have.test", "have-demo-1128")));
        assertEquals(HttpStatus.UNAUTHORIZED, e.getStatus());
        assertEquals("이메일 또는 비밀번호가 맞지 않아요.", e.getMessage());
    }

    @Test
    void 빈_입력도_401이다() {
        assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(ApiException.class, () -> policy.login(new Credential(" ", "x"))).getStatus());
        assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(ApiException.class, () -> policy.login(null)).getStatus());
    }

    @Test
    void 내_정보는_토큰의_사용자다() {
        when(tokens.getCurrentUserId()).thenReturn(2L);
        User me = policy.getCurrentUser();
        assertEquals(2L, me.getUserId());
        assertEquals("jieun@have.test", me.getEmail());
    }

    @Test
    void 토큰이_없거나_사용자가_없으면_내_정보는_401이다() {
        when(tokens.getCurrentUserId()).thenReturn(null);
        assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(ApiException.class, policy::getCurrentUser).getStatus());
        when(tokens.getCurrentUserId()).thenReturn(99L);
        assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(ApiException.class, policy::getCurrentUser).getStatus());
    }

    // ── B2 권한 정책 ──

    @Test
    void 역할은_작업마다_따로이고_한_사람이_여러_역할을_가질_수_있다() {
        policy.addMember(WORK, 1L, MemberRole.AUTHOR);
        policy.addMember(WORK, 2L, MemberRole.REVIEWER);
        policy.addMember(13L, 2L, MemberRole.AUTHOR);
        policy.addMember(13L, 2L, MemberRole.REVIEWER);

        assertEquals(Set.of(MemberRole.AUTHOR), policy.getMemberRole(WORK, 1L));
        assertEquals(Set.of(MemberRole.REVIEWER), policy.getMemberRole(WORK, 2L));
        assertEquals(Set.of(MemberRole.AUTHOR, MemberRole.REVIEWER), policy.getMemberRole(13L, 2L));
        assertEquals(Set.of(), policy.getMemberRole(WORK, 5L));
    }

    @Test
    void 구성원이면_조회할_수_있고_행동에는_맞는_역할이_필요하다() {
        policy.addMember(WORK, 1L, MemberRole.AUTHOR);
        policy.addMember(WORK, 2L, MemberRole.REVIEWER);
        policy.addMember(WORK, 4L, MemberRole.APPROVER);

        assertTrue(policy.isAuthorized(1L, WORK, AuthAction.VIEW));
        assertTrue(policy.isAuthorized(1L, WORK, AuthAction.EDIT_WORK));
        assertTrue(policy.isAuthorized(1L, WORK, AuthAction.REQUEST_REVIEW));
        assertFalse(policy.isAuthorized(1L, WORK, AuthAction.REVIEW));
        assertFalse(policy.isAuthorized(1L, WORK, AuthAction.APPROVE));

        assertTrue(policy.isAuthorized(2L, WORK, AuthAction.REVIEW));
        assertFalse(policy.isAuthorized(2L, WORK, AuthAction.EDIT_WORK));

        assertTrue(policy.isAuthorized(4L, WORK, AuthAction.APPROVE));
        assertTrue(policy.isAuthorized(4L, WORK, AuthAction.REJECT));
        assertTrue(policy.isAuthorized(4L, WORK, AuthAction.REVOKE));
        assertFalse(policy.isAuthorized(4L, WORK, AuthAction.REVIEW));
    }

    @Test
    void 구성원이_아니면_조회도_할_수_없다() {
        policy.addMember(WORK, 1L, MemberRole.AUTHOR);
        assertFalse(policy.isAuthorized(5L, WORK, AuthAction.VIEW));
        assertFalse(policy.isAuthorized(1L, 99L, AuthAction.VIEW));
    }

    @Test
    void 같은_사람을_같은_역할로_다시_등록하면_그대로다() {
        policy.addMember(WORK, 2L, MemberRole.REVIEWER);
        policy.addMember(WORK, 2L, MemberRole.REVIEWER);
        policy.addMember(WORK, 1L, MemberRole.AUTHOR);
        policy.addMember(WORK, 1L, MemberRole.AUTHOR);
        assertEquals(1, policy.getMembers(WORK, MemberRole.REVIEWER).size());
        assertEquals(1, policy.getMembers(WORK, MemberRole.AUTHOR).size());
    }

    @Test
    void 검토자나_최종_승인자가_이미_있는_작업에_다른_사람을_등록하면_409다() {
        policy.addMember(WORK, 2L, MemberRole.REVIEWER);
        policy.addMember(WORK, 4L, MemberRole.APPROVER);

        for (org.junit.jupiter.api.function.Executable unknown : new org.junit.jupiter.api.function.Executable[] {
                () -> policy.addMember(WORK, 99L, MemberRole.AUTHOR), () -> policy.setMember(WORK, MemberRole.REVIEWER, 99L)}) {
            ApiException e = assertThrows(ApiException.class, unknown);
            assertEquals(HttpStatus.BAD_REQUEST, e.getStatus(), "없는 사용자");
            assertEquals("사용자를 찾을 수 없어요. 목록에서 다시 골라 주세요.", e.getMessage());
        }
        assertEquals(2L, policy.getMembers(WORK, MemberRole.REVIEWER).get(0).getUserId(), "거절되면 그대로다");

        ApiException reviewer = assertThrows(ApiException.class, () -> policy.addMember(WORK, 3L, MemberRole.REVIEWER));
        assertEquals(HttpStatus.CONFLICT, reviewer.getStatus());
        assertEquals("이 작업의 검토자와 최종 승인자는 바꿀 수 없어요. 처음 지정한 사람에게 요청해 주세요.", reviewer.getMessage());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> policy.addMember(WORK, 5L, MemberRole.APPROVER)).getStatus());

        assertEquals(List.of(2L), policy.getMembers(WORK, MemberRole.REVIEWER).stream().map(User::getUserId).toList());
        assertEquals(List.of(4L), policy.getMembers(WORK, MemberRole.APPROVER).stream().map(User::getUserId).toList());
    }

    @Test
    void 작성자는_여러_명이어도_된다() {
        policy.addMember(WORK, 1L, MemberRole.AUTHOR);
        policy.addMember(WORK, 3L, MemberRole.AUTHOR);
        assertEquals(List.of(1L, 3L), policy.getMembers(WORK, MemberRole.AUTHOR).stream().map(User::getUserId).toList());
    }

    @Test
    void 역할이_없으면_멤버_목록은_비어_있다() {
        assertEquals(List.of(), policy.getMembers(WORK, MemberRole.APPROVER));
    }

    @Test
    void setMember는_이전_사람을_빼고_새_사람으로_바꾼다() {
        policy.addMember(WORK, 1L, MemberRole.AUTHOR);
        policy.addMember(WORK, 2L, MemberRole.REVIEWER);
        policy.addMember(WORK, 4L, MemberRole.APPROVER);

        policy.setMember(WORK, MemberRole.REVIEWER, 3L);

        assertEquals(List.of(3L), policy.getMembers(WORK, MemberRole.REVIEWER).stream().map(User::getUserId).toList());
        assertEquals(Set.of(), policy.getMemberRole(WORK, 2L), "이전 검토자는 구성원에서 빠진다");
        assertFalse(policy.isAuthorized(2L, WORK, AuthAction.VIEW));
        assertEquals(List.of(4L), policy.getMembers(WORK, MemberRole.APPROVER).stream().map(User::getUserId).toList(), "다른 역할은 그대로");
    }

    @Test
    void 지정이_없어도_setMember로_정할_수_있다() {
        policy.setMember(WORK, MemberRole.APPROVER, 5L);
        assertEquals(Set.of(MemberRole.APPROVER), policy.getMemberRole(WORK, 5L));
    }

    @Test
    void 이전_사람이_다른_역할도_가졌으면_그_역할은_남는다() {
        policy.addMember(WORK, 3L, MemberRole.AUTHOR);
        policy.addMember(WORK, 3L, MemberRole.REVIEWER);
        policy.setMember(WORK, MemberRole.REVIEWER, 2L);
        assertEquals(Set.of(MemberRole.AUTHOR), policy.getMemberRole(WORK, 3L));
    }

    @Test
    void 작성자는_setMember로_바꿀_수_없다() {
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> policy.setMember(WORK, MemberRole.AUTHOR, 2L)).getStatus());
    }

    @Test
    void 구성원인_작업의_ID를_역할별로_찾는다() {
        policy.addMember(12L, 2L, MemberRole.REVIEWER);
        policy.addMember(15L, 2L, MemberRole.AUTHOR);
        policy.addMember(15L, 2L, MemberRole.REVIEWER);
        policy.addMember(13L, 2L, MemberRole.APPROVER);
        policy.addMember(14L, 1L, MemberRole.AUTHOR);

        assertEquals(List.of(12L, 13L, 15L), policy.getWorkIds(2L, null), "중복 없이 작은 번호부터");
        assertEquals(List.of(12L, 15L), policy.getWorkIds(2L, MemberRole.REVIEWER));
        assertEquals(List.of(), policy.getWorkIds(5L, null));
    }

    @Test
    void 사용자_찾기는_본인을_빼고_이름이나_이메일로_거른다() {
        when(tokens.getCurrentUserId()).thenReturn(1L);
        assertEquals(List.of(2L, 3L, 4L, 5L), policy.getUsers(null).stream().map(User::getUserId).toList());
        assertEquals(List.of(2L, 3L, 4L, 5L), policy.getUsers("  ").stream().map(User::getUserId).toList());
        assertEquals(List.of(2L), policy.getUsers("지은").stream().map(User::getUserId).toList());
        assertEquals(List.of(4L), policy.getUsers("SEOYEON").stream().map(User::getUserId).toList());
        assertEquals(List.of(), policy.getUsers("하늘"), "본인은 찾지 않는다");
    }

    @Test
    void 사용자_찾기는_최대_20명이다() {
        for (int i = 0; i < 30; i++) {
            users.save(new User(0, "팀원" + i, "member" + i + "@have.test", "hash"));
        }
        when(tokens.getCurrentUserId()).thenReturn(1L);
        assertEquals(20, policy.getUsers("").size());
        assertEquals(20, policy.getUsers("팀원").size());
    }
}
