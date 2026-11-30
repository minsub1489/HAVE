package have.auth.token;

import have.auth.TokenService;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
class TokenWebConfiguration implements WebMvcConfigurer {

    private final TokenService tokens;

    TokenWebConfiguration(TokenService tokens) {
        this.tokens = tokens;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new TokenInterceptor(tokens)).addPathPatterns("/api/**");
    }
}
