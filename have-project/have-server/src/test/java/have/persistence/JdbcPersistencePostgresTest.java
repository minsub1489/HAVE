package have.persistence;

import static have.persistence.RepositoryStorageContract.assertInsertRoundTrip;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import javax.sql.DataSource;

import com.zaxxer.hikari.HikariDataSource;
import have.audit.AuditEvent;
import have.audit.AuditEventHash;
import have.audit.AuditPayload;
import have.audit.IAuditLog;
import have.audit.INotification;
import have.audit.Notification;
import have.audit.NotificationGateway;
import have.common.HashTool;
import have.common.code.AuditAction;
import have.common.code.NotificationType;
import have.persistence.StubPersistenceTest.SampleMember;
import have.persistence.StubPersistenceTest.SampleMemberMapping;
import have.persistence.audit.AuditEventMapping;
import have.persistence.audit.HistoryRepository;
import have.persistence.audit.NotificationMapping;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@EnabledIfEnvironmentVariable(named = "HAVE_D3_TEST_DB_URL", matches = ".+")
@ExtendWith(JdbcPersistencePostgresTest.TestSchema.class)
@SpringBootTest
@ActiveProfiles("jdbc")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Import(JdbcPersistencePostgresTest.FixtureMappings.class)
class JdbcPersistencePostgresTest {

    private static final String DB_URL = System.getenv("HAVE_D3_TEST_DB_URL");
    private static final String DB_USER = System.getenv("HAVE_D3_TEST_DB_USER");
    private static final String DB_PASSWORD = System.getenv("HAVE_D3_TEST_DB_PASSWORD");
    private static final String INIT_USER = System.getenv("HAVE_D3_TEST_DB_INIT_USER");
    private static final String INIT_PASSWORD = System.getenv("HAVE_D3_TEST_DB_INIT_PASSWORD");
    private static final String SCHEMA = "have_d3_" + UUID.randomUUID().toString().replace("-", "");
    private static final String TEST_TOKEN_SECRET = UUID.randomUUID().toString();
    private static final Instant AT = Instant.parse("2026-11-28T10:20:30.123456Z");
    private static final LocalDate DATE = LocalDate.parse("2026-12-04");
    private static final String JSON = "{\"z\": 1, \"a\":[\"증명\", 2]}";
    private static final AtomicLong FIXTURE_USER_ID = new AtomicLong(10_000);

    @Autowired
    private DataSource dataSource;
    @Autowired
    private IPersistence persistence;
    @Autowired
    private PlatformTransactionManager transactions;
    @Autowired
    private HistoryRepository history;
    @Autowired
    private IAuditLog audit;
    @Autowired
    private INotification notifications;
    @Autowired
    private NotificationGateway inbox;
    @Autowired
    private List<TableMapping<?>> mappings;

