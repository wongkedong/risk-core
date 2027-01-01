package com.risk.platform.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;

/**
 * 双数据源连通性探针：各自执行 SELECT 1（3 秒超时保护），CK 不可达时不影响应用启动。
 */
@RestController
public class HealthController {

    private static final int PROBE_TIMEOUT_SECONDS = 3;
    private static final int MAX_ERROR_LENGTH = 300;

    private final DataSource mysqlDataSource;
    private final DataSource ckDataSource;

    public HealthController(@Qualifier("mysqlDs") DataSource mysqlDs,
                            @Qualifier("ckDs") DataSource ckDs) {
        this.mysqlDataSource = mysqlDs;
        this.ckDataSource = ckDs;
    }

    @GetMapping("/api/health")
    public HealthStatusDto health() {
        HealthStatusDto.ComponentHealth mysql = probe(mysqlDataSource);
        HealthStatusDto.ComponentHealth clickhouse = probe(ckDataSource);
        boolean allUp = "UP".equals(mysql.status()) && "UP".equals(clickhouse.status());
        return new HealthStatusDto(allUp ? "UP" : "DOWN", mysql, clickhouse);
    }

    private HealthStatusDto.ComponentHealth probe(DataSource dataSource) {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.setQueryTimeout(PROBE_TIMEOUT_SECONDS);
            statement.execute("SELECT 1");
            return new HealthStatusDto.ComponentHealth("UP", null);
        } catch (Exception ex) {
            return new HealthStatusDto.ComponentHealth("DOWN", summarize(ex));
        }
    }

    private String summarize(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getMessage();
        String summary = root.getClass().getSimpleName() + (message == null ? "" : ": " + message);
        return summary.length() > MAX_ERROR_LENGTH ? summary.substring(0, MAX_ERROR_LENGTH) : summary;
    }
}
