package have.persistence;

import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Profile("jdbc")
public class JdbcPersistence implements IPersistence {

    private static final Pattern IDENTIFIER = Pattern.compile("[a-z_][a-z0-9_]*");

    private final JdbcTemplate jdbc;
    private final Map<Class<?>, TableMapping<?>> mappings = new HashMap<>();

    public JdbcPersistence(JdbcTemplate jdbc, List<TableMapping<?>> mappings) {
        this.jdbc = jdbc;
        for (TableMapping<?> mapping : mappings) {
            if (this.mappings.putIfAbsent(mapping.getType(), mapping) != null) {
                throw new IllegalStateException("한 엔티티에 TableMapping이 둘입니다: " + mapping.getType().getName());
            }
        }
    }

    @Override
    public <T> T save(T entity) {
        TableMapping<T> mapping = getMapping(entity.getClass());
        Map<String, Object> row = new LinkedHashMap<>(mapping.getColumns(entity));
        List<String> keys = mapping.getKeyColumns();
        if (mapping.isGeneratedKey() && row.get(keys.getFirst()) == null) {
            String key = keys.getFirst();
            row.remove(key);
            return insertWithGeneratedKey(mapping, row, key, entity);
        }

        requireMutableTable(mapping);
        String updates = row.keySet().stream().filter(column -> !keys.contains(column))
                .map(JdbcPersistence::quote).map(column -> column + " = EXCLUDED." + column)
                .collect(Collectors.joining(", "));
        String conflictAction = updates.isEmpty() ? "DO NOTHING" : "DO UPDATE SET " + updates;
        String sql = getInsert(mapping, row.keySet()) + " ON CONFLICT (" + getIdentifiers(keys) + ") " + conflictAction;
        jdbc.update(sql, getParameters(row.values()));
        return entity;
    }

    private <T> T insertWithGeneratedKey(TableMapping<T> mapping, Map<String, Object> row, String key, T entity) {
        String identifier = quote(key);
        String sql = getInsert(mapping, row.keySet()) + " ON CONFLICT (" + identifier + ") DO NOTHING RETURNING " + identifier;
        Object[] parameters = getParameters(row.values());
        // 명시적으로 넣은 ID는 시퀀스를 전진시키지 않으므로, 이미 사용 중인 자동 번호만 건너뛴다.
        List<Long> generated;
        do {
            generated = jdbc.queryForList(sql, Long.class, parameters);
        } while (generated.isEmpty());
        return mapping.setGeneratedKey(entity, generated.getFirst());
    }

    @Override
    public <T> T getById(Class<T> type, Object id) {
        TableMapping<T> mapping = getMapping(type);
        List<String> keys = mapping.getKeyColumns();
        if (keys.size() != 1) {
            throw new IllegalArgumentException("복합 키 테이블은 getByCondition을 씁니다: " + mapping.getTableName());
        }
        return getByCondition(type, Map.of(keys.getFirst(), id)).stream().findFirst().orElse(null);
    }

    @Override
    public <T> List<T> getByCondition(Class<T> type, Map<String, Object> condition) {
        TableMapping<T> mapping = getMapping(type);
        String sql = "SELECT * FROM " + quote(mapping.getTableName()) + getWhere(mapping, condition);
        return jdbc.query(sql, (rs, rowNum) -> mapping.getEntity(getRow(rs, mapping.getJsonColumns())),
                getConditionParameters(condition));
    }

    @Override
    public <T> T getLatestByCondition(Class<T> type, Map<String, Object> condition, String orderColumn) {
        TableMapping<T> mapping = getMapping(type);
        String sql = "SELECT * FROM " + quote(mapping.getTableName()) + getWhere(mapping, condition)
                + " ORDER BY " + quote(orderColumn) + " DESC LIMIT 1";
        List<T> rows = jdbc.query(sql, (rs, rowNum) -> mapping.getEntity(getRow(rs, mapping.getJsonColumns())),
                getConditionParameters(condition));
        return rows.isEmpty() ? null : rows.getFirst();
    }

