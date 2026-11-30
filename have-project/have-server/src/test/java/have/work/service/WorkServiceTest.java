package have.work.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import have.audit.AuditPayload;
import have.audit.IAuditLog;
import have.auth.AuthAction;
import have.auth.IAuthorization;
import have.auth.User;
import have.common.ApiException;
import have.common.code.AuditAction;
import have.common.code.MemberRole;
import have.common.code.WorkStatus;
import have.persistence.StubPersistence;
import have.persistence.work.WorkMappings;
import have.persistence.work.WorkRepository;
import have.work.model.Work;
import have.work.model.WorkVersion;
import have.work.status.WorkStatusSubject;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A2 · A6: 작업 생성, 작업 목록 · 상세. IAuthorization · IAuditLog는 Mockito로 대신한다. */
class WorkServiceTest {

    static final User AUTHOR = new User(1L, "김하늘", "author@have.test", "x");
    static final User REVIEWER = new User(2L, "김지은", "reviewer@have.test", "x");
    static final User APPROVER = new User(4L, "박서연", "approver@have.test", "x");

    WorkRepository works;
    IAuthorization authorization;
    IAuditLog auditLog;
    WorkService service;

    @BeforeEach
    void setUp() {
        works = new WorkRepository(new StubPersistence(WorkMappings.getAll()));
        authorization = mock(IAuthorization.class);
        auditLog = mock(IAuditLog.class);
        VersionService versionService = new VersionService(works, new MemoryFileStore(), mock(WorkStatusSubject.class),
                mock(RevisionService.class), authorization);
        service = new WorkService(works, versionService, authorization, auditLog);
    }

    static WorkRequest getRequest(String title) {
        return new WorkRequest(title, new DisclosureRequest(false, " 초안 작성에 사용 ",
                List.of(new ToolRequest(" ChatGPT ", "", "초안 작성, 자료 조사·요약", null))));
    }

    long saveWork(long ownerId, String title) {
        return works.save(new Work(null, ownerId, title, null)).getWorkId();
    }

    void saveVersion(long workId, int versionNo, WorkStatus status, String createdAt) {
        works.saveVersion(new WorkVersion(null, workId, versionNo, "a".repeat(64), "w" + workId + "/v" + versionNo + "/a.pdf", status, null,
                Instant.parse(createdAt), 0));
    }

    @Test
    void 작업을_만들면_작성자를_등록하고_이력을_남긴다() {
        when(authorization.getMembers(any(Long.class), any())).thenReturn(List.of());
        when(authorization.getMembers(1L, MemberRole.AUTHOR)).thenReturn(List.of(AUTHOR));
        when(authorization.getMemberRole(1L, 1L)).thenReturn(Set.of(MemberRole.AUTHOR));

        WorkDetail detail = service.createWork(1L, getRequest(" HAVE 설계 보고서 "));

        assertEquals(1L, detail.getWorkId());
        assertEquals("HAVE 설계 보고서", detail.getTitle());
        assertEquals("김하늘", detail.getOwner().getName());
        assertEquals(List.of(MemberRole.AUTHOR), detail.getMyRoles());
        assertNull(detail.getReviewer());
        assertNull(detail.getApprover());
        assertTrue(detail.getVersions().isEmpty());
        assertEquals("초안 작성에 사용", detail.getAiDisclosureDraft().getUsageScope());
        assertEquals("ChatGPT", detail.getAiDisclosureDraft().getTools().get(0).getModelName());
        assertTrue(works.getWork(1L).getAiDisclosureDraft().contains("\"toolName\":\"ChatGPT\""));
        verify(authorization).addMember(1L, 1L, MemberRole.AUTHOR);
        verify(auditLog).record(any(Long.class), any(Long.class), any(AuditAction.class), any(AuditPayload.class));
    }

    @Test
    void 제목과_AI_신고가_올바르지_않으면_400이고_저장하지_않는다() {
        ApiException e = assertThrows(ApiException.class, () -> service.createWork(1L, new WorkRequest(" ", null)));
        assertEquals("작업명을 1~100자로 입력해 주세요.", e.getMessage());
        assertEquals(Set.of("title", "noAiUsed"), e.getFields().keySet());

        ApiException e2 = assertThrows(ApiException.class,
                () -> service.createWork(1L, new WorkRequest("보고서", new DisclosureRequest(false, "", List.of()))));
        assertEquals(Set.of("usageScope", "tools"), e2.getFields().keySet());
        assertEquals("AI 사용 범위를 5,000자 이내로 입력해 주세요.", e2.getMessage());

        assertThrows(ApiException.class, () -> service.createWork(1L, new WorkRequest("가".repeat(101), getRequest("x").getAiDisclosureDraft())));
        assertNull(works.getWork(1L));
        verify(auditLog, never()).record(any(Long.class), any(Long.class), any(AuditAction.class), any(AuditPayload.class));
    }

