package have.persistence;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.boot.sql.autoconfigure.init.SqlInitializationProperties;
import org.springframework.boot.sql.init.DatabaseInitializationMode;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.util.StringUtils;

@Configuration(proxyBeanMethods = false)
@Profile("jdbc")
@EnableConfigurationProperties({DataSourceProperties.class, SqlInitializationProperties.class})
class JdbcDataSourceConfiguration {

    @Bean(destroyMethod = "close")
    @ConfigurationProperties("spring.datasource.hikari")
    HikariDataSource dataSource(DataSourceProperties properties, SqlInitializationProperties initialization) {
        validateCredentials(properties, initialization);
        // JdbcTemplate과 트랜잭션 관리자는 앱 풀을 공유하고, SQL 초기화는 Spring이 별도 연결에서 실행한다.
        return DatabaseConnectionPool.getInstance().createDataSource(properties);
    }

    static void validateCredentials(DataSourceProperties app, SqlInitializationProperties initialization) {
        if (!StringUtils.hasText(app.getUsername()) || !StringUtils.hasText(app.getPassword())) {
            throw new IllegalStateException("JDBC 앱 계정의 HAVE_DB_USER와 HAVE_DB_PASSWORD를 설정해 주세요.");
        }
        if (initialization.getMode() == DatabaseInitializationMode.NEVER) {
            return;
        }
        if (!StringUtils.hasText(initialization.getUsername()) || !StringUtils.hasText(initialization.getPassword())) {
            throw new IllegalStateException("SQL 초기화에는 HAVE_DB_INIT_USER와 HAVE_DB_INIT_PASSWORD가 필요합니다.");
        }
        if (app.getUsername().equals(initialization.getUsername()) || app.getPassword().equals(initialization.getPassword())) {
            throw new IllegalStateException("JDBC 앱 계정과 초기화 계정에는 서로 다른 사용자와 비밀번호를 설정해 주세요.");
        }
    }
}
