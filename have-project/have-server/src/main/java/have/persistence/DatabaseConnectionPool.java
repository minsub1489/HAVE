package have.persistence;

import java.sql.Connection;
import java.sql.SQLException;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;

/** JDBC 프로필의 Hikari 풀을 하나만 보유한다. 풀 종료는 Spring이 담당한다. */
public final class DatabaseConnectionPool {

    private static final DatabaseConnectionPool INSTANCE = new DatabaseConnectionPool();

    private volatile HikariDataSource dataSource;

    private DatabaseConnectionPool() {
    }

    public static DatabaseConnectionPool getInstance() {
        return INSTANCE;
    }

    synchronized HikariDataSource createDataSource(DataSourceProperties properties) {
        if (dataSource != null && !dataSource.isClosed()) {
            throw new IllegalStateException("이미 실행 중인 HAVE JDBC 연결 풀이 있습니다.");
        }
        HikariDataSource pool = properties.initializeDataSourceBuilder().type(HikariDataSource.class).build();
        pool.setPoolName("have-postgresql");
        pool.setMinimumIdle(0);
        dataSource = pool;
        return pool;
    }

    /** 풀에서 연결을 직접 빌린다. 서비스 트랜잭션에 참여하는 저장은 JdbcTemplate을 사용한다. */
    public Connection getConnection() throws SQLException {
        HikariDataSource pool = dataSource;
        if (pool == null || pool.isClosed()) {
            throw new SQLException("HAVE JDBC 연결 풀이 열려 있지 않습니다.");
        }
        return pool.getConnection();
    }
}
