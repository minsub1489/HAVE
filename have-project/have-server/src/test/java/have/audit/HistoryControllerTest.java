package have.audit;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import have.approval.ApprovalCaseResponse.UserRef;
import have.audit.HistoryService.ChainStatus;
import have.audit.HistoryService.EventView;
import have.audit.HistoryService.LatestStatus;
import have.auth.IAuthorization;
import have.auth.TokenService;
import have.common.ApiException;
import have.common.code.AuditAction;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** 이력 조회 진입점 (docs/api.md 9.1 ~ 9.3, 묶음 7). */
@WebMvcTest(HistoryController.class)
class HistoryControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    HistoryService history;

    @MockitoBean
    IAuthorization authorization;

    @MockitoBean
    TokenService tokenService;

    @BeforeEach
    void setUp() {
        when(tokenService.getCurrentUserId()).thenReturn(1L);
    }

    private static EventView getEvent(AuditAction action, UserRef actor) {
        return new EventView(new AuditEvent(108L, 12L, 1, actor == null ? null : 4L, action, null, Instant.parse("2026-12-01T02:40:11Z"),
                "0".repeat(64), "a1".repeat(32)), actor);
    }

    @Test
    void 이력은_문서의_모양으로_조건을_넘겨_조회한다() throws Exception {
        when(history.getHistory(12L, 1, "approval")).thenReturn(List.of(getEvent(AuditAction.ISSUE_CERTIFICATE, null),
                getEvent(AuditAction.APPROVE, new UserRef(4L, "박서연"))));
        mvc.perform(get("/api/works/12/history").param("versionNo", "1").param("type", "approval"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].action").value("ISSUE_CERTIFICATE"))
                .andExpect(jsonPath("$[0].actor").isEmpty())
                .andExpect(jsonPath("$[1].eventId").value(108))
                .andExpect(jsonPath("$[1].versionNo").value(1))
                .andExpect(jsonPath("$[1].actor.name").value("박서연"))
                .andExpect(jsonPath("$[1].occurredAt").value("2026-12-01T02:40:11Z"))
                .andExpect(jsonPath("$[1].eventHash").value("a1".repeat(32)))
                .andExpect(jsonPath("$[1].prevHash").doesNotExist());
    }

    @Test
    void 조건이_틀리면_400_구성원이_아니면_403이다() throws Exception {
        when(history.getHistory(12L, null, "nope")).thenThrow(ApiException.badRequest("기록 유형을 확인해 주세요."));
        mvc.perform(get("/api/works/12/history").param("type", "nope")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/works/12/history").param("versionNo", "abc")).andExpect(status().isBadRequest());
        when(history.getHistory(13L, null, null)).thenThrow(ApiException.forbidden("이 작업의 구성원만 이력을 볼 수 있어요."));
        mvc.perform(get("/api/works/13/history")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("이 작업의 구성원만 이력을 볼 수 있어요."));
    }

    @Test
    void 최신_상태는_마지막_이력과_건수다() throws Exception {
        when(history.getLatestStatus(12L)).thenReturn(new LatestStatus(12L, 14, getEvent(AuditAction.APPROVE, new UserRef(4L, "박서연"))));
        mvc.perform(get("/api/works/12/status")).andExpect(status().isOk())
                .andExpect(jsonPath("$.workId").value(12))
                .andExpect(jsonPath("$.eventCount").value(14))
                .andExpect(jsonPath("$.lastEvent.action").value("APPROVE"));
    }

    @Test
    void 해시_체인은_처음_어긋난_이력을_알린다() throws Exception {
        when(history.isChainValid(12L)).thenReturn(new ChainStatus(true, 14, null));
        mvc.perform(get("/api/works/12/history/chain")).andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true)).andExpect(jsonPath("$.brokenEventId").isEmpty());
        when(history.isChainValid(13L)).thenReturn(new ChainStatus(false, 14, 9L));
        mvc.perform(get("/api/works/13/history/chain")).andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false)).andExpect(jsonPath("$.brokenEventId").value(9));
    }
}
