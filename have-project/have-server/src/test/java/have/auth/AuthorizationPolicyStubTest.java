package have.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.Set;

import have.common.code.MemberRole;
import have.persistence.auth.UserRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

/** stub 프로필로 서버 전체를 띄웠을 때 시드 계정이 들어가고, 권한 정책이 진짜 구현으로 동작하는지 확인한다(B3 · B2). */
@SpringBootTest
@DirtiesContext
class AuthorizationPolicyStubTest {

    @Autowired
    private IAuthorization authorization;

    @Autowired
    private UserRepository users;

    @Test
    void 서버가_뜨면_시드_계정_5명이_들어간다() {
        assertEquals(5, users.getUsers().size());
        assertEquals("김하늘", users.getByEmail("haneul@have.test").getName());
        assertEquals(4L, users.getByEmail("seoyeon@have.test").getUserId());
    }

    @Test
    void 공용_대역이_아니라_AuthorizationPolicy가_쓰이고_멤버를_등록할_수_있다() {
        assertInstanceOf(AuthorizationPolicy.class, unwrap(authorization));
        authorization.addMember(900L, 1L, MemberRole.AUTHOR);
        assertEquals(Set.of(MemberRole.AUTHOR), authorization.getMemberRole(900L, 1L));
    }

    private static Object unwrap(Object bean) {
        try {
            return ((org.springframework.aop.framework.Advised) bean).getTargetSource().getTarget();
        } catch (ClassCastException e) {
            return bean;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
