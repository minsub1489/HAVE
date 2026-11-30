package have.auth.token;

import have.auth.TokenService;
import have.common.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

final class TokenInterceptor implements HandlerInterceptor {

    private final TokenService tokens;

    TokenInterceptor(TokenService tokens) {
        this.tokens = tokens;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 정적 리소스와 등록되지 않은 주소는 Spring MVC의 처리를 따르게 한다.
        if (!(handler instanceof HandlerMethod) || isPublicEndpoint(request)) {
            return true;
        }
        if (tokens.getCurrentUserId() == null) {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            throw ApiException.unauthorized("로그인이 필요해요.");
        }
        return true;
    }

    private static boolean isPublicEndpoint(HttpServletRequest request) {
        Object route = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        return switch (request.getMethod()) {
            case "GET" -> "/api/health".equals(route);
            case "POST" -> "/api/auth/login".equals(route) || "/api/public/verifications".equals(route);
            default -> false;
        };
    }
}
