package have.audit;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import have.common.HashTool;
import have.common.code.AuditAction;
import have.persistence.audit.HistoryRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/** 작업별 해시 체인으로 감사 이벤트를 기록한다 (07 Audit · IAuditLog, UC09). 담당 D. */
@Service
public class AuditLogService implements IAuditLog {

    private final HistoryRepository history;
    private final Clock clock;
    private final TransactionLock workLock = new TransactionLock();

    @Autowired
    public AuditLogService(HistoryRepository history) {
        this(history, Clock.systemUTC());
    }

    AuditLogService(HistoryRepository history, Clock clock) {
        this.history = history;
        this.clock = clock;
    }

    /**
     * 작업 단위로 잠금을 유지하며 직전 이벤트 해시에 이어 새 감사 이벤트를 저장한다.
     *
     * @param workId 작업 ID
     * @param actorId 행위자 사용자 ID (비로그인 공개 검증 등은 {@code null})
     * @param action 감사 이벤트 유형
     * @param payload 버전 번호와 사유를 담은 부가 정보
     */
    @Override
    public void record(long workId, Long actorId, AuditAction action, AuditPayload payload) {
        Integer versionNo = payload.getVersionNo();
        if (versionNo != null && versionNo <= 0) {
            throw new IllegalArgumentException("감사 이벤트의 버전 번호는 양수여야 합니다.");
        }

        workLock.withLock(workId, () -> {
            AuditEvent latest = history.getLatestByWork(workId);
            String prevHash = latest == null ? HashTool.ZERO_HASH : latest.getEventHash();
            // PostgreSQL TIMESTAMP에 저장되는 정밀도로 맞춰 읽은 행에서도 같은 해시가 나오게 한다.
            Instant occurredAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
            String reason = payload.getReason();
            String hash = AuditEventHash.getHash(prevHash, workId, versionNo, actorId, action, reason, occurredAt);
            // (work_id, version_no)의 소속은 저장할 때 스키마의 복합 외래 키가 확인한다.
            return history.save(new AuditEvent(null, workId, versionNo, actorId, action, reason, occurredAt, prevHash, hash));
        });
    }
}
