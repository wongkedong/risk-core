package com.risk.platform.config;

import com.risk.platform.ck.CkSlowQueryInterceptor;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import javax.sql.DataSource;
import java.util.regex.Pattern;

/**
 * ClickHouse 只读数据源（ckDs）配置：仅用于业务分析查询，附加只读/超时/行数兜底参数。
 */
@Configuration
@MapperScan(basePackages = "com.risk.**.mapper.ck", sqlSessionFactoryRef = "ckSqlSessionFactory")
public class ClickHouseDataSourceConfig {

    private static final String CK_MAPPER_LOCATIONS = "classpath*:mapper/ck/**/*.xml";

    @Bean(name = "ckDs")
    public DataSource ckDs(
            @Value("${risk.datasource.clickhouse.jdbc-url}") String jdbcUrl,
            @Value("${risk.datasource.clickhouse.username}") String username,
            @Value("${risk.datasource.clickhouse.password:}") String password,
            @Value("${risk.datasource.clickhouse.driver-class-name:com.clickhouse.jdbc.ClickHouseDriver}")
            String driverClassName,
            @Value("${risk.datasource.clickhouse.pool-name:ck-pool}") String poolName,
            @Value("${risk.datasource.clickhouse.maximum-pool-size:5}") int maximumPoolSize,
            @Value("${risk.datasource.clickhouse.minimum-idle:0}") int minimumIdle,
            @Value("${risk.datasource.clickhouse.connection-timeout:3000}") long connectionTimeout,
            @Value("${risk.datasource.clickhouse.readonly:1}") String readonly,
            @Value("${risk.datasource.clickhouse.max-execution-time:15}") String maxExecutionTime,
            @Value("${risk.datasource.clickhouse.max-result-rows:50000}") String maxResultRows,
            @Value("${risk.datasource.clickhouse.socket-timeout:20000}") String socketTimeout) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(appendGuardParams(jdbcUrl, readonly, maxExecutionTime, maxResultRows, socketTimeout));
        config.setUsername(username);
        config.setPassword(password);
        config.setDriverClassName(driverClassName);
        config.setPoolName(poolName);
        config.setMaximumPoolSize(maximumPoolSize);
        config.setMinimumIdle(minimumIdle);
        config.setConnectionTimeout(connectionTimeout);
        // 允许测试 CK 暂未配置/不可达时应用正常启动，连接探测延迟到首次查询
        config.setInitializationFailTimeout(-1);
        return new HikariDataSource(config);
    }

    @Bean(name = "ckSqlSessionFactory")
    public SqlSessionFactory ckSqlSessionFactory(@Qualifier("ckDs") DataSource ckDs) throws Exception {
        SqlSessionFactoryBean factoryBean = new SqlSessionFactoryBean();
        factoryBean.setDataSource(ckDs);
        Resource[] mapperLocations =
                new PathMatchingResourcePatternResolver().getResources(CK_MAPPER_LOCATIONS);
        if (mapperLocations.length > 0) {
            factoryBean.setMapperLocations(mapperLocations);
        }
        org.apache.ibatis.session.Configuration configuration = new org.apache.ibatis.session.Configuration();
        configuration.setMapUnderscoreToCamelCase(true);
        factoryBean.setConfiguration(configuration);
        factoryBean.setPlugins(new CkSlowQueryInterceptor());
        return factoryBean.getObject();
    }

    /**
     * 为 CK JDBC URL 补齐只读、查询超时、结果行数上限与 socket 超时保护参数。
     */
    static String appendGuardParams(String baseUrl, String readonly, String maxExecutionTime,
                                    String maxResultRows, String socketTimeout) {
        StringBuilder url = new StringBuilder(baseUrl);
        char separator = baseUrl.contains("?") ? '&' : '?';
        String[][] params = {
                {"readonly", readonly},
                {"max_execution_time", maxExecutionTime},
                {"max_result_rows", maxResultRows},
                {"socket_timeout", socketTimeout}
        };
        for (String[] param : params) {
            if (!hasParam(baseUrl, param[0])) {
                url.append(separator).append(param[0]).append('=').append(param[1]);
                separator = '&';
            }
        }
        return url.toString();
    }

    private static boolean hasParam(String url, String key) {
        return Pattern.compile("(?:\\?|&)" + Pattern.quote(key) + "=").matcher(url).find();
    }
}
