package have.persistence.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import have.auth.User;
import have.auth.WorkMember;
import have.common.code.ChallengeKind;
import have.common.code.ConfidenceLevel;
import have.common.code.MemberRole;
import have.common.code.RequestState;
import have.common.code.ReviewDecision;
import have.common.code.ReviewState;
import have.persistence.StubPersistence;
import have.persistence.TableMapping;
import have.persistence.auth.UserMapping;
import have.persistence.auth.WorkMemberMapping;
import have.review.ReviewFixture;
import have.review.gate.GatePolicy;
import have.review.model.Challenge;
import have.review.model.ChallengeResponse;
import have.review.model.ChecklistItem;
import have.review.model.Evaluation;
import have.review.model.Feedback;
import have.review.model.FeedbackItem;
import have.review.model.Review;
import have.review.model.ReviewCheck;
import have.review.model.ReviewRequest;
import have.review.model.RiskAssessment;

import org.junit.jupiter.api.Test;

/** B의 저장 대응 13개(B3 · B9)와 ReviewRepository의 확인. 대응의 열이 db/schema의 테이블 열과 정확히 같은지도 본다. */
class ReviewRepositoryTest {

    private final ReviewFixture f = new ReviewFixture();
    private final ReviewRepository reviews = f.reviews;

    /** 대응마다 모든 열을 채운 엔티티 하나 */
    private static final Map<TableMapping<?>, Object> SAMPLES = new LinkedHashMap<>();

    static {
        Instant at = Instant.parse("2026-11-30T05:00:00Z");
        SAMPLES.put(new UserMapping(), new User(1, "김하늘", "haneul@have.test", "hash"));
        SAMPLES.put(new WorkMemberMapping(), new WorkMember(12, 1, MemberRole.AUTHOR));
        SAMPLES.put(new GatePolicyMapping(), new GatePolicy("GP-2026-1", 4, 7));
        SAMPLES.put(new RiskAssessmentMapping(), new RiskAssessment(21, 1, "GP-2026-1", 2, 2, 1, 0, "근거"));
        SAMPLES.put(new ReviewRequestMapping(), new ReviewRequest(31L, 21, 1, 2, RequestState.REQUESTED, "메시지", LocalDate.of(2026, 12, 2), at));
        SAMPLES.put(new ChallengeMapping(), new Challenge(71L, 31, ChallengeKind.TEACH_BACK, "문장", "기준"));
        SAMPLES.put(new ChallengeResponseMapping(), new ChallengeResponse(81L, 71, "답변", ConfidenceLevel.HIGH, at));
        SAMPLES.put(new EvaluationMapping(), new Evaluation(81, 2, "근거", false));
        SAMPLES.put(new ReviewMapping(), new Review(35L, 31, ReviewState.COMPLETED, "메모", "c0".repeat(32)));
        SAMPLES.put(new ChecklistItemMapping(), new ChecklistItem(1L, "항목", true));
        SAMPLES.put(new ReviewCheckMapping(), new ReviewCheck(35, 1, true));
        SAMPLES.put(new FeedbackMapping(), new Feedback(35, "4/4점 · 치명 오류 없음", "메모", ReviewDecision.PASS));
        SAMPLES.put(new FeedbackItemMapping(), new FeedbackItem(9L, 35, "3장 2절", "출처 표기가 빠졌어요."));
    }

    @Test
    void 대응의_열과_키가_스키마의_테이블과_같다() throws IOException {
        Map<String, Set<String>> schema = getSchemaColumns();
        for (Map.Entry<TableMapping<?>, Object> e : SAMPLES.entrySet()) {
            @SuppressWarnings("unchecked")
            TableMapping<Object> mapping = (TableMapping<Object>) e.getKey();
            Set<String> expected = schema.get(mapping.getTableName());
            assertEquals(expected, mapping.getColumns(e.getValue()).keySet(), mapping.getTableName() + "의 열");
            assertEquals(true, expected.containsAll(mapping.getKeyColumns()), mapping.getTableName() + "의 키");
        }
    }

    @Test
    void 대응은_행과_엔티티를_오가도_값이_같다() {
        for (Map.Entry<TableMapping<?>, Object> e : SAMPLES.entrySet()) {
            @SuppressWarnings("unchecked")
            TableMapping<Object> mapping = (TableMapping<Object>) e.getKey();
            Map<String, Object> row = mapping.getColumns(e.getValue());
            assertEquals(row, mapping.getColumns(mapping.getEntity(new LinkedHashMap<>(row))), mapping.getTableName());
        }
    }

    @Test
    void 시드는_기준_하나와_체크리스트_4항목이다() {
        GatePolicy policy = reviews.getPolicy("GP-2026-1");
        assertEquals(4, policy.getMediumMinTotal());
        assertEquals(7, policy.getHighMinTotal());
        List<ChecklistItem> items = reviews.getChecklistItems();
        assertEquals(List.of(1L, 2L, 3L, 4L), items.stream().map(ChecklistItem::getItemId).toList());
        assertEquals("등록된 버전의 파일을 직접 열어 확인했어요", items.get(0).getCriterion());
    }