    @Override
    public <T> int delete(Class<T> type, Map<String, Object> condition) {
        if (condition == null || condition.isEmpty()) {
            throw new IllegalArgumentException("빈 조건으로는 지울 수 없습니다");
        }
        TableMapping<T> mapping = getMapping(type);
        requireMutableTable(mapping);
        String sql = "DELETE FROM " + quote(mapping.getTableName()) + getWhere(mapping, condition);
        return jdbc.update(sql, getConditionParameters(condition));
    }

    @SuppressWarnings("unchecked")
    private <T> TableMapping<T> getMapping(Class<?> type) {
        TableMapping<?> mapping = mappings.get(type);
        if (mapping == null) {
            throw new IllegalStateException("TableMapping이 없습니다: " + type.getName());
        }
        return (TableMapping<T>) mapping;
    }

    private static void requireMutableTable(TableMapping<?> mapping) {
        if ("audit_event".equals(mapping.getTableName())) {
            throw new IllegalArgumentException("감사 이벤트는 새 행으로만 추가할 수 있습니다.");
        }
    }

    private static String getInsert(TableMapping<?> mapping, Set<String> columns) {
        String insert = "INSERT INTO " + quote(mapping.getTableName());
        if (columns.isEmpty()) {
            return insert + " DEFAULT VALUES";
        }
        Set<String> jsonColumns = mapping.getJsonColumns();
        String placeholders = columns.stream().map(column -> jsonColumns.contains(column) ? "CAST(? AS JSON)" : "?")
                .collect(Collectors.joining(", "));
        return insert + " (" + getIdentifiers(columns) + ") VALUES (" + placeholders + ")";
    }

    private static String getWhere(TableMapping<?> mapping, Map<String, Object> condition) {
        Set<String> jsonColumns = mapping.getJsonColumns();
        StringJoiner where = new StringJoiner(" AND ", " WHERE ", "").setEmptyValue("");
        condition.forEach((column, value) -> {
            String identifier = quote(column);
            if (value == null) {
                where.add(identifier + " IS NULL");
            } else if (jsonColumns.contains(column)) {
                // SQL의 JSON 열도 stub과 같은 저장 문자열 기준으로 비교한다.
                where.add("CAST(" + identifier + " AS TEXT) = ?");
            } else {
                where.add(identifier + " = ?");
            }
        });
        return where.toString();
    }

    private static Object[] getConditionParameters(Map<String, Object> condition) {
        return getParameters(condition.values().stream().filter(value -> value != null).toList());
    }

    private static Object[] getParameters(Collection<?> values) {
        return values.stream().map(value -> switch (value) {
            case Instant instant -> LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
            case Enum<?> code -> code.name();
            case null, default -> value;
        }).toArray();
    }

    private static Map<String, Object> getRow(ResultSet rs, Set<String> jsonColumns) throws SQLException {
        ResultSetMetaData metadata = rs.getMetaData();
        Map<String, Object> row = new LinkedHashMap<>();
        for (int index = 1; index <= metadata.getColumnCount(); index++) {
            String column = metadata.getColumnLabel(index);
            Object value = jsonColumns.contains(column) ? rs.getString(index) : getValue(rs, index, metadata.getColumnType(index));
            row.put(column, value);
        }
        return row;
    }

    private static Object getValue(ResultSet rs, int index, int type) throws SQLException {
        return switch (type) {
            case Types.BIGINT -> rs.getObject(index, Long.class);
            case Types.INTEGER, Types.SMALLINT -> rs.getObject(index, Integer.class);
            case Types.DATE -> rs.getObject(index, LocalDate.class);
            case Types.TIMESTAMP -> {
                LocalDateTime utc = rs.getObject(index, LocalDateTime.class);
                yield utc == null ? null : utc.toInstant(ZoneOffset.UTC);
            }
            default -> rs.getObject(index);
        };
    }

    private static String getIdentifiers(Collection<String> names) {
        return names.stream().map(JdbcPersistence::quote).collect(Collectors.joining(", "));
    }

    private static String quote(String identifier) {
        if (identifier == null || !IDENTIFIER.matcher(identifier).matches()) {
            throw new IllegalArgumentException("잘못된 테이블 또는 열 이름입니다: " + identifier);
        }
        return '"' + identifier + '"';
    }
}