    @DynamicPropertySource
    static void setDatabaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", JdbcPersistencePostgresTest::getSchemaUrl);
        registry.add("spring.datasource.username", () -> DB_USER);
        registry.add("spring.datasource.password", () -> DB_PASSWORD);
        registry.add("spring.sql.init.username", () -> INIT_USER);
        registry.add("spring.sql.init.password", () -> INIT_PASSWORD);
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> 4);
        registry.add("spring.datasource.hikari.connection-init-sql", () -> "SET TIME ZONE 'America/Los_Angeles'");
        registry.add("have.token.secret", () -> TEST_TOKEN_SECRET);
    }

    @Test
    void 초기화_계정이_스키마와_시드를_준비하고_앱_계정은_감사를_추가만_한다() throws SQLException {
        long userId = insertTestUser("권한 검증");
        long workId = insertReturning("INSERT INTO work (owner_id, title) VALUES (?, ?) RETURNING work_id", userId, "권한 검증");
        audit.record(workId, userId, AuditAction.CREATE_WORK, AuditPayload.none());
        AuditEvent event = history.getByWork(workId).getFirst();

        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            try (ResultSet roles = statement.executeQuery("""
                    SELECT current_user, pg_get_userbyid(relowner) FROM pg_class WHERE oid = 'audit_event'::regclass
                    """)) {
                assertTrue(roles.next());
                assertEquals(DB_USER, roles.getString(1));
                assertEquals(INIT_USER, roles.getString(2));
                assertNotEquals(DB_USER, INIT_USER);
            }
            try (ResultSet seed = statement.executeQuery("SELECT name FROM \"user\" WHERE email = 'd4-seed-fixture@have.test'")) {
                assertTrue(seed.next());
                assertEquals(INIT_USER, seed.getString(1));
            }
            assertWriteDenied(connection, "UPDATE audit_event SET reason = 'changed' WHERE event_id = ?", event.getEventId());
            assertWriteDenied(connection, "DELETE FROM audit_event WHERE event_id = ?", event.getEventId());
            SQLException truncate = assertThrows(SQLException.class, () -> statement.executeUpdate("TRUNCATE audit_event"));
            assertEquals("42501", truncate.getSQLState());
        }
        assertEquals(event.getEventHash(), history.getByWork(workId).getFirst().getEventHash());
        assertNull(history.getByWork(workId).getFirst().getReason());
    }

    @Test
    void 감사_열에_수정_권한이_잘못_부여되면_앱_권한_검사가_실패한다() throws SQLException {
        executeInitStatement(getSchemaUrl(), "GRANT UPDATE (reason) ON audit_event TO have_runtime");
        try {
            assertThrows(IllegalStateException.class, () -> new JdbcRuntimePermissions(dataSource).afterPropertiesSet());
        } finally {
            executeInitStatement(getSchemaUrl(), "REVOKE UPDATE (reason) ON audit_event FROM have_runtime");
        }
        new JdbcRuntimePermissions(dataSource).afterPropertiesSet();
    }

    @Test
    void jdbc_프로필이_실제_PostgreSQL_풀과_저장_구현을_선택한다() throws SQLException {
        HikariDataSource pool = assertInstanceOf(HikariDataSource.class, dataSource);
        assertInstanceOf(JdbcPersistence.class, persistence);
        assertEquals(4, pool.getMaximumPoolSize());
        try (Connection connection = DatabaseConnectionPool.getInstance().getConnection();
                Statement statement = connection.createStatement();
                ResultSet zone = statement.executeQuery("SHOW TimeZone")) {
            assertEquals("PostgreSQL", connection.getMetaData().getDatabaseProductName());
            assertEquals(SCHEMA, connection.getSchema());
            assertEquals(1, pool.getHikariPoolMXBean().getActiveConnections());
            assertTrue(zone.next());
            assertEquals("America/Los_Angeles", zone.getString(1));
        }
    }

    @Test
    void 자동_키와_UTC_DATE_JSON_및_정수_형식을_왕복한다() {
        persistence.save(getTypedRow(1L, "시드용 행"));
        TypedRow input = getTypedRow(null, "이름 O'Neil과 한글");
        TypedRow saved = persistence.save(input);
        assertNull(input.values.get("id"));
        Long key = (Long) saved.values.get("id");
        assertNotNull(key);
        assertNotEquals(1L, key);
        assertEquals("시드용 행", persistence.getById(TypedRow.class, 1L).values.get("note"));
        assertEquals(saved.values, persistence.getById(TypedRow.class, key).values);

        persistence.save(getTypedRow(key, "같은 키 갱신"));
        assertEquals("같은 키 갱신", persistence.getById(TypedRow.class, key).values.get("note"));
        assertEquals(1, persistence.getByCondition(TypedRow.class, Map.of("id", key.intValue(),
                "document", JSON, "created_at", AT, "due_date", DATE)).size());
        assertEquals(2, persistence.getByCondition(TypedRow.class, Collections.singletonMap("nullable_at", null)).size());
        assertEquals(2, persistence.getByCondition(TypedRow.class, Map.of()).size());
    }

    @Test
    void 복합_키와_조건_삭제는_메모리_저장_계약을_따른다() {
        SampleMember author = new SampleMember(12L, 2L, "AUTHOR");
        persistence.save(author);
        persistence.save(author);
        persistence.save(new SampleMember(12L, 4L, "APPROVER"));

        assertEquals(List.of(author), persistence.getByCondition(SampleMember.class,
                Map.of("work_id", 12, "user_id", 2L, "role", "AUTHOR")));
        assertThrows(IllegalArgumentException.class, () -> persistence.getById(SampleMember.class, 12L));
        assertThrows(IllegalArgumentException.class, () -> persistence.delete(SampleMember.class, Map.of()));
        assertEquals(1, persistence.delete(SampleMember.class, Map.of("work_id", 12L, "role", "APPROVER")));
        assertEquals(List.of(author), persistence.getByCondition(SampleMember.class, Map.of("work_id", 12L)));
    }

    @Test
    void 감사와_알림_대응이_jdbc에서_공통_저장_계약을_따른다() throws SQLException {
        long userId = insertTestUser("D12 테스트");
        long workId = insertReturning("INSERT INTO work (owner_id, title) VALUES (?, ?) RETURNING work_id", userId, "D12 검증");
        long versionId = insertSubmittedVersion(workId, "d12-fixture.pdf");

        assertInsertRoundTrip(persistence, new AuditEventMapping(),
                new AuditEvent(null, workId, 1, null, AuditAction.VERIFY, null, AT, HashTool.ZERO_HASH, "a".repeat(64)));
        assertInsertRoundTrip(persistence, new NotificationMapping(),
                new Notification(null, userId, versionId, NotificationType.REVIEW_REQUESTED, AT, null));
    }

    @Test
    void 모든_저장_대응이_jdbc에서_저장한_값을_그대로_읽는다() {
        Set<Class<?>> checked = StorageSamples.assertAll(persistence, mappings);
        assertEquals(31, checked.size());
    }

    @Test
    void 실제_감사와_알림_행이_같은_트랜잭션에서_롤백되고_다음_기록은_정상_커밋된다() throws Exception {
        long userId = insertTestUser("D3 테스트");
        long workId = insertReturning("INSERT INTO work (owner_id, title) VALUES (?, ?) RETURNING work_id", userId, "D3 검증");
        long versionId = insertSubmittedVersion(workId, "d3-fixture.pdf");

        TransactionTemplate tx = new TransactionTemplate(transactions);
        tx.executeWithoutResult(status -> {
            audit.record(workId, userId, AuditAction.UPLOAD_VERSION, AuditPayload.of(1));
            notifications.notify(userId, NotificationType.REVIEW_REQUESTED, versionId);
            assertEquals(1, history.getByWork(workId).size());
            assertEquals(1, inbox.getNotifications(userId, true).size());
            status.setRollbackOnly();
        });
        assertTrue(history.getByWork(workId).isEmpty());
        assertTrue(inbox.getNotifications(userId, false).isEmpty());

        tx.executeWithoutResult(status -> {
            audit.record(workId, userId, AuditAction.UPLOAD_VERSION, AuditPayload.of(1));
            notifications.notify(userId, NotificationType.REVIEW_REQUESTED, versionId);
        });
        AuditEvent event = history.getByWork(workId).getFirst();
        assertEquals(HashTool.ZERO_HASH, event.getPrevHash());
        assertEventHash(event);
        assertThrows(DataIntegrityViolationException.class, () -> tx.executeWithoutResult(status ->
                audit.record(workId, userId, AuditAction.APPROVE, AuditPayload.of(2))));
        assertEquals(1, history.getByWork(workId).size());
        assertThrows(IllegalArgumentException.class, () -> persistence.save(event));
        assertThrows(IllegalArgumentException.class, () -> persistence.delete(AuditEvent.class, Map.of("work_id", workId)));

        Notification saved = inbox.getNotifications(userId, true).getFirst();
        List<Instant> reads = runConcurrently(16, () -> inbox.setRead(saved.getNotificationId(), userId).getReadAt());
        Instant firstRead = reads.getFirst();
        assertNotNull(firstRead);
        assertEquals(Collections.nCopies(16, firstRead), reads);
        assertEquals(firstRead, inbox.setRead(saved.getNotificationId(), userId).getReadAt());
        assertTrue(inbox.getNotifications(userId, true).isEmpty());
        assertEquals(firstRead, persistence.getById(Notification.class, saved.getNotificationId()).getReadAt());
    }

    @Test
    void 실제_PostgreSQL에서_동시에_커밋한_감사_이력이_하나의_체인으로_이어진다() throws Exception {
        long userId = insertTestUser("D3 동시성");
        long workId = insertReturning("INSERT INTO work (owner_id, title) VALUES (?, ?) RETURNING work_id", userId, "감사 체인");
        TransactionTemplate tx = new TransactionTemplate(transactions);
        runConcurrently(16, () -> {
            tx.executeWithoutResult(status -> audit.record(workId, userId, AuditAction.CREATE_WORK, AuditPayload.none()));
            return null;
        });

        List<AuditEvent> chain = history.getByWork(workId);
        assertEquals(16, chain.size());
        String previous = HashTool.ZERO_HASH;
        for (AuditEvent event : chain) {
            assertEquals(previous, event.getPrevHash());
            assertEventHash(event);
            previous = event.getEventHash();
        }
        assertEquals(chain.getLast().getEventId(), history.getLatestByWork(workId).getEventId());
    }

    @Test
    void 선행_조회_뒤_동시_감사_기록이_호출되어도_해시_체인이_끊어지지_않는다() throws Exception {
        long userId = insertTestUser("D6 선행조회");
        long workId = insertReturning("INSERT INTO work (owner_id, title) VALUES (?, ?) RETURNING work_id", userId, "검증 동시성");
        long versionId = insertSubmittedVersion(workId, "verify-chain.pdf");
        TransactionTemplate tx = new TransactionTemplate(transactions);
        tx.executeWithoutResult(status -> audit.record(workId, userId, AuditAction.UPLOAD_VERSION, AuditPayload.of(1)));

        runConcurrently(16, () -> {
            tx.executeWithoutResult(status -> {
                persistence.getById(TypedRow.class, 1L);
                audit.record(workId, null, AuditAction.VERIFY, AuditPayload.of(1));
            });
            return null;
        });

        List<AuditEvent> chain = history.getByWork(workId);
        assertEquals(17, chain.size());
        String previous = HashTool.ZERO_HASH;
        for (AuditEvent event : chain) {
            assertEquals(previous, event.getPrevHash());
            assertEventHash(event);
            previous = event.getEventHash();
        }
        assertEquals(chain.getLast().getEventId(), history.getLatestByWork(workId).getEventId());
        assertThrows(IllegalArgumentException.class,
                () -> persistence.getLatestByCondition(AuditEvent.class, Map.of("work_id", workId), "invalid column"));
        assertNotNull(versionId);
    }

    private static <T> List<T> runConcurrently(int requestCount, Callable<T> operation) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(4);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<T>> requests = new ArrayList<>();
            List<T> results = new ArrayList<>();
            for (int i = 0; i < requestCount; i++) {
                requests.add(executor.submit(() -> {
                    start.await();
                    return operation.call();
                }));
            }
            start.countDown();
            for (Future<T> request : requests) {
                results.add(request.get(10, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    private static void assertEventHash(AuditEvent event) {
        assertEquals(event.getEventHash(), AuditEventHash.getHash(event.getPrevHash(), event.getWorkId(),
                event.getVersionNo(), event.getActorId(), event.getAction(), event.getReason(), event.getOccurredAt()));
    }

    private static void assertWriteDenied(Connection connection, String sql, long eventId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, eventId);
            assertEquals("42501", assertThrows(SQLException.class, statement::executeUpdate).getSQLState());
        }
    }

    private long insertSubmittedVersion(long workId, String fileUri) throws SQLException {
        return insertReturning("""
                INSERT INTO work_version (work_id, version_no, file_hash, file_uri, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?) RETURNING version_id
                """, workId, 1, HashTool.ZERO_HASH, fileUri, "SUBMITTED", LocalDateTime.ofInstant(AT, ZoneOffset.UTC));
    }

    private long insertTestUser(String name) throws SQLException {
        return insertReturning("INSERT INTO \"user\" (user_id, name, email, password_hash) VALUES (?, ?, ?, ?) RETURNING user_id",
                FIXTURE_USER_ID.incrementAndGet(), name, UUID.randomUUID() + "@have.test", "fixture-only");
    }

    private long insertReturning(String sql, Object... values) throws SQLException {
        try (Connection connection = dataSource.getConnection(); PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 0; index < values.length; index++) {
                statement.setObject(index + 1, values[index]);
            }
            try (ResultSet row = statement.executeQuery()) {
                assertTrue(row.next());
                return row.getLong(1);
            }
        }
    }

    private static String getSchemaUrl() {
        return DB_URL + (DB_URL.contains("?") ? "&" : "?") + "currentSchema=" + SCHEMA;
    }

    private static void executeInitStatement(String url, String sql) throws SQLException {
        try (Connection connection = DriverManager.getConnection(url, INIT_USER, INIT_PASSWORD);
                Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    static class TestSchema implements BeforeAllCallback {

        @Override
        public void beforeAll(ExtensionContext context) throws SQLException {
            executeInitStatement(DB_URL, "CREATE SCHEMA " + SCHEMA);
            // Spring 컨텍스트나 테스트용 DDL 초기화가 실패해도 클래스 종료 시 스키마를 회수한다.
            context.getStore(ExtensionContext.Namespace.create(TestSchema.class)).put(SCHEMA,
                    (AutoCloseable) () -> executeInitStatement(DB_URL, "DROP SCHEMA " + SCHEMA + " CASCADE"));
            executeInitStatement(DB_URL, "GRANT USAGE ON SCHEMA " + SCHEMA + " TO have_runtime");
            executeInitStatement(getSchemaUrl(), """
                    CREATE TABLE d3_values (
                        id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
                        big_value BIGINT NOT NULL, int_value INT NOT NULL, small_value SMALLINT NOT NULL,
                        "user" BOOLEAN NOT NULL, note TEXT, document JSON, created_at TIMESTAMP NOT NULL,
                        nullable_at TIMESTAMP, due_date DATE
                    );
                    CREATE TABLE member (work_id BIGINT, user_id BIGINT, role VARCHAR(30), PRIMARY KEY (work_id, user_id, role));
                    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE d3_values, member TO have_runtime;
                    GRANT USAGE ON SEQUENCE d3_values_id_seq TO have_runtime;
                    """);
        }
    }

    private static TypedRow getTypedRow(Long id, String note) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("id", id);
        values.put("big_value", 5_000_000_000L);
        values.put("int_value", 42);
        values.put("small_value", 7);
        values.put("user", true);
        values.put("note", note);
        values.put("document", JSON);
        values.put("created_at", AT);
        values.put("nullable_at", null);
        values.put("due_date", DATE);
        return new TypedRow(values);
    }

    private static final class TypedRow {
        private final Map<String, Object> values;

        private TypedRow(Map<String, Object> values) {
            this.values = values;
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FixtureMappings {

        @Bean
        TableMapping<SampleMember> sampleMemberMapping() {
            return new SampleMemberMapping();
        }

        @Bean
        TableMapping<TypedRow> typedRowMapping() {
            return new TableMapping<>() {
                public Class<TypedRow> getType() { return TypedRow.class; }
                public String getTableName() { return "d3_values"; }
                public List<String> getKeyColumns() { return List.of("id"); }
                public boolean isGeneratedKey() { return true; }
                public Set<String> getJsonColumns() { return Set.of("document"); }
                public Map<String, Object> getColumns(TypedRow row) { return row.values; }
                public TypedRow getEntity(Map<String, Object> row) { return new TypedRow(row); }

                public TypedRow setGeneratedKey(TypedRow row, long key) {
                    Map<String, Object> values = new LinkedHashMap<>(row.values);
                    values.put("id", key);
                    return new TypedRow(values);
                }
            };
        }
    }
}
