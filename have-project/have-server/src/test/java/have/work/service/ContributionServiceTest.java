package have.work.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;

import have.audit.AuditPayload;
import have.audit.IAuditLog;
import have.auth.AuthAction;
import have.auth.IAuthorization;
import have.common.ApiException;
import have.common.code.ActorType;
import have.common.code.AuditAction;
import have.common.code.ContributionStage;
import have.common.code.WorkStatus;
import have.persistence.StubPersistence;
import have.persistence.work.WorkMappings;
import have.persistence.work.WorkRepository;
import have.work.model.AiDisclosure;
import have.work.model.WorkVersion;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A3: 기여 기록 추가. */
class ContributionServiceTest {

    WorkRepository works;
    IAuthorization authorization;
    IAuditLog auditLog;
    ContributionService service;

    @BeforeEach
    void setUp() {
        works = new WorkRepository(new StubPersistence(WorkMappings.getAll()));
        authorization = mock(IAuthorization.class);
        auditLog = mock(IAuditLog.class);
        when(authorization.isAuthorized(1L, 12L, AuthAction.EDIT_WORK)).thenReturn(true);
        service = new ContributionService(works, authorization, auditLog);
    }

    long saveVersion(WorkStatus status, boolean noAiUsed) {
        long versionId = works.saveVersion(new WorkVersion(null, 12L, 2, "a".repeat(64), "w12/v2/a.pdf", status, null, Instant.now(), 1)).getVersionId();
        works.saveDisclosure(new AiDisclosure(versionId, noAiUsed ? "" : "초안", noAiUsed), List.of());
        return versionId;
    }

    @Test
    void 기여_기록을_더하고_이력을_남긴다() {
        long versionId = saveVersion(WorkStatus.SUBMITTED, false);

        ContributionDetail first = service.addContribution(1L, versionId, new ContributionRequest("DRAFT", "AI", " 목차와 1차 초안을 생성했어요. "));
        ContributionDetail second = service.addContribution(1L, versionId, new ContributionRequest("REVISION", "HUMAN", "직접 고쳤어요."));

        assertEquals(1, first.getRecordId());
        assertEquals(ContributionStage.DRAFT, first.getStage());
        assertEquals(ActorType.AI, first.getActorType());
        assertEquals("목차와 1차 초안을 생성했어요.", first.getNote());
        assertEquals(2, second.getRecordId());
        assertEquals(2, works.getContributions(versionId).size());
        verify(auditLog, times(2)).record(eq(12L), eq(1L), eq(AuditAction.ADD_CONTRIBUTION), any(AuditPayload.class));
    }

    @Test
    void AI_미사용_버전의_수행_주체는_사람만이다() {
        long versionId = saveVersion(WorkStatus.SUBMITTED, true);
        ApiException e = assertThrows(ApiException.class, () -> service.addContribution(1L, versionId, new ContributionRequest("DRAFT", "MIXED", "초안")));
        assertEquals("AI를 사용하지 않았다면 기여 기록 1의 수행 주체는 ‘사람’이어야 해요.", e.getMessage());
        assertEquals(1, service.addContribution(1L, versionId, new ContributionRequest("DRAFT", "HUMAN", "초안")).getRecordId());
    }

    @Test
    void 값이_빠지거나_코드가_틀리면_400이다() {
        long versionId = saveVersion(WorkStatus.SUBMITTED, false);
        assertEquals("기여 기록 1의 단계·수행 주체·내용을 모두 입력해 주세요.",
                assertThrows(ApiException.class, () -> service.addContribution(1L, versionId, new ContributionRequest("WRITE", "AI", "초안"))).getMessage());
        assertThrows(ApiException.class, () -> service.addContribution(1L, versionId, new ContributionRequest("DRAFT", "AI", " ")));
        assertThrows(ApiException.class, () -> service.addContribution(1L, versionId, null));
        verify(auditLog, never()).record(any(Long.class), any(Long.class), any(AuditAction.class), any(AuditPayload.class));
    }

    @Test
    void 승인된_버전은_409_작성자가_아니면_403_없는_버전은_404다() {
        long approved = saveVersion(WorkStatus.APPROVED, false);
        ContributionRequest request = new ContributionRequest("DRAFT", "AI", "초안");
        assertEquals(409, assertThrows(ApiException.class, () -> service.addContribution(1L, approved, request)).getStatus().value());
        assertEquals(403, assertThrows(ApiException.class, () -> service.addContribution(2L, approved, request)).getStatus().value());
        assertEquals(404, assertThrows(ApiException.class, () -> service.addContribution(1L, 999L, request)).getStatus().value());
    }
}
