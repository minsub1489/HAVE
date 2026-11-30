package have.persistence.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import have.common.code.ActorType;
import have.common.code.ContributionStage;
import have.common.code.EvidenceType;
import have.common.code.RevisionState;
import have.common.code.WorkStatus;
import have.persistence.StubPersistence;
import have.persistence.TableMapping;
import have.work.model.AiDisclosure;
import have.work.model.AiToolUsage;
import have.work.model.Contribution;
import have.work.model.EvidenceItem;
import have.work.model.FeedbackResponse;
import have.work.model.Revision;
import have.work.model.RevisionDraftFile;
import have.work.model.Work;
import have.work.model.WorkVersion;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A10: 02의 엔티티 10개 · 저장 대응 · WorkRepository · RevisionRepository를 StubPersistence로 확인한다. */
class WorkRepositoryTest {

    static final Instant AT = Instant.parse("2026-11-30T05:12:44Z");

    static List<TableMapping<?>> getMappings() {
        return List.of(new WorkMapping(), new WorkVersionMapping(), new AiDisclosureMapping(), new AiToolUsageMapping(),
                new ContributionMapping(), new EvidenceItemMapping(), new VersionEvidenceMapping(), new RevisionMapping(),
                new RevisionDraftFileMapping(), new FeedbackResponseMapping());
    }

    StubPersistence persistence;
    WorkRepository works;
    RevisionRepository revisions;

    @BeforeEach
    void setUp() {
        persistence = new StubPersistence(getMappings());
        works = new WorkRepository(persistence);
        revisions = new RevisionRepository(persistence);
    }

    WorkVersion saveVersion(long workId, int versionNo, WorkStatus status) {
        return works.saveVersion(new WorkVersion(null, workId, versionNo, "a".repeat(64), "w" + workId + "/v" + versionNo + "/a.pdf",
                status, null, AT.plusSeconds(versionNo), 0));
    }

    @Test
    void 작업을_저장하면_번호가_붙고_다시_읽힌다() {
        Work saved = works.save(new Work(null, 1L, "HAVE 설계 보고서", "{\"noAiUsed\":true,\"usageScope\":\"\",\"tools\":[]}"));

        assertNotNull(saved.getWorkId());
        Work read = works.getWork(saved.getWorkId());
        assertEquals("HAVE 설계 보고서", read.getTitle());
        assertEquals(1L, read.getOwnerId());
        assertTrue(read.getAiDisclosureDraft().contains("noAiUsed"));
        assertNull(works.getWork(999L));
    }

    @Test
    void 버전은_번호_순으로_읽고_최신_버전을_찾는다() {
        long workId = works.save(new Work(null, 1L, "보고서", null)).getWorkId();
        saveVersion(workId, 2, WorkStatus.SUBMITTED);
        WorkVersion first = saveVersion(workId, 1, WorkStatus.APPROVED);

        assertEquals(List.of(1, 2), works.getVersions(workId).stream().map(WorkVersion::getVersionNo).toList());
        assertEquals(2, works.getLatestVersion(workId).getVersionNo());
        assertEquals(WorkStatus.APPROVED, works.getVersion(first.getVersionId()).getStatus());
        assertNull(works.getLatestVersion(999L));
    }

    @Test
    void 버전_상태와_잠금_번호를_고쳐_저장한다() {
        WorkVersion version = saveVersion(1L, 1, WorkStatus.DRAFT);
        version.setStatus(WorkStatus.SUBMITTED);
        version.setRevision(1);
        works.saveVersion(version);

        WorkVersion read = works.getVersion(version.getVersionId());
        assertEquals(WorkStatus.SUBMITTED, read.getStatus());
        assertEquals(1, read.getRevision());
        assertEquals(AT.plusSeconds(1), read.getCreatedAt());
    }

    @Test
    void 버전을_지우면_읽히지_않는다() {
        WorkVersion version = saveVersion(1L, 1, WorkStatus.DRAFT);
        works.deleteVersion(version.getVersionId());
        assertNull(works.getVersion(version.getVersionId()));
    }

    @Test
    void AI_신고와_도구를_함께_저장하고_순번_순으로_읽는다() {
        long versionId = saveVersion(1L, 1, WorkStatus.DRAFT).getVersionId();
        works.saveDisclosure(new AiDisclosure(versionId, "초안 작성에 사용", false), List.of(
                new AiToolUsage(versionId, 2, "Claude", "Claude", "교정·번역", ""),
                new AiToolUsage(versionId, 1, "ChatGPT", "ChatGPT", "초안 작성, 자료 조사·요약", "")));

        AiDisclosure disclosure = works.getDisclosure(versionId);
        assertFalse(disclosure.isNoAiUsed());
        assertEquals("초안 작성에 사용", disclosure.getUsageScope());
        assertEquals(List.of("ChatGPT", "Claude"), works.getTools(versionId).stream().map(AiToolUsage::getToolName).toList());
        assertNull(works.getDisclosure(999L));
    }