    @Test
    void AI_미사용_신고는_범위와_도구를_비운다() {
        when(authorization.getMemberRole(1L, 1L)).thenReturn(Set.of(MemberRole.AUTHOR));
        WorkDetail detail = service.createWork(1L, new WorkRequest("보고서", new DisclosureRequest(true, "무시", List.of(new ToolRequest("x", "", "", "")))));
        assertTrue(detail.getAiDisclosureDraft().isNoAiUsed());
        assertEquals("", detail.getAiDisclosureDraft().getUsageScope());
        assertTrue(detail.getAiDisclosureDraft().getTools().isEmpty());
    }

    @Test
    void 작업_목록은_구성원인_작업만_최신_버전_시각의_역순이다() {
        long a = saveWork(1L, "가 보고서");
        long b = saveWork(1L, "나 보고서");
        long c = saveWork(1L, "다 보고서");
        saveWork(9L, "남의 작업");
        saveVersion(a, 1, WorkStatus.APPROVED, "2026-11-29T00:00:00Z");
        saveVersion(a, 2, WorkStatus.REVIEW_PENDING, "2026-11-30T02:00:00Z");
        saveVersion(b, 1, WorkStatus.SUBMITTED, "2026-11-30T01:00:00Z");
        when(authorization.getWorkIds(1L, null)).thenReturn(List.of(a, b, c));
        when(authorization.getMemberRole(any(Long.class), any(Long.class))).thenReturn(Set.of(MemberRole.AUTHOR));

        List<WorkSummary> rows = service.getWorks(1L, null, null, null);

        assertEquals(List.of(c, a, b), rows.stream().map(WorkSummary::getWorkId).toList());
        assertNull(rows.get(0).getLatestVersion());
        assertTrue(rows.get(0).getVersions().isEmpty());
        assertEquals(2, rows.get(1).getLatestVersion().getVersionNo());
        assertEquals(Instant.parse("2026-11-30T02:00:00Z"), rows.get(1).getLatestVersion().getCreatedAt());
        assertEquals(List.of(1, 2), rows.get(1).getVersions().stream().map(VersionSummary::getVersionNo).toList());
        assertNull(rows.get(1).getVersions().get(0).getCreatedAt());
    }

    @Test
    void 역할_상태_검색어로_거른다() {
        long a = saveWork(1L, "HAVE 설계 보고서");
        long b = saveWork(1L, "실험 노트");
        saveVersion(a, 1, WorkStatus.APPROVAL_PENDING, "2026-11-30T01:00:00Z");
        saveVersion(b, 1, WorkStatus.IN_REVIEW, "2026-11-30T02:00:00Z");
        when(authorization.getWorkIds(4L, MemberRole.APPROVER)).thenReturn(List.of(a, b));

        assertEquals(List.of(a), service.getWorks(4L, "APPROVER", "APPROVAL_PENDING", null).stream().map(WorkSummary::getWorkId).toList());
        assertEquals(List.of(b, a), service.getWorks(4L, "APPROVER", "IN_REVIEW,APPROVAL_PENDING", "").stream().map(WorkSummary::getWorkId).toList());
        assertEquals(List.of(a), service.getWorks(4L, "APPROVER", null, "have").stream().map(WorkSummary::getWorkId).toList());
        assertEquals(400, assertThrows(ApiException.class, () -> service.getWorks(4L, "OWNER", null, null)).getStatus().value());
        assertEquals(400, assertThrows(ApiException.class, () -> service.getWorks(4L, null, "DONE", null)).getStatus().value());
    }

    @Test
    void 작업_상세는_검토자와_최종_승인자와_버전을_싣는다() {
        long a = saveWork(1L, "HAVE 설계 보고서");
        saveVersion(a, 2, WorkStatus.SUBMITTED, "2026-11-30T02:00:00Z");
        saveVersion(a, 1, WorkStatus.APPROVED, "2026-11-30T01:00:00Z");
        when(authorization.isAuthorized(2L, a, AuthAction.VIEW)).thenReturn(true);
        when(authorization.getMemberRole(a, 2L)).thenReturn(Set.of(MemberRole.REVIEWER));
        when(authorization.getMembers(a, MemberRole.AUTHOR)).thenReturn(List.of(AUTHOR));
        when(authorization.getMembers(a, MemberRole.REVIEWER)).thenReturn(List.of(REVIEWER));
        when(authorization.getMembers(a, MemberRole.APPROVER)).thenReturn(List.of(APPROVER));

        WorkDetail detail = service.getWork(2L, a);

        assertEquals(List.of(MemberRole.REVIEWER), detail.getMyRoles());
        assertEquals("김지은", detail.getReviewer().getName());
        assertEquals(4L, detail.getApprover().getUserId());
        assertEquals("김하늘", detail.getOwner().getName());
        assertEquals(List.of(1, 2), detail.getVersions().stream().map(VersionDetail::getVersionNo).toList());
        assertEquals("a.pdf", detail.getVersions().get(0).getFileName());
        assertNull(detail.getAiDisclosureDraft());
    }

    @Test
    void 구성원이_아니면_403_없는_작업은_404다() {
        long a = saveWork(1L, "보고서");
        assertEquals(403, assertThrows(ApiException.class, () -> service.getWork(9L, a)).getStatus().value());
        assertEquals(404, assertThrows(ApiException.class, () -> service.getWork(9L, 999L)).getStatus().value());
    }
}
