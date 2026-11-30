package have.work.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
import have.persistence.work.WorkRepository;
import have.work.model.Work;
import have.work.model.WorkVersion;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 작업 서비스 (02 Work · IWorkAPI, 클래스 v3 서비스 WorkService). 작업 생성(UC01, A2)과 작업 목록 · 상세(UC09, A6). 담당 A. */
@Service
public class WorkService {

    private final WorkRepository works;
    private final VersionService versionService;
    private final IAuthorization authorization;
    private final IAuditLog auditLog;

    public WorkService(WorkRepository works, VersionService versionService, IAuthorization authorization, IAuditLog auditLog) {
        this.works = works;
        this.versionService = versionService;
        this.authorization = authorization;
        this.auditLog = auditLog;
    }

    /**
     * 작업 생성 (IWorkAPI.createWork, A2). 제목 · AI 사용 신고를 검사하고 WORK를 저장한다(신고는 버전이 생기기 전이라 ai_disclosure_draft에 초안으로).
     * 요청한 사람을 AUTHOR 멤버로 등록하고(IAuthorization.addMember) CREATE_WORK 이력을 남긴다.
     */
    @Transactional
    public WorkDetail createWork(long ownerId, WorkRequest request) {
        WorkRequest form = request == null ? new WorkRequest() : request;
        Map<String, String> errors = new LinkedHashMap<>();
        if (!TextRules.isText(form.getTitle(), 100)) {
            errors.put("title", "작업명을 1~100자로 입력해 주세요.");
        }
        DisclosureRequest disclosure = form.getAiDisclosureDraft();
        if (disclosure == null) {
            errors.put("noAiUsed", "AI 사용 여부를 선택해 주세요.");
        } else if (!isValidDisclosure(disclosure)) {
            errors.putAll(disclosure.getErrors());
        }
        if (!errors.isEmpty()) {
            throw ApiException.badRequest(errors.values().iterator().next(), errors);
        }
        Work work = works.save(new Work(null, ownerId, form.getTitle().trim(), disclosure.getJson()));
        authorization.addMember(work.getWorkId(), ownerId, MemberRole.AUTHOR);
        auditLog.record(work.getWorkId(), ownerId, AuditAction.CREATE_WORK, AuditPayload.none());
        return getDetail(work, ownerId);
    }

    /**
     * 작업 목록 (IWorkAPI.getWorks, A6). 로그인한 사용자가 구성원인 작업만, 최신 버전이 만들어진 시각의 역순으로 준다.
     * 버전이 아직 없는 작업은 맨 앞에 둔다(방금 만든 작업). 조건은 모두 선택이다.
     *
     * @param role     내가 그 역할인 작업만(AUTHOR · REVIEWER · APPROVER). null이면 모두
     * @param statuses 최신 버전의 상태, 쉼표로 여러 개. DRAFT는 버전이 없는 작업을 뜻한다. null이면 모두
     * @param keyword  제목에 들어 있는 글자(대소문자 무시). null이면 모두
     */
    @Transactional(readOnly = true)
    public List<WorkSummary> getWorks(long userId, String role, String statuses, String keyword) {
        MemberRole memberRole = null;
        if (role != null && !role.isBlank()) {
            memberRole = ContributionService.getCode(MemberRole.class, role);
            if (memberRole == null) {
                throw ApiException.badRequest("역할은 AUTHOR · REVIEWER · APPROVER 중 하나예요.", Map.of("role", "역할은 AUTHOR · REVIEWER · APPROVER 중 하나예요."));
            }
        }
        Set<WorkStatus> statusFilter = getStatuses(statuses);
        String word = keyword == null ? "" : keyword.trim().toLowerCase();

        List<WorkSummary> rows = new ArrayList<>();
        Map<Long, WorkVersion> latestByWork = new LinkedHashMap<>();
        for (Work work : works.getWorks(authorization.getWorkIds(userId, memberRole))) {
            List<WorkVersion> versions = works.getVersions(work.getWorkId());
            WorkVersion latest = versions.isEmpty() ? null : versions.get(versions.size() - 1);
            WorkStatus status = latest == null ? WorkStatus.DRAFT : latest.getStatus();
            if ((statusFilter != null && !statusFilter.contains(status)) || !work.getTitle().toLowerCase().contains(word)) {
                continue;
            }
            List<VersionSummary> summaries = new ArrayList<>();
            for (WorkVersion v : versions) {
                summaries.add(new VersionSummary(v.getVersionId(), v.getVersionNo(), v.getStatus(), null));
            }
            VersionSummary latestSummary = latest == null ? null
                    : new VersionSummary(latest.getVersionId(), latest.getVersionNo(), latest.getStatus(), latest.getCreatedAt());
            latestByWork.put(work.getWorkId(), latest);
            rows.add(new WorkSummary(work.getWorkId(), work.getTitle(), getOwner(work), getRoles(work.getWorkId(), userId),
                    latestSummary, summaries));
        }
        rows.sort(Comparator.comparing((WorkSummary row) -> latestByWork.get(row.getWorkId()) != null)
                .thenComparing(row -> latestByWork.get(row.getWorkId()) == null ? null : latestByWork.get(row.getWorkId()).getCreatedAt(),
                        Comparator.nullsFirst(Comparator.reverseOrder()))
                .thenComparing(WorkSummary::getWorkId, Comparator.reverseOrder()));
        return rows;
    }

