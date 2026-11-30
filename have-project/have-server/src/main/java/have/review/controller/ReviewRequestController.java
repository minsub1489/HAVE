package have.review.controller;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import have.common.ApiException;
import have.common.code.RequestState;
import have.review.service.AnswerForm;
import have.review.service.AssignedRequest;
import have.review.service.CancelForm;
import have.review.service.ChallengeInfo;
import have.review.service.ReviewForm;
import have.review.service.ReviewRequestForm;
import have.review.service.ReviewRequestInfo;
import have.review.service.ReviewRequestService;
import have.review.service.ReviewService;
import have.review.service.RevisionForm;
import have.review.service.StartReviewResult;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 검토 요청 · 이해 확인 · 검토 진입점 (클래스 다이어그램 v3의 ReviewRequestController, docs/api.md 5절). 담당 B, B5 ~ B8.
 * 취소 · 답변 임시 저장(5.4 · 5.6)은 묶음 2, 검토 임시 저장 · 수정 요청(5.10 · 5.12)은 묶음 3에서 더했다(B13 · B15).
 */
@RestController
public class ReviewRequestController {

    private final ReviewRequestService requestService;
    private final ReviewService reviewService;

    public ReviewRequestController(ReviewRequestService requestService, ReviewService reviewService) {
        this.requestService = requestService;
        this.reviewService = reviewService;
    }

    /** 5.2 검토 요청 → 201 */
    @PostMapping("/api/versions/{versionId}/review-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewRequestInfo requestReview(@PathVariable long versionId, @RequestBody ReviewRequestForm form) {
        return requestService.requestReview(versionId, form);
    }

    /** 5.3 버전의 검토 요청 조회 */
    @GetMapping("/api/versions/{versionId}/review-request")
    public ReviewRequestInfo getReviewRequest(@PathVariable long versionId) {
        return requestService.getReviewRequest(versionId);
    }

    /** 5.4 검토 요청 취소 */
    @PostMapping("/api/review-requests/{requestId}/cancel")
    public ReviewRequestInfo cancelRequest(@PathVariable long requestId, @RequestBody CancelForm form) {
        return requestService.cancelRequest(requestId, form);
    }

    /** 5.5 이해 확인 과제 조회 */
    @GetMapping("/api/review-requests/{requestId}/challenges")
    public List<ChallengeInfo> getChallenges(@PathVariable long requestId) {
        return requestService.getChallenges(requestId);
    }

    /** 5.6 답변 임시 저장 */
    @PutMapping("/api/review-requests/{requestId}/answers")
    public List<ChallengeInfo> saveAnswers(@PathVariable long requestId, @RequestBody AnswerForm form) {
        return requestService.saveAnswers(requestId, form);
    }

    /** 5.7 답변 제출 */
    @PostMapping("/api/review-requests/{requestId}/answers/submit")
    public ReviewRequestInfo submitAnswers(@PathVariable long requestId, @RequestBody AnswerForm form) {
        return requestService.submitAnswers(requestId, form);
    }

    /** 5.8 내게 온 검토 요청. assignee는 me만, state는 쉼표로 여러 개(기본 REQUESTED,IN_REVIEW) */
    @GetMapping("/api/review-requests")
    public List<AssignedRequest> getAssignedRequests(@RequestParam(defaultValue = "me") String assignee,
            @RequestParam(required = false) String state) {
        if (!"me".equals(assignee)) {
            throw ApiException.badRequest("assignee는 me만 쓸 수 있어요.");
        }
        return reviewService.getAssignedRequests(getStates(state));
    }

    /** 5.9 검토 시작. 해시가 다르면 200에 halted:true */
    @PostMapping("/api/review-requests/{requestId}/review/start")
    public StartReviewResult startReview(@PathVariable long requestId) {
        return reviewService.startReview(requestId);
    }

    /** 5.10 검토 임시 저장 */
    @PutMapping("/api/review-requests/{requestId}/review/draft")
    public ReviewRequestInfo saveReviewDraft(@PathVariable long requestId, @RequestBody ReviewForm form) {
        return reviewService.saveReviewDraft(requestId, form);
    }

    /** 5.11 검토 통과 */
    @PostMapping("/api/review-requests/{requestId}/review/submit")
    public ReviewRequestInfo submitReview(@PathVariable long requestId, @RequestBody ReviewForm form) {
        return reviewService.submitReview(requestId, form);
    }

    /** 5.12 수정 요청 */
    @PostMapping("/api/review-requests/{requestId}/review/revision-request")
    public ReviewRequestInfo requestRevision(@PathVariable long requestId, @RequestBody RevisionForm form) {
        return reviewService.requestRevision(requestId, form);
    }

    private static Set<RequestState> getStates(String state) {
        Set<RequestState> states = EnumSet.noneOf(RequestState.class);
        if (state == null || state.isBlank()) {
            return states;
        }
        for (String name : state.split(",")) {
            try {
                states.add(RequestState.valueOf(name.trim()));
            } catch (IllegalArgumentException e) {
                throw ApiException.badRequest("검토 요청 상태 값이 올바르지 않아요: " + name.trim());
            }
        }
        return states;
    }
}
