package have.persistence;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.boot.sql.autoconfigure.init.SqlInitializationProperties;
import org.springframework.boot.sql.init.DatabaseInitializationMode;

class JdbcDataSourceConfigurationTest {

    private final DataSourceProperties app = new DataSourceProperties();
    private final SqlInitializationProperties initialization = new SqlInitializationProperties();

    @Test
    void 초기화하는_경우_두_계정의_사용자와_비밀번호를_분리해야_한다() {
        app.setUsername("have_app");
        app.setPassword("app-fixture");
        initialization.setMode(DatabaseInitializationMode.ALWAYS);
        assertThrows(IllegalStateException.class, () -> JdbcDataSourceConfiguration.validateCredentials(app, initialization));

        initialization.setUsername("have_app");
        initialization.setPassword("init-fixture");
        assertThrows(IllegalStateException.class, () -> JdbcDataSourceConfiguration.validateCredentials(app, initialization));

        initialization.setUsername("have_init");
        initialization.setPassword("app-fixture");
        assertThrows(IllegalStateException.class, () -> JdbcDataSourceConfiguration.validateCredentials(app, initialization));

        initialization.setPassword("init-fixture");
        assertDoesNotThrow(() -> JdbcDataSourceConfiguration.validateCredentials(app, initialization));
    }

    @Test
    void 초기화를_끄면_앱_계정만_사용할_수_있다() {
        initialization.setMode(DatabaseInitializationMode.NEVER);
        assertThrows(IllegalStateException.class, () -> JdbcDataSourceConfiguration.validateCredentials(app, initialization));

        app.setUsername("have_app");
        app.setPassword("app-fixture");
        assertDoesNotThrow(() -> JdbcDataSourceConfiguration.validateCredentials(app, initialization));
    }
}
