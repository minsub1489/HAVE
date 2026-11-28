package have.persistence.review;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.persistence.TableMapping;
import have.review.gate.GatePolicy;

import org.springframework.stereotype.Component;

/** GatePolicy ↔ gate_policy 테이블의 저장 대응 (가이드라인 5.5). 담당 B, B9. 위험 등급 기준. 키는 기준 버전(예: GP-2026-1). */
@Component
public class GatePolicyMapping implements TableMapping<GatePolicy> {

    @Override
    public Class<GatePolicy> getType() {
        return GatePolicy.class;
    }

    @Override
    public String getTableName() {
        return "gate_policy";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("policy_version");
    }

    @Override
    public boolean isGeneratedKey() {
        return false;
    }

    @Override
    public Map<String, Object> getColumns(GatePolicy e) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("policy_version", e.getPolicyVersion());
        row.put("medium_min_total", e.getMediumMinTotal());
        row.put("high_min_total", e.getHighMinTotal());
        return row;
    }

    @Override
    public GatePolicy getEntity(Map<String, Object> row) {
        return new GatePolicy((String) row.get("policy_version"),
                ((Number) row.get("medium_min_total")).intValue(),
                ((Number) row.get("high_min_total")).intValue());
    }

    @Override
    public GatePolicy setGeneratedKey(GatePolicy e, long key) {
        throw new UnsupportedOperationException("gate_policy는 자동 번호 테이블이 아닙니다");
    }
}
