package have.work.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import have.auth.IAuthorization;
import have.auth.TokenService;
import have.auth.User;
import have.common.ApiException;
import have.common.code.ActorType;
import have.common.code.ContributionStage;
import have.work.service.ContributionDetail;
import have.work.service.ContributionService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** A3 진입점 (docs/api.md 4.5). */
@WebMvcTest(ContributionController.class)
class ContributionControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ContributionService contributionService;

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
    void 기여_기록_추가는_201이다() throws Exception {
        when(contributionService.addContribution(eq(1L), eq(21L), any())).thenReturn(new ContributionDetail(1, ContributionStage.DRAFT,
                ActorType.AI, "목차와 1차 초안을 생성했어요.", Instant.parse("2026-11-30T05:12:50Z")));

        mvc.perform(post("/api/versions/21/contributions").contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"stage\": \"DRAFT\", \"actorType\": \"AI\", \"note\": \"목차와 1차 초안을 생성했어요.\" }"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.recordId").value(1))
                .andExpect(jsonPath("$.stage").value("DRAFT"))
                .andExpect(jsonPath("$.actorType").value("AI"))
                .andExpect(jsonPath("$.createdAt").value("2026-11-30T05:12:50Z"));
    }

    @Test
    void 승인된_버전이면_409다() throws Exception {
        when(contributionService.addContribution(eq(1L), eq(21L), any())).thenThrow(ApiException.conflict("승인된 버전에는 기여 기록을 더할 수 없어요."));
        mvc.perform(post("/api/versions/21/contributions").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONFLICT"));
    }
}