    @Test
    void 기여_기록은_버전_안에서_번호가_이어진다() {
        long versionId = saveVersion(1L, 1, WorkStatus.SUBMITTED).getVersionId();
        assertEquals(1, works.getNextRecordId(versionId));
        works.saveContribution(new Contribution(versionId, 1, ContributionStage.DRAFT, ActorType.AI, "초안", AT));
        works.saveContribution(new Contribution(versionId, 2, ContributionStage.REVISION, ActorType.HUMAN, "수정", AT));

        assertEquals(3, works.getNextRecordId(versionId));
        List<Contribution> rows = works.getContributions(versionId);
        assertEquals(ActorType.AI, rows.get(0).getActorType());
        assertEquals(ContributionStage.REVISION, rows.get(1).getStage());
    }

    @Test
    void 근거자료는_연결된_버전에서만_읽힌다() {
        long v1 = saveVersion(1L, 1, WorkStatus.SUBMITTED).getVersionId();
        long v2 = saveVersion(1L, 2, WorkStatus.SUBMITTED).getVersionId();
        EvidenceItem web = works.saveEvidence(v1, new EvidenceItem(null, EvidenceType.WEB_SOURCE, "공식 문서", "https://developer.chrome.com", null));
        works.saveEvidence(v1, new EvidenceItem(null, EvidenceType.SUPPORT_FILE, "실험 결과", "w1/v1/evidence/x/표.pdf", "b".repeat(64)));
        works.saveEvidenceLink(v2, web.getEvidenceId());

        assertEquals(2, works.getEvidences(v1).size());
        assertEquals(List.of("공식 문서"), works.getEvidences(v2).stream().map(EvidenceItem::getTitle).toList());
        assertEquals(EvidenceType.SUPPORT_FILE, works.getEvidences(v1).get(1).getType());
    }

    @Test
    void 작업_목록은_있는_ID만_돌려준다() {
        long a = works.save(new Work(null, 1L, "가", null)).getWorkId();
        long b = works.save(new Work(null, 2L, "나", null)).getWorkId();
        assertEquals(List.of("가", "나"), works.getWorks(List.of(a, 999L, b)).stream().map(Work::getTitle).toList());
    }

    @Test
    void 수정_회차를_저장하고_근거로_찾는다() {
        Revision saved = revisions.save(new Revision(null, 31L, null, null, RevisionState.OPEN, LocalDate.of(2026, 12, 2), "", ""));
        revisions.save(new Revision(null, null, 41L, null, RevisionState.OPEN, null, "", ""));

        assertNotNull(saved.getRevisionId());
        assertEquals(LocalDate.of(2026, 12, 2), revisions.getByReview(31L).getDueDate());
        assertNull(revisions.getByCase(41L).getReviewId());
        assertNull(revisions.getByReview(999L));

        saved.setState(RevisionState.SUBMITTED);
        saved.setSubmittedVersionId(22L);
        saved.setChangeNote("출처 보완");
        revisions.save(saved);
        Revision read = revisions.getBySubmittedVersion(22L);
        assertEquals(RevisionState.SUBMITTED, read.getState());
        assertEquals("출처 보완", read.getChangeNote());
    }

    @Test
    void 초안_파일과_보완_답변을_저장한다() {
        revisions.saveDraftFile(new RevisionDraftFile(5L, 2, "w1/r5/2/b.pdf"));
        revisions.saveDraftFile(new RevisionDraftFile(5L, 1, "w1/r5/1/a.pdf"));
        revisions.saveFeedbackResponse(new FeedbackResponse(9L, true, "출처를 더했어요.", AT));

        assertEquals(List.of(1, 2), revisions.getDraftFiles(5L).stream().map(RevisionDraftFile::getFileSeq).toList());
        assertTrue(revisions.getFeedbackResponse(9L).isApplied());
        assertNull(revisions.getFeedbackResponse(10L));
    }

    @Test
    void 대응은_계약의_값_형식으로_행을_만든다() {
        Map<String, Object> row = new WorkVersionMapping().getColumns(
                new WorkVersion(21L, 12L, 1, "a".repeat(64), "w12/v1/a.pdf", WorkStatus.SUBMITTED, null, AT, 1));
        assertEquals(Long.class, row.get("version_id").getClass());
        assertEquals(Integer.class, row.get("version_no").getClass());
        assertEquals("SUBMITTED", row.get("status"));
        assertEquals(Instant.class, row.get("created_at").getClass());
        assertTrue(row.containsKey("change_reason"));
        assertEquals(java.util.Set.of("ai_disclosure_draft"), new WorkMapping().getJsonColumns());
    }
}
