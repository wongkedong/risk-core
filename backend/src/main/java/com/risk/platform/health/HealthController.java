package com.risk.platform.health;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;

/**
 * 受控只读健康探针：匿名可访问，分别对 MySQL 与 ClickHouse 执行轻量 SELECT 1，
 * 任一不可用返回 HTTP 503 与 DOWN，不向响应体暴露异常详情或连接串。
 */
@RestController
public class HealthController {

    private static final Logger log = LoggerFactory.getLogger(HealthController.class);
    private static final String STATUS_UP = "UP";
    private static final String STATUS_DOWN = "DOWN";
    private static final int PROBE_TIMEOUT_SECONDS = 3;

    private final DataSource mysqlDataSource;
    private final DataSource ckDataSource;

    public HealthController(@Qualifier("mysqlDs") DataSource mysqlDs,
                            @Qualifier("ckDs") DataSource ckDs) {
        this.mysqlDataSource = mysqlDs;
        this.ckDataSource = ckDs;
    }

    @GetMapping("/api/health")
    public ResponseEntity<HealthStatusDto> health() {
        boolean mysqlUp = probe("mysql", mysqlDataSource);
        boolean clickhouseUp = probe("clickhouse", ckDataSource);
        boolean allUp = mysqlUp && clickhouseUp;
        HealthStatusDto body = new HealthStatusDto(
                allUp ? STATUS_UP : STATUS_DOWN,
                mysqlUp ? STATUS_UP : STATUS_DOWN,
                clickhouseUp ? STATUS_UP : STATUS_DOWN,
                Instant.now());
        return ResponseEntity.status(allUp ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE)
                .body(body);
    }

    private boolean probe(String component, DataSource dataSource) {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.setQueryTimeout(PROBE_TIMEOUT_SECONDS);
            statement.execute("SELECT 1");
            return true;
        } catch (Exception ex) {
            log.warn("Health probe failed: component={} error={}", component, ex.getClass().getSimpleName());
            return false;
        }
    }
}