    /** 작업 상세 (IWorkAPI.getWork, A6). 구성원만(아니면 403). 02의 데이터만 준다. 신고 초안은 버전이 생기기 전에만 싣는다 */
    @Transactional(readOnly = true)
    public WorkDetail getWork(long userId, long workId) {
        Work work = works.getWork(workId);
        if (work == null) {
            throw ApiException.notFound("작업을 찾을 수 없어요.");
        }
        if (!authorization.isAuthorized(userId, workId, AuthAction.VIEW)) {
            throw ApiException.forbidden("이 작업의 구성원만 볼 수 있어요.");
        }
        return getDetail(work, userId);
    }

    /** AI 사용 신고가 올바른가 (클래스 v3 WorkService.isValidDisclosure). 칸별 문장은 DisclosureRequest.getErrors */
    static boolean isValidDisclosure(DisclosureRequest disclosure) {
        return disclosure.getErrors().isEmpty();
    }

    private WorkDetail getDetail(Work work, long userId) {
        List<VersionDetail> versions = new ArrayList<>();
        for (WorkVersion version : works.getVersions(work.getWorkId())) {
            versions.add(versionService.getVersionDetail(version.getVersionId()));
        }
        return new WorkDetail(work.getWorkId(), work.getTitle(), getOwner(work), getRoles(work.getWorkId(), userId),
                getMember(work.getWorkId(), MemberRole.REVIEWER), getMember(work.getWorkId(), MemberRole.APPROVER),
                versions.isEmpty() ? getDraft(work) : null, versions);
    }

    /** 작성자. 이름은 01의 AUTHOR 멤버에서 찾는다(02에는 사용자 이름이 없음) */
    private UserRef getOwner(Work work) {
        for (User user : authorization.getMembers(work.getWorkId(), MemberRole.AUTHOR)) {
            if (user.getUserId() == work.getOwnerId()) {
                return new UserRef(user.getUserId(), user.getName());
            }
        }
        return new UserRef(work.getOwnerId(), null);
    }

    private UserRef getMember(long workId, MemberRole role) {
        List<User> members = authorization.getMembers(workId, role);
        return members.isEmpty() ? null : new UserRef(members.get(0).getUserId(), members.get(0).getName());
    }

    /** 나의 역할, AUTHOR · REVIEWER · APPROVER 순 */
    private List<MemberRole> getRoles(long workId, long userId) {
        Set<MemberRole> roles = authorization.getMemberRole(workId, userId);
        List<MemberRole> sorted = new ArrayList<>(roles == null ? Set.of() : roles);
        sorted.sort(Comparator.naturalOrder());
        return sorted;
    }

    private static DisclosureDetail getDraft(Work work) {
        DisclosureRequest draft = DisclosureRequest.getFromJson(work.getAiDisclosureDraft());
        if (draft == null) {
            return null;
        }
        List<ToolDetail> tools = new ArrayList<>();
        int seq = 1;
        for (ToolRequest tool : draft.getTools()) {
            tools.add(new ToolDetail(seq++, tool.getToolName(), tool.getModelName(), tool.getUsageMethod(), tool.getContribution()));
        }
        return new DisclosureDetail(Boolean.TRUE.equals(draft.getNoAiUsed()), TextRules.getTrimmed(draft.getUsageScope()), tools);
    }

    private static Set<WorkStatus> getStatuses(String statuses) {
        if (statuses == null || statuses.isBlank()) {
            return null;
        }
        Set<WorkStatus> set = EnumSet.noneOf(WorkStatus.class);
        for (String name : statuses.split(",")) {
            WorkStatus status = ContributionService.getCode(WorkStatus.class, name);
            if (status == null) {
                throw ApiException.badRequest("상태 조건을 확인해 주세요.", Map.of("status", "상태 조건을 확인해 주세요."));
            }
            set.add(status);
        }
        return set;
    }
}