    @Test
    void 위험_평가는_순번_순이고_가장_최근_것을_찾는다() {
        reviews.saveRisk(new RiskAssessment(21, 2, "GP-2026-1", 3, 3, 2, 2, "두 번째"));
        reviews.saveRisk(new RiskAssessment(21, 1, "GP-2026-1", 0, 0, 0, 0, "첫 번째"));
        reviews.saveRisk(new RiskAssessment(22, 1, "GP-2026-1", 1, 1, 1, 1, "다른 버전"));
        assertEquals(List.of(1, 2), reviews.getRisks(21).stream().map(RiskAssessment::getAssessmentSeq).toList());
        assertEquals("두 번째", reviews.getLatestRisk(21).getRationale());
        assertEquals("첫 번째", reviews.getRisk(21, 1).getRationale());
        assertNull(reviews.getLatestRisk(99));
    }

    @Test
    void 요청은_자동_번호가_붙고_버전과_검토자로_찾는다() {
        Instant at = Instant.parse("2026-11-30T05:00:00Z");
        ReviewRequest first = reviews.save(new ReviewRequest(null, 21, 1, 2, RequestState.CANCELED, null, null, at));
        ReviewRequest second = reviews.save(new ReviewRequest(null, 21, 1, 3, RequestState.REQUESTED, null, null, at));
        assertEquals(1L, first.getRequestId());
        assertEquals(2L, second.getRequestId());
        assertEquals(2L, reviews.getLatestRequest(21).getRequestId());
        assertEquals(List.of(1L), reviews.getRequestsByReviewer(2).stream().map(ReviewRequest::getRequestId).toList());

        second.setState(RequestState.IN_REVIEW);
        reviews.save(second);
        assertEquals(RequestState.IN_REVIEW, reviews.getById(2L).getState());
    }

    @Test
    void 과제_답변_평가_검토_판정을_요청과_회차로_찾는다() {
        Challenge c1 = reviews.saveChallenge(new Challenge(null, 31, ChallengeKind.TEACH_BACK, "p", "r"));
        Challenge c2 = reviews.saveChallenge(new Challenge(null, 31, ChallengeKind.WHAT_IF, "p", "r"));
        assertEquals(List.of(c1.getChallengeId(), c2.getChallengeId()),
                reviews.getChallenges(31).stream().map(Challenge::getChallengeId).toList());

        ChallengeResponse response = reviews.saveResponse(new ChallengeResponse(null, c1.getChallengeId(), "답변", null, null));
        assertEquals("답변", reviews.getResponse(c1.getChallengeId()).getAnswer());
        assertNull(reviews.getResponse(c2.getChallengeId()));
        reviews.saveEvaluation(new Evaluation(response.getResponseId(), 2, "좋아요", false));
        assertEquals(2, reviews.getEvaluation(response.getResponseId()).getScore());

        Review review = reviews.saveReview(new Review(null, 31, ReviewState.IN_PROGRESS, null, null));
        assertEquals("", reviews.getReview(31).getMemo());
        reviews.saveCheck(new ReviewCheck(review.getReviewId(), 2, true));
        reviews.saveCheck(new ReviewCheck(review.getReviewId(), 1, false));
        assertEquals(List.of(1L, 2L), reviews.getChecks(review.getReviewId()).stream().map(ReviewCheck::getItemId).toList());
        assertNull(reviews.getFeedback(review.getReviewId()));
        reviews.saveFeedback(new Feedback(review.getReviewId(), "s", "c", ReviewDecision.REVISION_REQUIRED));
        reviews.saveFeedbackItem(new FeedbackItem(null, review.getReviewId(), "3장", "보완"));
        assertEquals(ReviewDecision.REVISION_REQUIRED, reviews.getFeedback(review.getReviewId()).getDecision());
        assertEquals(1, reviews.getFeedbackItems(review.getReviewId()).size());
    }

    @Test
    void 사용자와_멤버_대응도_메모리_저장에서_동작한다() {
        StubPersistence store = new StubPersistence(List.of(new UserMapping(), new WorkMemberMapping()));
        have.persistence.auth.UserRepository users = new have.persistence.auth.UserRepository(store);
        users.save(new User(1, "김하늘", "haneul@have.test", "hash"));
        users.saveMember(new WorkMember(12, 1, MemberRole.AUTHOR));
        users.saveMember(new WorkMember(12, 2, MemberRole.REVIEWER));
        assertEquals(2, users.getMembers(12, (MemberRole) null).size());
        assertEquals(1, users.deleteMembers(12, MemberRole.REVIEWER));
        assertEquals(List.of(new WorkMember(12, 1, MemberRole.AUTHOR)), users.getMembers(12, 1));
    }

    /** db/schema/*.sql에서 테이블 → 열 이름 */
    private static Map<String, Set<String>> getSchemaColumns() throws IOException {
        Map<String, Set<String>> tables = new LinkedHashMap<>();
        for (String file : List.of("01_user_work.sql", "03_review.sql")) {
            try (InputStream in = ReviewRepositoryTest.class.getResourceAsStream("/db/schema/" + file)) {
                String sql = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                Matcher table = Pattern.compile("CREATE TABLE IF NOT EXISTS \"?(\\w+)\"? \\((.*?)\\n\\);", Pattern.DOTALL).matcher(sql);
                while (table.find()) {
                    Set<String> columns = new LinkedHashSet<>();
                    for (String line : table.group(2).split("\n")) {
                        Matcher column = Pattern.compile("^\\s+(\\w+)\\s+\\w+").matcher(line);
                        if (column.find() && !column.group(1).equals("CONSTRAINT")) {
                            columns.add(column.group(1));
                        }
                    }
                    tables.put(table.group(1), columns);
                }
            }
        }
        return tables;
    }
}
