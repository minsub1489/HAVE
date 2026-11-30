package have.persistence.work;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

/**
 * 행(row)의 값을 엔티티 형식으로 바꾸는 도구 (가이드라인 5.5의 "행의 값 형식"). 02의 저장 대응만 쓴다.
 * 계약대로라면 값은 이미 Long · Integer · Instant 등으로 오지만, 정수 형식이 다르게 와도(Integer ↔ Long) 같은 값으로 읽는다.
 */
final class RowValues {

    private RowValues() {
    }

    static Long getLong(Map<String, Object> row, String column) {
        Object value = row.get(column);
        return value == null ? null : ((Number) value).longValue();
    }

    static Integer getInteger(Map<String, Object> row, String column) {
        Object value = row.get(column);
        return value == null ? null : ((Number) value).intValue();
    }

    static String getString(Map<String, Object> row, String column) {
        Object value = row.get(column);
        return value == null ? null : value.toString();
    }

    static Boolean getBoolean(Map<String, Object> row, String column) {
        return (Boolean) row.get(column);
    }

    static Instant getInstant(Map<String, Object> row, String column) {
        Object value = row.get(column);
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant();
        }
        return (Instant) value;
    }

    static LocalDate getLocalDate(Map<String, Object> row, String column) {
        Object value = row.get(column);
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate();
        }
        return (LocalDate) value;
    }

    static <E extends Enum<E>> E getCode(Map<String, Object> row, String column, Class<E> type) {
        Object value = row.get(column);
        return value == null ? null : Enum.valueOf(type, value.toString());
    }

    /** 코드 값(enum) → 이름 문자열. 없으면 null */
    static String getName(Enum<?> code) {
        return code == null ? null : code.name();
    }
}
