package have.auth.token;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import have.auth.Credential;
import have.auth.IAuthorization;
import have.auth.TokenService;
import have.auth.User;
import have.common.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(AuthControllerTest.PublicRoutes.class)
class AuthControllerTest {

    private static final String EMAIL = "author@have.test";
    private static final String LOGIN_BODY = """
            {"email":"author@have.test","password":"test-password"}
            """;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private TokenService tokens;

    @MockitoBean
    private IAuthorization authorization;

    @Test
    void 로그인_토큰으로_현재_사용자를_조회한다() throws Exception {
        when(authorization.login(any(Credential.class))).thenAnswer(invocation -> {
            Credential credential = invocation.getArgument(0);
            assertEquals(EMAIL, credential.getEmail());
            assertEquals("test-password", credential.getPassword());
            return tokens.createToken(1L);
        });
        when(authorization.getCurrentUser()).thenAnswer(invocation -> {
            assertEquals(1L, tokens.getCurrentUserId());
            return new User(1L, "작성자", EMAIL, "test-hash");
        });

        String response = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_BODY))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andReturn().getResponse().getContentAsString();
        JsonNode body = mapper.readTree(response);
        String token = body.path("token").stringValue();
        assertEquals(tokens.getExpiresAt(token).toString(), body.path("expiresAt").stringValue());

        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "bearer  " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(1))
                .andExpect(jsonPath("$.name").value("작성자"))
                .andExpect(jsonPath("$.email").value(EMAIL))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void 로그인_자격_증명이_맞지_않으면_공통_401을_반환한다() throws Exception {
        when(authorization.login(any(Credential.class)))
                .thenThrow(ApiException.unauthorized("이메일 또는 비밀번호가 맞지 않아요."));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.message").value("이메일 또는 비밀번호가 맞지 않아요."))
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    void 로그인_본문의_형식_오류는_B에_넘기기_전에_거절한다() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"author@have.test\",\"password\":1234}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verifyNoInteractions(authorization);
    }

    @Test
    void 보호_API는_누락된_토큰과_중복_인증_헤더를_거절한다() throws Exception {
        mvc.perform(get("/api/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.fields").isMap());
        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
                .andExpect(status().isUnauthorized());

        String token = tokens.createToken(1L);
        mvc.perform(get("/api/auth/me").param("token", token)).andExpect(status().isUnauthorized());
        String headerValue = "Bearer " + token;
        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, headerValue, headerValue))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(authorization);
    }

    @Test
    void 사용자_검색은_검색어를_위임하고_로그아웃은_204를_반환한다() throws Exception {
        String token = tokens.createToken(1L);
        String headerValue = "Bearer " + token;
        when(authorization.getUsers("검토")).thenReturn(List.of(new User(2L, "검토자", "review@have.test", "test-hash")));
        when(authorization.getUsers("")).thenReturn(List.of());

        mvc.perform(get("/api/users").param("keyword", "검토").header(HttpHeaders.AUTHORIZATION, headerValue))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].userId").value(2))
                .andExpect(jsonPath("$[0].passwordHash").doesNotExist());
        mvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, headerValue))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, headerValue))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(authorization).getUsers("검토");
        verify(authorization).getUsers("");
        verify(authorization).logout();
        assertNotNull(tokens.getExpiresAt(token));
    }

    @Test
    void 공개_API는_메서드와_경로로_제한하고_없는_주소는_404를_반환한다() throws Exception {
        mvc.perform(get("/api/health")).andExpect(status().isOk());
        mvc.perform(post("/api/public/verifications")).andExpect(status().isOk());
        mvc.perform(get("/verify/index.html")).andExpect(status().isOk());
        mvc.perform(get("/api/public/verifications")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/public/internal")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/no-such-thing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @TestConfiguration(proxyBeanMethods = false)
    @RestController
    static class PublicRoutes {

        @PostMapping("/api/public/verifications")
        Map<String, String> getPublicVerification() {
            return Map.of("result", "test");
        }

        @GetMapping("/api/public/verifications")
        Map<String, String> getVerificationDetails() {
            return Map.of("result", "test");
        }

        @PostMapping("/api/public/internal")
        Map<String, String> getInternalResult() {
            return Map.of("result", "test");
        }
    }
}
