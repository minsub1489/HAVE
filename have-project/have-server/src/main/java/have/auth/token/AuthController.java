package have.auth.token;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import have.auth.Credential;
import have.auth.IAuthorization;
import have.auth.TokenService;
import have.auth.User;
import have.common.ApiException;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
public class AuthController {

    private final IAuthorization authorization;
    private final TokenService tokens;

    public AuthController(IAuthorization authorization, TokenService tokens) {
        this.authorization = authorization;
        this.tokens = tokens;
    }

    @PostMapping("/api/auth/login")
    public ResponseEntity<Map<String, Object>> login(@RequestBody JsonNode body) {
        JsonNode email = body.path("email");
        JsonNode password = body.path("password");
        if (!email.isString() || !password.isString()) {
            throw ApiException.badRequest("요청 형식을 확인해 주세요.");
        }

        String token = authorization.login(new Credential(email.stringValue(), password.stringValue()));
        Instant expiresAt = tokens.getExpiresAt(token);
        if (expiresAt == null) {
            throw new IllegalStateException("로그인 정책이 유효한 토큰을 반환하지 않았습니다.");
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Map.of("token", token, "expiresAt", expiresAt));
    }

    @PostMapping("/api/auth/logout")
    public ResponseEntity<Void> logout() {
        authorization.logout();
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/auth/me")
    public User getCurrentUser() {
        return authorization.getCurrentUser();
    }

    @GetMapping("/api/users")
    public List<User> getUsers(@RequestParam(name = "keyword", defaultValue = "") String keyword) {
        return authorization.getUsers(keyword);
    }
}
