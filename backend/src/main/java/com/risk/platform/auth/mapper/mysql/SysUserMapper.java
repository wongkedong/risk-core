package com.risk.platform.auth.mapper.mysql;

import com.risk.platform.auth.entity.SysUser;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * MySQL 用户与组合授权 Mapper（仅限 platform.auth 使用）。
 */
public interface SysUserMapper {

    SysUser findByUsername(@Param("username") String username);

    List<String> findPortIdsByUserId(@Param("userId") Long userId);
}
