package have.persistence.auth;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.auth.User;
import have.persistence.TableMapping;

import org.springframework.stereotype.Component;

/** User ↔ "user" 테이블의 저장 대응 (가이드라인 5.5). 담당 B, B3. user는 예약어라 따옴표는 저장 구현이 붙인다. */
@Component
public class UserMapping implements TableMapping<User> {

    @Override
    public Class<User> getType() {
        return User.class;
    }

    @Override
    public String getTableName() {
        return "user";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("user_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return true;
    }

    /** 자동 번호가 아직 없는 새 사용자는 userId 0으로 만든다. 0은 "번호 없음"으로 보고 null로 넘긴다. */
    @Override
    public Map<String, Object> getColumns(User user) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("user_id", user.getUserId() == 0 ? null : user.getUserId());
        row.put("name", user.getName());
        row.put("email", user.getEmail());
        row.put("password_hash", user.getPasswordHash());
        return row;
    }

    @Override
    public User getEntity(Map<String, Object> row) {
        return new User(((Number) row.get("user_id")).longValue(), (String) row.get("name"), (String) row.get("email"),
                (String) row.get("password_hash"));
    }

    @Override
    public User setGeneratedKey(User user, long key) {
        return new User(key, user.getName(), user.getEmail(), user.getPasswordHash());
    }
}
