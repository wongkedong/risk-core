package com.risk;

import com.zaxxer.hikari.HikariDataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "risk.datasource.mysql.jdbc-url=jdbc:h2:mem:risk_mvp_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "risk.datasource.mysql.driver-class-name=org.h2.Driver",
        "risk.datasource.mysql.username=sa",
        "risk.datasource.mysql.password=",
        "risk.datasource.clickhouse.jdbc-url=jdbc:ch://127.0.0.1:1/default",
        "risk.datasource.clickhouse.connection-timeout=1000",
        "logging.level.com.clickhouse=OFF"
})
@AutoConfigureMockMvc
class RiskCoreApplicationTests {

    @Autowired
    private ApplicationContext context;

    @Autowired
    @Qualifier("mysqlDs")
    private DataSource mysqlDs;

    @Autowired
    @Qualifier("ckDs")
    private DataSource ckDs;

    @Autowired
    @Qualifier("mysqlSqlSessionFactory")
    private SqlSessionFactory mysqlSqlSessionFactory;

    @Autowired
    @Qualifier("ckSqlSessionFactory")
    private SqlSessionFactory ckSqlSessionFactory;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void contextLoadsWithIsolatedDualDataSources() {
        assertNotNull(context);
        assertNotSame(mysqlDs, ckDs);
        assertSame(mysqlDs, context.getBean(DataSource.class), "mysqlDs 必须为 @Primary 数据源");

        HikariDataSource mysqlPool = (HikariDataSource) mysqlDs;
        HikariDataSource ckPool = (HikariDataSource) ckDs;
        assertEquals("mysql-pool", mysqlPool.getPoolName());
        assertEquals("ck-pool", ckPool.getPoolName());
        assertTrue(mysqlPool.getJdbcUrl().startsWith("jdbc:h2:mem:risk_mvp_test"));

        String ckUrl = ckPool.getJdbcUrl();
        assertTrue(ckUrl.contains("readonly=1"), ckUrl);
        assertTrue(ckUrl.contains("max_execution_time=15"), ckUrl);
        assertTrue(ckUrl.contains("max_result_rows=50000"), ckUrl);
        assertTrue(ckUrl.contains("socket_timeout=20000"), ckUrl);

        assertNotSame(mysqlSqlSessionFactory, ckSqlSessionFactory);
        assertTrue(mysqlSqlSessionFactory.getConfiguration().isMapUnderscoreToCamelCase());
        assertTrue(ckSqlSessionFactory.getConfiguration().isMapUnderscoreToCamelCase());
    }

    @Test
    void healthEndpointReportsMysqlUpAndClickHouseDownWhenCkUnavailable() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DOWN"))
                .andExpect(jsonPath("$.mysql.status").value("UP"))
                .andExpect(jsonPath("$.mysql.error").doesNotExist())
                .andExpect(jsonPath("$.clickhouse.status").value("DOWN"))
                .andExpect(jsonPath("$.clickhouse.error").isNotEmpty());
    }
}
