package have.auth.token;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import tools.jackson.databind.json.JsonMapper;

class HmacTokenServiceTest {

    private static final Instant START = Instant.parse("2026-11-28T10:00:00Z");
    private static final Instant EXPIRES_AT = START.plus(Duration.ofHours(12));
    private static final SecretKeySpec TEST_KEY = new SecretKeySpec(new byte[32], "HmacSHA256");
    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void 만료_직전까지_검증되고_만료_시각부터는_거절한다() {
        String token = getServiceAt(START).createToken(42L);

        assertEquals(EXPIRES_AT, getServiceAt(START).getExpiresAt(token));
        assertEquals(EXPIRES_AT, getServiceAt(EXPIRES_AT.minusNanos(1)).getExpiresAt(token));
        assertNull(getServiceAt(EXPIRES_AT).getExpiresAt(token));
        assertNull(getServiceAt(EXPIRES_AT.plusSeconds(1)).getExpiresAt(token));
    }

    @Test
    void 서명이_틀리거나_형식이_잘못된_토큰은_거절한다() {
        HmacTokenService service = getServiceAt(START);
        String token = service.createToken(42L);
        String changedPayload = (token.startsWith("A") ? "B" : "A") + token.substring(1);
        int signatureStart = token.indexOf('.') + 1;
        String changedSignature = token.substring(0, signatureStart)
                + (token.charAt(signatureStart) == 'A' ? 'B' : 'A') + token.substring(signatureStart + 1);

        assertNull(service.getExpiresAt(null));
        assertNull(service.getExpiresAt(changedPayload));
        assertNull(service.getExpiresAt(changedSignature));
        assertNull(service.getExpiresAt(token + "="));
        assertNull(service.getExpiresAt(token + ".extra"));
        assertNull(service.getExpiresAt("a".repeat(256) + token));
        assertNull(service.getCurrentUserId());
        assertThrows(IllegalArgumentException.class, () -> service.createToken(0L));
    }

    @Test
    void stub은_서버마다_다른_임시_키를_사용한다() {
        MockEnvironment environment = new MockEnvironment().withProperty("have.token.secret", "x".repeat(32));
        environment.setDefaultProfiles("stub");
        HmacTokenService first = new HmacTokenService(environment, mapper);
        HmacTokenService restarted = new HmacTokenService(environment, mapper);
        String token = first.createToken(42L);

        assertNotNull(first.getExpiresAt(token));
        assertNull(restarted.getExpiresAt(token));
    }

    @Test
    void jdbc는_기본값을_거절하고_환경_변수로_설정한_키를_사용한다() {
        MockEnvironment environment = new MockEnvironment().withProperty("have.token.secret",
                "${HAVE_TOKEN_SECRET:dev-only-secret-change-me}");
        environment.setActiveProfiles("jdbc");
        assertThrows(IllegalStateException.class, () -> new HmacTokenService(environment, mapper));

        environment.setProperty("HAVE_TOKEN_SECRET", "x".repeat(31));
        assertThrows(IllegalStateException.class, () -> new HmacTokenService(environment, mapper));

        environment.setProperty("HAVE_TOKEN_SECRET", "test-only-secret-for-jdbc-key-resolution");
        HmacTokenService first = new HmacTokenService(environment, mapper);
        HmacTokenService restarted = new HmacTokenService(environment, mapper);
        String token = first.createToken(42L);
        Instant expiresAt = first.getExpiresAt(token);
        assertNotNull(expiresAt);
        assertEquals(expiresAt, restarted.getExpiresAt(token));
    }

    private HmacTokenService getServiceAt(Instant instant) {
        return new HmacTokenService(mapper, Clock.fixed(instant, ZoneOffset.UTC), TEST_KEY);
    }
}
