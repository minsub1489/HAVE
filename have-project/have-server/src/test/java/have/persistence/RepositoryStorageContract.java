package have.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.LinkedHashMap;
import java.util.Map;

/** D12 공통 저장 검사. 같은 엔티티 대응과 입력을 stub과 jdbc 양쪽에서 검증한다. */
public final class RepositoryStorageContract {

    private RepositoryStorageContract() {}

    /** 저장 결과, 키로 다시 읽은 행, 조건 조회가 최초 입력의 열 값을 보존하는지 확인한다. */
    public static <T> T assertInsertRoundTrip(IPersistence persistence, TableMapping<T> mapping, T entity) {
        Map<String, Object> expected = new LinkedHashMap<>(mapping.getColumns(entity));
        T saved = persistence.save(entity);
        Map<String, Object> savedColumns = mapping.getColumns(saved);
        if (mapping.isGeneratedKey()) {
            String key = mapping.getKeyColumns().getFirst();
            assertNull(expected.get(key));
            assertNotNull(savedColumns.get(key));
            expected.put(key, savedColumns.get(key));
        }
        assertEquals(expected, savedColumns);

        Map<String, Object> keyCondition = new LinkedHashMap<>();
        for (String key : mapping.getKeyColumns()) {
            keyCondition.put(key, expected.get(key));
        }
        if (keyCondition.size() == 1) {
            Object key = keyCondition.values().iterator().next();
            assertEquals(expected, mapping.getColumns(persistence.getById(mapping.getType(), key)));
        }
        var matches = persistence.getByCondition(mapping.getType(), keyCondition);
        assertEquals(1, matches.size());
        assertEquals(expected, mapping.getColumns(matches.getFirst()));
        return saved;
    }
}
