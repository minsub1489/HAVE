package have.auth.token;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static java.nio.charset.StandardCharsets.UTF_8;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Enumeration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import have.auth.TokenService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

@Service
public class HmacTokenService implements TokenService {

    private static final String ALGORITHM = "HmacSHA256";
    private static final int KEY_BYTES = 32;
    private static final Duration LIFETIME = Duration.ofHours(12);
    private static final int MAX_TOKEN_LENGTH = 256;
    private static final byte[] SIGNING_CONTEXT = "HAVE:AUTH:v1:".getBytes(US_ASCII);
    private static final Pattern TOKEN_FORMAT = Pattern.compile("([A-Za-z0-9_-]+)\\.([A-Za-z0-9_-]{43})");
    private static final Pattern BEARER_HEADER = Pattern.compile("Bearer +([^ ]+)", Pattern.CASE_INSENSITIVE);
    private static final String USER_ID_ATTRIBUTE = HmacTokenService.class.getName() + ".userId";
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

    private final ObjectMapper mapper;
    private final Clock clock;
    private final SecretKey key;

    @Autowired
    public HmacTokenService(Environment environment, ObjectMapper mapper) {
        this(mapper, Clock.systemUTC(), getSigningKey(environment));
    }

    HmacTokenService(ObjectMapper mapper, Clock clock, SecretKey key) {
        this.mapper = mapper;
        this.clock = clock;
        this.key = key;
    }

    private static SecretKey getSigningKey(Environment environment) {
        if (environment.matchesProfiles("stub & !jdbc")) {
            byte[] key = new byte[KEY_BYTES];
            new SecureRandom().nextBytes(key);
            return new SecretKeySpec(key, ALGORITHM);
        }

        String secret = environment.getProperty("have.token.secret", "");
        byte[] key = secret.getBytes(UTF_8);
        if (secret.isBlank() || key.length < KEY_BYTES) {
            throw new IllegalStateException("HAVE_TOKEN_SECRET에 32바이트 이상의 임의 비밀 값을 설정해 주세요.");
        }
        return new SecretKeySpec(key, ALGORITHM);
    }

    @Override
    public String createToken(long userId) {
        if (userId <= 0) {
            throw new IllegalArgumentException("사용자 ID는 양수여야 합니다.");
        }
        ObjectNode claims = mapper.createObjectNode()
                .put("userId", userId)
                .put("exp", clock.instant().plus(LIFETIME).getEpochSecond());
        String payload = ENCODER.encodeToString(mapper.writeValueAsBytes(claims));
        return payload + "." + getSignature(payload);
    }

    @Override
    public Instant getExpiresAt(String token) {
        Claims claims = getClaims(token);
        return claims == null ? null : claims.expiresAt;
    }

    @Override
    public Long getCurrentUserId() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return null;
        }

        HttpServletRequest request = attributes.getRequest();
        if (request.getAttribute(USER_ID_ATTRIBUTE) instanceof Long userId) {
            return userId;
        }

        Claims claims = getClaims(getBearerToken(request));
        if (claims == null) {
            return null;
        }
        request.setAttribute(USER_ID_ATTRIBUTE, claims.userId);
        return claims.userId;
    }

    private static String getBearerToken(HttpServletRequest request) {
        Enumeration<String> headers = request.getHeaders(HttpHeaders.AUTHORIZATION);
        if (!headers.hasMoreElements()) {
            return null;
        }
        String value = headers.nextElement();
        if (headers.hasMoreElements() || value.length() > MAX_TOKEN_LENGTH + 32) {
            return null;
        }
        Matcher matcher = BEARER_HEADER.matcher(value);
        return matcher.matches() ? matcher.group(1) : null;
    }

    private Claims getClaims(String token) {
        if (token == null || token.length() > MAX_TOKEN_LENGTH) {
            return null;
        }
        Matcher parts = TOKEN_FORMAT.matcher(token);
        if (!parts.matches()) {
            return null;
        }
        String payload = parts.group(1);
        if (!MessageDigest.isEqual(getSignature(payload).getBytes(US_ASCII), parts.group(2).getBytes(US_ASCII))) {
            return null;
        }

        try {
            JsonNode claims = mapper.readTree(DECODER.decode(payload));
            if (claims == null || !claims.isObject() || claims.size() != 2) {
                return null;
            }
            JsonNode userId = claims.path("userId");
            JsonNode expires = claims.path("exp");
            if (!isLong(userId) || !isLong(expires) || userId.longValue() <= 0) {
                return null;
            }
            Instant expiresAt = Instant.ofEpochSecond(expires.longValue());
            return clock.instant().isBefore(expiresAt) ? new Claims(userId.longValue(), expiresAt) : null;
        } catch (JacksonException | IllegalArgumentException | DateTimeException e) {
            return null;
        }
    }

    private static boolean isLong(JsonNode value) {
        return value.isIntegralNumber() && value.canConvertToLong();
    }

    private String getSignature(String payload) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            mac.update(SIGNING_CONTEXT);
            return ENCODER.encodeToString(mac.doFinal(payload.getBytes(US_ASCII)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("로그인 토큰 서명을 계산할 수 없습니다.", e);
        }
    }

    private static final class Claims {
        private final long userId;
        private final Instant expiresAt;

        private Claims(long userId, Instant expiresAt) {
            this.userId = userId;
            this.expiresAt = expiresAt;
        }
    }
}
