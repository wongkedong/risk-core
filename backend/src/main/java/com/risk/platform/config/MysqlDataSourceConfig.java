package com.risk.platform.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import javax.sql.DataSource;

/**
 * MySQL 读写数据源（mysqlDs）配置：负责配置/主数据，是全局 @Primary 数据源。
 */
@Configuration
@MapperScan(basePackages = "com.risk.**.mapper.mysql", sqlSessionFactoryRef = "mysqlSqlSessionFactory")
public class MysqlDataSourceConfig {

    private static final String MYSQL_MAPPER_LOCATIONS = "classpath*:mapper/mysql/**/*.xml";

    @Bean(name = "mysqlDs")
    @Primary
    public DataSource mysqlDs(
            @Value("${risk.datasource.mysql.jdbc-url}") String jdbcUrl,
            @Value("${risk.datasource.mysql.username}") String username,
            @Value("${risk.datasource.mysql.password}") String password,
            @Value("${risk.datasource.mysql.driver-class-name:com.mysql.cj.jdbc.Driver}") String driverClassName,
            @Value("${risk.datasource.mysql.pool-name:mysql-pool}") String poolName,
            @Value("${risk.datasource.mysql.maximum-pool-size:10}") int maximumPoolSize,
            @Value("${risk.datasource.mysql.minimum-idle:2}") int minimumIdle,
            @Value("${risk.datasource.mysql.connection-timeout:3000}") long connectionTimeout) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(jdbcUrl);
        config.setUsername(username);
        config.setPassword(password);
        config.setDriverClassName(driverClassName);
        config.setPoolName(poolName);
        config.setMaximumPoolSize(maximumPoolSize);
        config.setMinimumIdle(minimumIdle);
        config.setConnectionTimeout(connectionTimeout);
        return new HikariDataSource(config);
    }

    @Bean(name = "mysqlSqlSessionFactory")
    @Primary
    public SqlSessionFactory mysqlSqlSessionFactory(@Qualifier("mysqlDs") DataSource mysqlDs) throws Exception {
        SqlSessionFactoryBean factoryBean = new SqlSessionFactoryBean();
        factoryBean.setDataSource(mysqlDs);
        Resource[] mapperLocations =
                new PathMatchingResourcePatternResolver().getResources(MYSQL_MAPPER_LOCATIONS);
        if (mapperLocations.length > 0) {
            factoryBean.setMapperLocations(mapperLocations);
        }
        org.apache.ibatis.session.Configuration configuration = new org.apache.ibatis.session.Configuration();
        configuration.setMapUnderscoreToCamelCase(true);
        factoryBean.setConfiguration(configuration);
        return factoryBean.getObject();
    }
}
