package have.review;

import java.util.List;

import have.persistence.review.ReviewRepository;
import have.review.gate.GatePolicy;
import have.review.model.ChecklistItem;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * 검토 코드성 데이터를 넣는다(stub 프로필에서만, 서버가 시작할 때). 담당 B, B9.
 * 체크리스트 4항목(확장 프로그램 1.1.0의 CHECKLIST)과 위험 등급 기준 GP-2026-1(경계 4 · 7).
 * jdbc 프로필은 같은 내용을 db/seed/02_review_codes.sql로 넣는다. 두 곳의 값이 같아야 한다.
 */
@Component
@Profile("stub")
public class ReviewSeed implements ApplicationRunner {

    static final GatePolicy POLICY = new GatePolicy(GatePolicy.CURRENT_VERSION, 4, 7);

    static final List<String> CHECKLIST = List.of(
            "등록된 버전의 파일을 직접 열어 확인했어요",
            "AI 사용 신고 범위와 결과물 내용을 대조했어요",
            "근거자료(출처·기록)를 확인했어요",
            "이해 확인 답변이 결과물 내용과 맞는지 확인했어요");

    private final ReviewRepository reviews;

    public ReviewSeed(ReviewRepository reviews) {
        this.reviews = reviews;
    }

    @Override
    public void run(ApplicationArguments args) {
        putSeed(reviews);
    }

    /** 기준과 체크리스트가 없으면 넣는다(테스트도 이것으로 같은 시드를 넣는다). */
    public static void putSeed(ReviewRepository reviews) {
        if (reviews.getPolicy(POLICY.getPolicyVersion()) == null) {
            reviews.savePolicy(POLICY);
        }
        if (reviews.getChecklistItems().isEmpty()) {
            for (int i = 0; i < CHECKLIST.size(); i++) {
                reviews.saveChecklistItem(new ChecklistItem((long) i + 1, CHECKLIST.get(i), true));
            }
        }
    }
}
