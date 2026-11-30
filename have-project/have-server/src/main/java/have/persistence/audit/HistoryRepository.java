package have.persistence.audit;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import have.audit.AuditEvent;
import have.persistence.IPersistence;
import have.persistence.Repository;

/** 감사 이벤트 추가와 작업별 조회를 담당한다. */
@org.springframework.stereotype.Repository
public class HistoryRepository extends Repository<AuditEvent> {

    private static final Comparator<AuditEvent> EVENT_ID_ORDER = Comparator.comparingLong(AuditEvent::getEventId);

    public HistoryRepository(IPersistence persistence) {
        super(persistence, AuditEvent.class);
    }

    @Override
    public AuditEvent save(AuditEvent event) {
        if (event.getEventId() != null) {
            throw new IllegalArgumentException("감사 이벤트는 새 행으로만 추가할 수 있습니다.");
        }
        return super.save(event);
    }

    /** 해시 체인 순서인 이벤트 ID 오름차순으로 돌려준다. */
    public List<AuditEvent> getByWork(long workId) {
        return getByCondition(Map.of("work_id", workId)).stream()
                .sorted(EVENT_ID_ORDER)
                .toList();
    }

    public AuditEvent getLatestByWork(long workId) {
        return getByCondition(Map.of("work_id", workId)).stream().max(EVENT_ID_ORDER).orElse(null);
    }
}
