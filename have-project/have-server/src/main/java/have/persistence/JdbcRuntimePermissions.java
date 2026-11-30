package have.persistence;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import javax.sql.DataSource;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** 스키마 초기화 뒤 실제 앱 연결이 감사 테이블에 추가와 조회만 할 수 있는지 확인한다. */
@Component
@Profile("jdbc")
@DependsOnDatabaseInitialization
class JdbcRuntimePermissions implements InitializingBean {

    private final DataSource dataSource;

    JdbcRuntimePermissions(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void afterPropertiesSet() throws SQLException {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement();
                ResultSet permissions = statement.executeQuery("""
                        SELECT current_user = session_user
                            AND has_table_privilege(oid, 'SELECT')
                            AND has_table_privilege(oid, 'INSERT')
                            AND NOT has_any_column_privilege(oid, 'UPDATE')
                            AND NOT has_table_privilege(oid, 'DELETE, TRUNCATE, TRIGGER')
                            AND NOT has_schema_privilege(relnamespace, 'CREATE')
                            AND NOT pg_has_role(relowner, 'MEMBER') AS allowed
                        FROM pg_class WHERE oid = 'audit_event'::regclass
                        """)) {
            if (!permissions.next() || !permissions.getBoolean("allowed")) {
                throw new IllegalStateException("JDBC 앱 계정에 감사 이력 조회·추가만 허용하도록 DB 권한을 확인해 주세요.");
            }
        }
    }
}
