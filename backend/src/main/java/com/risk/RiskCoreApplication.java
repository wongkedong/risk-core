package com.risk;

import org.mybatis.spring.boot.autoconfigure.MybatisAutoConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;

/**
 * Risk Analytics MVP 启动类。
 * 排除单数据源自动配置，由 MysqlDataSourceConfig / ClickHouseDataSourceConfig 显式装配双数据源。
 */
@SpringBootApplication(exclude = {
        DataSourceAutoConfiguration.class,
        MybatisAutoConfiguration.class
})
public class RiskCoreApplication {

    public static void main(String[] args) {
        SpringApplication.run(RiskCoreApplication.class, args);
    }
}
