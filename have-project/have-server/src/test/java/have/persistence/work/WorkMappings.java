package have.persistence.work;

import java.util.List;

import have.persistence.TableMapping;

/** 테스트에서 new StubPersistence(WorkMappings.getAll())로 02의 테이블 10개를 쓰기 위한 목록 */
public final class WorkMappings {

    private WorkMappings() {
    }

    public static List<TableMapping<?>> getAll() {
        return List.of(new WorkMapping(), new WorkVersionMapping(), new AiDisclosureMapping(), new AiToolUsageMapping(),
                new ContributionMapping(), new EvidenceItemMapping(), new VersionEvidenceMapping(), new RevisionMapping(),
                new RevisionDraftFileMapping(), new FeedbackResponseMapping());
    }
}
