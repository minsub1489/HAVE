package have.review;

import java.util.List;

/**
 * 03 Review가 04 Approval에 제공하는 인터페이스 (컴포넌트 다이어그램 v2). 구현: ReviewService. 담당 B.
 */
public interface IReviewResult {

    /** 그 버전의 확정된 검토 결과. 끝난 검토가 없으면 null. */
    ConfirmedResult getConfirmedResult(long versionId);

    /** 그 버전이 검토를 통과했는가 (등급별 기준, 치명 오류 없음, 체크리스트 4/4, 보완 항목 없음). */
    boolean isPassed(long versionId);

    /**
     * 그 검토 회차의 보완 요청 항목(번호 순). 없으면 빈 목록. 11/30 추가(2단계 가이드라인 결정 2).
     * 02의 재제출(UC05, isAllResolved)이 부른다. 로그인 사용자를 보지 않는다.
     */
    List<FeedbackPoint> getFeedbackItems(long reviewId);
}
