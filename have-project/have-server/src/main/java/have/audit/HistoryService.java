package have.audit;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import have.approval.ApprovalCaseResponse.UserRef;
import have.auth.AuthAction;
import have.auth.IAuthorization;
import have.auth.User;
import have.common.ApiException;
import have.common.HashTool;
import have.common.code.AuditAction;
import have.persistence.audit.HistoryRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** UC09 — 작업의 감사 이력을 조회하고 기록과 같은 규칙으로 해시 체인을 확인한다. */
@Service
@Transactional(readOnly = true)
public class HistoryService {

    private static final Comparator<AuditEvent> NEWEST_FIRST =
            Comparator.comparing(AuditEvent::getOccurredAt).thenComparing(AuditEvent::getEventId).reversed();
    private static final Map<String, Set<AuditAction>> FILTERS = Map.of(
            "work", Set.of(AuditAction.CREATE_WORK, AuditAction.ADD_CONTRIBUTION, AuditAction.UPLOAD_VERSION,
                    AuditAction.ASSESS_RISK, AuditAction.REQUEST_REVIEW, AuditAction.CANCEL_REQUEST,
                    AuditAction.SUBMIT_ANSWERS, AuditAction.RESUBMIT),
            "review", Set.of(AuditAction.START_REVIEW, AuditAction.HALT_REVIEW, AuditAction.PASS_REVIEW,
                    AuditAction.REQUEST_REVISION),
            "approval", Set.of(AuditAction.APPROVE, AuditAction.REJECT, AuditAction.ISSUE_CERTIFICATE,
                    AuditAction.ISSUE_FAILED, AuditAction.RETRY_ISSUE, AuditAction.SHARE_LINK_CREATED,
                    AuditAction.SHARE_LINK_DISABLED, AuditAction.REVOKE),
            "verify", Set.of(AuditAction.VERIFY));

    private final HistoryRepository history;
    private final IAuthorization authorization;

    public HistoryService(HistoryRepository history, IAuthorization authorization) {
        this.history = history;
        this.authorization = authorization;
    }

    /** 지정한 버전과 유형의 이력을 발생 시각 역순으로 조회한다. */
    public List<EventView> getHistory(long workId, Integer versionNo, String type) {
        requireMember(workId);
        if (versionNo != null && versionNo < 1) {
            throw ApiException.badRequest("버전 번호는 양수여야 해요.");
        }
        Set<AuditAction> actions = type == null || type.isBlank() ? null : FILTERS.get(type);
        if (type != null && !type.isBlank() && actions == null) {
            throw ApiException.badRequest("기록 유형을 확인해 주세요.");
        }
        Map<Long, UserRef> actors = new HashMap<>();
        return history.getByWork(workId).stream()
                .filter(event -> versionNo == null || versionNo.equals(event.getVersionNo()))
                .filter(event -> actions == null || actions.contains(event.getAction()))
                .sorted(NEWEST_FIRST)
                .map(event -> getView(event, actors))
                .toList();
    }

    /** 해시 체인에 마지막으로 추가한 이벤트와 전체 건수를 조회한다. */
    public LatestStatus getLatestStatus(long workId) {
        requireMember(workId);
        List<AuditEvent> events = history.getByWork(workId);
        EventView last = events.isEmpty() ? null : getView(events.getLast(), new HashMap<>());
        return new LatestStatus(workId, events.size(), last);
    }

    /** 첫 이벤트부터 다시 계산하여 처음 불일치한 이벤트를 반환한다. */
    public ChainStatus isChainValid(long workId) {
        requireMember(workId);
        List<AuditEvent> events = history.getByWork(workId);
        String prev = HashTool.ZERO_HASH;
        for (AuditEvent event : events) {
            String expected = AuditEventHash.getHash(prev, event.getWorkId(), event.getVersionNo(),
                    event.getActorId(), event.getAction(), event.getReason(), event.getOccurredAt());
            if (!prev.equals(event.getPrevHash()) || !expected.equals(event.getEventHash())) {
                return new ChainStatus(false, events.size(), event.getEventId());
            }
            prev = expected;
        }
        return new ChainStatus(true, events.size(), null);
    }

    private void requireMember(long workId) {
        User user = authorization.getCurrentUser();
        if (!authorization.isAuthorized(user.getUserId(), workId, AuthAction.VIEW)) {
            throw ApiException.forbidden("이 작업의 구성원만 이력을 볼 수 있어요.");
        }
    }

    private EventView getView(AuditEvent event, Map<Long, UserRef> actors) {
        Long actorId = event.getActorId();
        UserRef actor = actorId == null ? null : actors.computeIfAbsent(actorId, id -> {
            User user = authorization.getUser(id);
            return user == null ? new UserRef(id, "알 수 없는 사용자") : UserRef.from(user);
        });
        return new EventView(event, actor);
    }

    public static final class EventView {
        private final AuditEvent event;
        private final UserRef actor;

        EventView(AuditEvent event, UserRef actor) {
            this.event = event;
            this.actor = actor;
        }

        public Long getEventId() { return event.getEventId(); }
        public Integer getVersionNo() { return event.getVersionNo(); }
        public AuditAction getAction() { return event.getAction(); }
        public UserRef getActor() { return actor; }
        public String getReason() { return event.getReason(); }
        public Instant getOccurredAt() { return event.getOccurredAt(); }
        public String getEventHash() { return event.getEventHash(); }
    }

    public static final class LatestStatus {
        private final long workId;
        private final int eventCount;
        private final EventView lastEvent;

        LatestStatus(long workId, int eventCount, EventView lastEvent) {
            this.workId = workId;
            this.eventCount = eventCount;
            this.lastEvent = lastEvent;
        }

        public long getWorkId() { return workId; }
        public int getEventCount() { return eventCount; }
        public EventView getLastEvent() { return lastEvent; }
    }

    public static final class ChainStatus {
        private final boolean valid;
        private final int eventCount;
        private final Long brokenEventId;

        ChainStatus(boolean valid, int eventCount, Long brokenEventId) {
            this.valid = valid;
            this.eventCount = eventCount;
            this.brokenEventId = brokenEventId;
        }

        public boolean isValid() { return valid; }
        public int getEventCount() { return eventCount; }
        public Long getBrokenEventId() { return brokenEventId; }
    }
}
