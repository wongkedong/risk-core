package com.risk.platform.meta.mapper.mysql;

import org.apache.ibatis.annotations.Param;

/**
 * MySQL 系统参数 Mapper（sys_config 读写）。
 */
public interface SysConfigMapper {

    String findConfigValue(@Param("configKey") String configKey);

    int updateConfigValue(@Param("configKey") String configKey, @Param("configValue") String configValue);
}
