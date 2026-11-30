package have.audit;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import have.auth.TokenService;
import have.common.code.NotificationType;
import have.persistence.audit.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class NotificationControllerTest {

    private static final Instant CREATED_AT = Instant.parse("2026-11-27T05:14:02Z");
    private static final Instant READ_AT = CREATED_AT.plusSeconds(30);

    @Autowired
    private MockMvc mvc;

    @Autowired
    private TokenService tokens;

    @Autowired
    private NotificationRepository repository;

    @Test
    void 내_알림만_시간_역순으로_보이고_unread로_필터링한다() throws Exception {
        Notification older = saveNotification(1_001L, CREATED_AT.minusSeconds(1), null);
        Notification alreadyRead = saveNotification(1_001L, CREATED_AT, READ_AT);
        Notification latest = saveNotification(1_001L, CREATED_AT, null);
        saveNotification(1_002L, CREATED_AT.plusSeconds(1), null);

        mvc.perform(get("/api/notifications").param("userId", "1002")
                        .header(HttpHeaders.AUTHORIZATION, getAuthorization(1_001L)))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].notificationId").value(latest.getNotificationId()))
                .andExpect(jsonPath("$[0].type").value("REVIEW_REQUESTED"))
                .andExpect(jsonPath("$[0].versionId").value(21))
                .andExpect(jsonPath("$[0].createdAt").value(CREATED_AT.toString()))
                .andExpect(jsonPath("$[0].readAt").hasJsonPath())
                .andExpect(jsonPath("$[0].readAt").value(nullValue()))
                .andExpect(jsonPath("$[0].userId").doesNotHaveJsonPath())
                .andExpect(jsonPath("$[1].notificationId").value(alreadyRead.getNotificationId()))
                .andExpect(jsonPath("$[1].readAt").value(READ_AT.toString()))
                .andExpect(jsonPath("$[2].notificationId").value(older.getNotificationId()));

        mvc.perform(get("/api/notifications").param("unread", "true")
                        .header(HttpHeaders.AUTHORIZATION, getAuthorization(1_001L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].notificationId").value(latest.getNotificationId()))
                .andExpect(jsonPath("$[1].notificationId").value(older.getNotificationId()));

        mvc.perform(get("/api/notifications").param("unread", "false")
                        .header(HttpHeaders.AUTHORIZATION, getAuthorization(1_098L)))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void 읽음_처리는_같은_응답을_반환하고_읽지_않은_목록에서_제외한다() throws Exception {
        Notification notification = saveNotification(1_003L, CREATED_AT, null);
        String authorization = getAuthorization(1_003L);

        String first = mvc.perform(post("/api/notifications/{id}/read", notification.getNotificationId())
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notificationId").value(notification.getNotificationId()))
                .andExpect(jsonPath("$.createdAt").value(CREATED_AT.toString()))
                .andExpect(jsonPath("$.readAt").isString())
                .andExpect(jsonPath("$.userId").doesNotHaveJsonPath())
                .andReturn().getResponse().getContentAsString();
        Instant firstReadAt = repository.getById(notification.getNotificationId()).getReadAt();

        String repeated = mvc.perform(post("/api/notifications/{id}/read", notification.getNotificationId())
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readAt").value(firstReadAt.toString()))
                .andReturn().getResponse().getContentAsString();

        assertEquals(first, repeated);
        mvc.perform(get("/api/notifications").param("unread", "true")
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void 타인의_알림과_없는_알림은_같은_404를_반환한다() throws Exception {
        Notification other = saveNotification(1_004L, CREATED_AT, null);
        String authorization = getAuthorization(1_005L);

        String forbidden = mvc.perform(post("/api/notifications/{id}/read", other.getNotificationId())
                        .param("userId", "1004").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andReturn().getResponse().getContentAsString();
        String missing = mvc.perform(post("/api/notifications/{id}/read", Long.MAX_VALUE)
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isNotFound())
                .andReturn().getResponse().getContentAsString();

        assertEquals(missing, forbidden);
        assertNull(repository.getById(other.getNotificationId()).getReadAt());
    }

    @Test
    void 알림_API에는_토큰이_필요하고_잘못된_입력은_400이다() throws Exception {
        mvc.perform(get("/api/notifications")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/notifications/1/read")).andExpect(status().isUnauthorized());

        String authorization = getAuthorization(1_006L);
        mvc.perform(get("/api/notifications").param("unread", "unknown")
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(post("/api/notifications/9223372036854775808/read")
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    private Notification saveNotification(long userId, Instant createdAt, Instant readAt) {
        return repository.save(new Notification(null, userId, 21L, NotificationType.REVIEW_REQUESTED,
                createdAt, readAt));
    }

    private String getAuthorization(long userId) {
        return "Bearer " + tokens.createToken(userId);
    }
}
