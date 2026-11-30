package have.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import have.support.DemoFlow;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** 모든 저장 대응(테이블 31개)이 stub에서 공통 저장 계약을 따르는지 (D12, 2단계 묶음 9). 같은 보기를 JdbcPersistencePostgresTest가 jdbc에서 돌린다. */
@SpringBootTest
@DirtiesContext
class AllMappingsStorageTest {

    @DynamicPropertySource
    static void setDirs(DynamicPropertyRegistry registry) {
        DemoFlow.setDataDirs(registry);
    }

    @Autowired
    IPersistence persistence;

    @Autowired
    List<TableMapping<?>> mappings;

    @Test
    void 모든_저장_대응이_저장한_값을_그대로_읽는다() {
        Set<Class<?>> checked = StorageSamples.assertAll(persistence, mappings);
        assertEquals(mappings.stream().map(TableMapping::getType).collect(Collectors.toSet()), checked, "보기 데이터가 빠진 저장 대응이 있습니다");
        assertEquals(31, checked.size());
    }
}
