package have.review.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import have.auth.IAuthorization;
import have.auth.TokenService;
import have.auth.User;
import have.common.ApiException;
import have.common.code.ChallengeKind;
import have.common.code.ConfidenceLevel;
import have.common.code.RequestState;
import have.review.service.ChallengeInfo;
import have.review.service.ReviewRequestInfo;
import have.review.service.ReviewRequestService;
import have.review.service.ReviewService;
import have.review.service.UserRef;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** 2단계에 더한 검토 진입점 (docs/api.md 5.4 · 5.6, 묶음 2). */
@WebMvcTest(ReviewRequestController.class)
class ReviewRequestControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ReviewRequestService requestService;

    @MockitoBean
    ReviewService reviewService;

    @MockitoBean
    IAuthorization authorization;

    @MockitoBean
    TokenService tokenService;

    @BeforeEach
    void setUp() {
        when(tokenService.getCurrentUserId()).thenReturn(1L);
        when(authorization.getCurrentUser()).thenReturn(new User(1L, "김하늘", "haneul@have.test", "x"));
    }

    private static ReviewRequestInfo getInfo(RequestState state) {
        return new ReviewRequestInfo(31L, 12L, 21L, 1, state, new UserRef(2L, "김지은"), new UserRef(4L, "박서연"), null,
                LocalDate.of(2026, 12, 2), Instant.parse("2026-11-30T05:14:02Z"), null, null);
    }

    @Test
    void 검토_요청_취소는_200이고_사유를_넘긴다() throws Exception {
        when(requestService.cancelRequest(eq(31L), any())).thenReturn(getInfo(RequestState.CANCELED));
        mvc.perform(post("/api/review-requests/31/cancel").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"파일을 잘못 올렸어요.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestId").value(31))
                .andExpect(jsonPath("$.state").value("CANCELED"));
        ArgumentCaptor<have.review.service.CancelForm> form = ArgumentCaptor.forClass(have.review.service.CancelForm.class);
        org.mockito.Mockito.verify(requestService).cancelRequest(eq(31L), form.capture());
        org.junit.jupiter.api.Assertions.assertEquals("파일을 잘못 올렸어요.", form.getValue().getReason());
    }

    @Test
    void 취소_사유가_틀리면_400과_칸별_문장이다() throws Exception {
        when(requestService.cancelRequest(eq(31L), any())).thenThrow(ApiException.badRequest("취소 사유를 500자 이내로 입력해 주세요.",
                Map.of("reason", "취소 사유를 500자 이내로 입력해 주세요.")));
        mvc.perform(post("/api/review-requests/31/cancel").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fields.reason").value("취소 사유를 500자 이내로 입력해 주세요."));
    }

    @Test
    void 답변_임시_저장은_PUT이고_과제_목록을_돌려준다() throws Exception {
        when(requestService.saveAnswers(eq(31L), any())).thenReturn(List.of(new ChallengeInfo(71L, ChallengeKind.TEACH_BACK, "설명해 주세요.", null,
                new ChallengeInfo.ResponseInfo(81L, "쓰는 중", ConfidenceLevel.LOW, null), null)));
        mvc.perform(put("/api/review-requests/31/answers").contentType(MediaType.APPLICATION_JSON)
                .content("{\"answers\":[{\"challengeId\":71,\"answer\":\"쓰는 중\",\"confidence\":\"LOW\"},{\"challengeId\":72,\"answer\":\"\",\"confidence\":null}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].challengeId").value(71))
                .andExpect(jsonPath("$[0].response.answer").value("쓰는 중"))
                .andExpect(jsonPath("$[0].response.submittedAt").isEmpty());
    }

    @Test
    void 확신_정도에_모르는_값이_오면_400이다() throws Exception {
        mvc.perform(put("/api/review-requests/31/answers").contentType(MediaType.APPLICATION_JSON)
                .content("{\"answers\":[{\"challengeId\":71,\"answer\":\"\",\"confidence\":\"NOPE\"}]}"))
                .andExpect(status().isBadRequest());
    }
}
