package com.risk.platform.health;

import com.risk.platform.audit.AuditLog;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T4D-1-2：/api/health 正常/降级响应、短超时探活、不触发审计且零敏感信息泄露。
 */
class HealthControllerTest {

    @Test
    void returnsUpWhenBothDataSourcesReachable() throws Exception {
        DataSource mysql = reachableDataSource();
        DataSource clickhouse = reachableDataSource();
        MockMvc mockMvc = mockMvc(new HealthController(mysql, clickhouse));

        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.mysql").value("UP"))
                .andExpect(jsonPath("$.clickhouse").value("UP"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());

        verifyQueryTimeout(mysql);
        verifyQueryTimeout(clickhouse);
    }

    @Test
    void returns503DownWithoutSensitiveDetailsWhenMysqlFails() throws Exception {
        DataSource mysql = unreachableDataSource(
                "jdbc:mysql://secret-mysql-host:3306/risk_mvp?user=root&password=super-secret-pwd");
        DataSource clickhouse = reachableDataSource();
        MockMvc mockMvc = mockMvc(new HealthController(mysql, clickhouse));

        MvcResult result = mockMvc.perform(get("/api/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("DOWN"))
                .andExpect(jsonPath("$.mysql").value("DOWN"))
                .andExpect(jsonPath("$.clickhouse").value("UP"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.error").doesNotExist())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertSanitized(body);
    }

    @Test
    void returns503DownWithoutSensitiveDetailsWhenClickHouseFails() throws Exception {
        DataSource mysql = reachableDataSource();
        DataSource clickhouse = unreachableDataSource(
                "jdbc:ch://ck-secret-host:8123/default?password=ck-super-secret");
        MockMvc mockMvc = mockMvc(new HealthController(mysql, clickhouse));

        MvcResult result = mockMvc.perform(get("/api/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("DOWN"))
                .andExpect(jsonPath("$.mysql").value("UP"))
                .andExpect(jsonPath("$.clickhouse").value("DOWN"))
                .andReturn();

        assertSanitized(result.getResponse().getContentAsString());
    }

    @Test
    void healthEndpointIsNotAudited() throws Exception {
        assertNull(HealthController.class.getMethod("health").getAnnotation(AuditLog.class),
                "健康探针不得标注 @AuditLog，避免刷爆审计表");
    }

    @Test
    void dtoCarriesTimestampAndStronglyTypedStatuses() {
        Instant now = Instant.now();
        HealthStatusDto dto = new HealthStatusDto("UP", "UP", "UP", now);
        assertNotNull(dto.timestamp());
        assertTrue("UP".equals(dto.status()));
    }

    private static MockMvc mockMvc(HealthController controller) {
        return MockMvcBuilders.standaloneSetup(controller).build();
    }

    private static void assertSanitized(String body) {
        assertTrue(!body.contains("secret"), body);
        assertTrue(!body.contains("password"), body);
        assertTrue(!body.contains("jdbc:"), body);
        assertTrue(!body.contains("SQLException"), body);
        assertTrue(!body.contains("stackTrace"), body);
    }

    private static DataSource reachableDataSource() throws SQLException {
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        Statement statement = mock(Statement.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.createStatement()).thenReturn(statement);
        when(statement.execute("SELECT 1")).thenReturn(true);
        return dataSource;
    }

    private static DataSource unreachableDataSource(String message) throws SQLException {
        DataSource dataSource = mock(DataSource.class);
        when(dataSource.getConnection()).thenThrow(new SQLException(message));
        return dataSource;
    }

    private static void verifyQueryTimeout(DataSource dataSource) throws SQLException {
        Connection connection = dataSource.getConnection();
        Statement statement = connection.createStatement();
        verify(statement).setQueryTimeout(3);
        verify(statement).execute("SELECT 1");
    }
}
