package have.persistence.auth;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.auth.WorkMember;
import have.common.code.MemberRole;
import have.persistence.TableMapping;

import org.springframework.stereotype.Component;

/** WorkMember ↔ work_member 테이블의 저장 대응 (가이드라인 5.5). 담당 B, B3. 복합 키 (work_id, user_id, role). */
@Component
public class WorkMemberMapping implements TableMapping<WorkMember> {

    @Override
    public Class<WorkMember> getType() {
        return WorkMember.class;
    }

    @Override
    public String getTableName() {
        return "work_member";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("work_id", "user_id", "role");
    }

    @Override
    public boolean isGeneratedKey() {
        return false;
    }

    @Override
    public Map<String, Object> getColumns(WorkMember member) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("work_id", member.getWorkId());
        row.put("user_id", member.getUserId());
        row.put("role", member.getRole().name());
        return row;
    }

    @Override
    public WorkMember getEntity(Map<String, Object> row) {
        return new WorkMember(((Number) row.get("work_id")).longValue(), ((Number) row.get("user_id")).longValue(),
                MemberRole.valueOf((String) row.get("role")));
    }

    @Override
    public WorkMember setGeneratedKey(WorkMember member, long key) {
        throw new UnsupportedOperationException("work_member는 자동 번호 테이블이 아닙니다");
    }
}
