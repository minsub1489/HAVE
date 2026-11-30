package have.work.service;

import java.util.Map;

import have.audit.AuditPayload;
import have.audit.IAuditLog;
import have.auth.AuthAction;
import have.auth.IAuthorization;
import have.common.ApiException;
import have.common.code.ActorType;
import have.common.code.AuditAction;
import have.common.code.ContributionStage;
import have.common.code.WorkStatus;
import have.persistence.work.WorkRepository;
import have.work.model.AiDisclosure;
import have.work.model.Contribution;
import have.work.model.WorkVersion;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 기여 기록 서비스 (02 Work · IWorkAPI, 클래스 v3 서비스 ContributionService). UC01, 담당 A, 항목 A3. */
@Service
public class ContributionService {

    private final WorkRepository works;
    private final IAuthorization authorization;
    private final IAuditLog auditLog;

    public ContributionService(WorkRepository works, IAuthorization authorization, IAuditLog auditLog) {
        this.works = works;
        this.authorization = authorization;
        this.auditLog = auditLog;
    }

    /**
     * 버전에 기여 기록 한 건을 더한다 (IWorkAPI.addContribution). 버전이 생긴 뒤에만 부를 수 있다.
     * 단계 · 수행 주체 · 내용을 검사하고, "AI 미사용"으로 신고한 버전이면 수행 주체는 사람(HUMAN)만 받는다.
     * 상태가 바뀌지 않는 일이라 ADD_CONTRIBUTION 이력은 여기서 직접 남긴다(가이드라인 5.4).
     */
    @Transactional
    public ContributionDetail addContribution(long userId, long versionId, ContributionRequest request) {
        ContributionRequest form = request == null ? new ContributionRequest() : request;
        WorkVersion version = isOwnerAndEditable(userId, versionId);
        int recordId = works.getNextRecordId(versionId);
        String rowError = "기여 기록 " + recordId + "의 단계·수행 주체·내용을 모두 입력해 주세요.";
        ContributionStage stage = getCode(ContributionStage.class, form.getStage());
        ActorType actorType = getCode(ActorType.class, form.getActorType());
        if (stage == null || actorType == null || !TextRules.isText(form.getNote(), 2000)) {
            throw ApiException.badRequest(rowError, Map.of("contribution", rowError));
        }
        AiDisclosure disclosure = works.getDisclosure(versionId);
        if (disclosure != null && disclosure.isNoAiUsed() && actorType != ActorType.HUMAN) {
            String message = "AI를 사용하지 않았다면 기여 기록 " + recordId + "의 수행 주체는 ‘사람’이어야 해요.";
            throw ApiException.badRequest(message, Map.of("actorType", message));
        }
        Contribution saved = works.saveContribution(new Contribution(versionId, recordId, stage, actorType, form.getNote().trim(),
                VersionService.getNow()));
        auditLog.record(version.getWorkId(), userId, AuditAction.ADD_CONTRIBUTION, AuditPayload.of(version.getVersionNo()));
        return getDetail(saved);
    }

    /** 응답 모양 (docs/api.md 4.5) */
    static ContributionDetail getDetail(Contribution row) {
        return new ContributionDetail(row.getRecordId(), row.getStage(), row.getActorType(), row.getNote(), row.getCreatedAt());
    }

    /** 작성자이고 기록을 더할 수 있는 버전인가(클래스 v3의 isOwnerAndEditable). 아니면 404 · 403 · 409를 던지고, 맞으면 버전을 돌려준다 */
    private WorkVersion isOwnerAndEditable(long userId, long versionId) {
        WorkVersion version = works.getVersion(versionId);
        if (version == null) {
            throw ApiException.notFound("결과물 버전을 찾을 수 없어요.");
        }
        if (!authorization.isAuthorized(userId, version.getWorkId(), AuthAction.EDIT_WORK)) {
            throw ApiException.forbidden("작성자만 기여 기록을 남길 수 있어요.");
        }
        if (version.getStatus() == WorkStatus.APPROVED) {
            throw ApiException.conflict("승인된 버전에는 기여 기록을 더할 수 없어요.");
        }
        return version;
    }

    /** 코드 값 이름 → enum. 없는 이름이면 null */
    static <E extends Enum<E>> E getCode(Class<E> type, String name) {
        if (name == null) {
            return null;
        }
        for (E value : type.getEnumConstants()) {
            if (value.name().equals(name.trim())) {
                return value;
            }
        }
        return null;
    }
}
