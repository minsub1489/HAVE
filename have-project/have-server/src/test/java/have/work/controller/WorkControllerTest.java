package have.work.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import have.auth.IAuthorization;
import have.auth.TokenService;
import have.auth.User;
import have.common.ApiException;
import have.common.code.MemberRole;
import have.common.code.WorkStatus;
import have.work.service.DisclosureDetail;
import have.work.service.UserRef;
import have.work.service.VersionSummary;
import have.work.service.WorkDetail;
import have.work.service.WorkRequest;
import have.work.service.WorkService;
import have.work.service.WorkSummary;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** A2 · A6 진입점: 주소 · 상태 코드 · JSON 모양(docs/api.md 4.1 ~ 4.3). */
@WebMvcTest(WorkController.class)
class WorkControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    WorkService workService;

    @MockitoBean
    IAuthorization authorization;

    @MockitoBean
    TokenService tokenService;

    @BeforeEach
    void setUp() {
        when(tokenService.getCurrentUserId()).thenReturn(1L);
        when(authorization.getCurrentUser()).thenReturn(new User(1L, "김하늘", "author@have.test", "x"));
    }

    @Test
    void 작업_생성은_201과_Work_객체를_돌려준다() throws Exception {
        when(workService.createWork(eq(1L), any(WorkRequest.class))).thenReturn(new WorkDetail(12L, "HAVE 설계 보고서",
                new UserRef(1L, "김하늘"), List.of(MemberRole.AUTHOR), null, null, new DisclosureDetail(true, "", List.of()), List.of()));

        mvc.perform(post("/api/works").contentType(MediaType.APPLICATION_JSON).content("""
                { "title": "HAVE 설계 보고서", "aiDisclosureDraft": { "noAiUsed": true, "usageScope": "", "tools": [] } }"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.workId").value(12))
                .andExpect(jsonPath("$.owner.name").value("김하늘"))
                .andExpect(jsonPath("$.myRoles[0]").value("AUTHOR"))
                .andExpect(jsonPath("$.reviewer").doesNotExist())
                .andExpect(jsonPath("$.aiDisclosureDraft.noAiUsed").value(true))
                .andExpect(jsonPath("$.versions").isEmpty());

        ArgumentCaptor<WorkRequest> captor = ArgumentCaptor.forClass(WorkRequest.class);
        verify(workService).createWork(eq(1L), captor.capture());
        org.junit.jupiter.api.Assertions.assertEquals("HAVE 설계 보고서", captor.getValue().getTitle());
        org.junit.jupiter.api.Assertions.assertTrue(captor.getValue().getAiDisclosureDraft().getNoAiUsed());
    }

    @Test
    void 검사_오류는_공통_오류_본문으로_나간다() throws Exception {
        when(workService.createWork(eq(1L), any())).thenThrow(ApiException.badRequest("작업명을 1~100자로 입력해 주세요.",
                java.util.Map.of("title", "작업명을 1~100자로 입력해 주세요.")));

        mvc.perform(post("/api/works").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fields.title").value("작업명을 1~100자로 입력해 주세요."));
    }

    @Test
    void 작업_목록은_조건을_넘기고_요약을_돌려준다() throws Exception {
        when(workService.getWorks(1L, "APPROVER", "APPROVAL_PENDING", "보고서")).thenReturn(List.of(new WorkSummary(12L, "HAVE 설계 보고서",
                new UserRef(1L, "김하늘"), List.of(MemberRole.APPROVER),
                new VersionSummary(21L, 1, WorkStatus.APPROVAL_PENDING, Instant.parse("2026-11-30T05:12:44Z")),
                List.of(new VersionSummary(21L, 1, WorkStatus.APPROVAL_PENDING, null)))));

        mvc.perform(get("/api/works").param("role", "APPROVER").param("status", "APPROVAL_PENDING").param("keyword", "보고서"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].latestVersion.status").value("APPROVAL_PENDING"))
                .andExpect(jsonPath("$[0].latestVersion.createdAt").value("2026-11-30T05:12:44Z"))
                .andExpect(jsonPath("$[0].versions[0].versionId").value(21))
                .andExpect(jsonPath("$[0].versions[0].createdAt").doesNotExist());
    }

    @Test
    void 작업_상세의_권한_오류는_403이다() throws Exception {
        when(workService.getWork(1L, 12L)).thenThrow(ApiException.forbidden("이 작업의 구성원만 볼 수 있어요."));
        mvc.perform(get("/api/works/12")).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
