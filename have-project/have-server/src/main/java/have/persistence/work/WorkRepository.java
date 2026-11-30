package have.persistence.work;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import have.persistence.IPersistence;
import have.persistence.Repository;
import have.work.model.AiDisclosure;
import have.work.model.AiToolUsage;
import have.work.model.Contribution;
import have.work.model.EvidenceItem;
import have.work.model.VersionEvidence;
import have.work.model.Work;
import have.work.model.WorkVersion;

import org.springframework.stereotype.Component;

/**
 * 02 Work용 저장 계약 (브리지 패턴의 RefinedAbstraction, 클래스 v3 ⑯). 항목 A10.
 * 작업 · 버전 · AI 신고 사본 · 기여 기록 · 근거자료를 다룬다. 수정 회차는 RevisionRepository가 다룬다.
 * 순서가 있는 목록은 여기서 정렬한다(저장 구현은 순서를 보장하지 않음, 가이드라인 5.5).
 */
@Component
public class WorkRepository extends Repository<Work> {

    public WorkRepository(IPersistence impl) {
        super(impl, Work.class);
    }

    /** 작업 하나. 없으면 null */
    public Work getWork(long workId) {
        return getById(workId);
    }

    /**
     * 주어진 ID의 작업들. 없는 ID는 건너뛴다.
     * 설계서의 getByMember(userId, filter)는 WORK_MEMBER(01)를 읽어야 하므로,
     * 구성원 확인은 서비스가 IAuthorization.getWorkIds로 하고 여기서는 ID로만 찾는다.
     */
    public List<Work> getWorks(Collection<Long> workIds) {
        List<Work> works = new ArrayList<>();
        for (Long workId : workIds) {
            Work work = getById(workId);
            if (work != null) {
                works.add(work);
            }
        }
        return works;
    }

    /** 버전 하나. 없으면 null */
    public WorkVersion getVersion(long versionId) {
        return impl.getById(WorkVersion.class, versionId);
    }

    /** 작업의 모든 버전, 버전 번호 순 */
    public List<WorkVersion> getVersions(long workId) {
        List<WorkVersion> versions = new ArrayList<>(impl.getByCondition(WorkVersion.class, Map.of("work_id", workId)));
        versions.sort(Comparator.comparingInt(WorkVersion::getVersionNo));
        return versions;
    }

    /** 작업의 최신 버전(번호가 가장 큰 것). 버전이 없으면 null */
    public WorkVersion getLatestVersion(long workId) {
        List<WorkVersion> versions = getVersions(workId);
        return versions.isEmpty() ? null : versions.get(versions.size() - 1);
    }

    public WorkVersion saveVersion(WorkVersion version) {
        return impl.save(version);
    }

    /** 파일 저장이 끝난 뒤 버전 저장이 실패했을 때처럼, 아직 다른 행이 가리키지 않는 버전을 지운다 */
    public void deleteVersion(long versionId) {
        impl.delete(WorkVersion.class, Map.of("version_id", versionId));
    }

    /** 버전에 고정한 AI 사용 신고. 없으면 null */
    public AiDisclosure getDisclosure(long versionId) {
        return impl.getById(AiDisclosure.class, versionId);
    }

    /** 버전의 AI 도구 목록, 순번 순 */
    public List<AiToolUsage> getTools(long versionId) {
        List<AiToolUsage> tools = new ArrayList<>(impl.getByCondition(AiToolUsage.class, Map.of("version_id", versionId)));
        tools.sort(Comparator.comparingInt(AiToolUsage::getToolSeq));
        return tools;
    }

    /** AI 신고 사본과 도구 목록을 함께 저장한다 */
    public void saveDisclosure(AiDisclosure disclosure, List<AiToolUsage> tools) {
        impl.save(disclosure);
        for (AiToolUsage tool : tools) {
            impl.save(tool);
        }
    }

    /** 버전의 기여 기록, 기록 번호 순 */
    public List<Contribution> getContributions(long versionId) {
        List<Contribution> rows = new ArrayList<>(impl.getByCondition(Contribution.class, Map.of("version_id", versionId)));
        rows.sort(Comparator.comparingInt(Contribution::getRecordId));
        return rows;
    }

    /** 버전에 새로 붙일 기여 기록 번호(1부터) */
    public int getNextRecordId(long versionId) {
        int max = 0;
        for (Contribution row : impl.getByCondition(Contribution.class, Map.of("version_id", versionId))) {
            max = Math.max(max, row.getRecordId());
        }
        return max + 1;
    }

    public Contribution saveContribution(Contribution contribution) {
        return impl.save(contribution);
    }

    /** 버전에 이어진 근거자료, 근거 ID 순 */
    public List<EvidenceItem> getEvidences(long versionId) {
        List<EvidenceItem> items = new ArrayList<>();
        for (VersionEvidence link : impl.getByCondition(VersionEvidence.class, Map.of("version_id", versionId))) {
            EvidenceItem item = impl.getById(EvidenceItem.class, link.getEvidenceId());
            if (item != null) {
                items.add(item);
            }
        }
        items.sort(Comparator.comparingLong(EvidenceItem::getEvidenceId));
        return items;
    }

    /** 근거자료를 저장하고 버전에 잇는다. 번호가 붙은 근거자료를 돌려준다 */
    public EvidenceItem saveEvidence(long versionId, EvidenceItem item) {
        EvidenceItem saved = impl.save(item);
        impl.save(new VersionEvidence(versionId, saved.getEvidenceId()));
        return saved;
    }

    /** 이미 있는 근거자료를 다른 버전에도 잇는다(재제출 때 직전 버전의 근거를 이어받기, A14) */
    public void saveEvidenceLink(long versionId, long evidenceId) {
        impl.save(new VersionEvidence(versionId, evidenceId));
    }
}
