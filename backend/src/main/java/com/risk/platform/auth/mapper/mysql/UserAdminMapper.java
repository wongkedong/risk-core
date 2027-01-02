package com.risk.platform.auth.mapper.mysql;

import com.risk.platform.auth.entity.SysUser;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 管理端用户与组合授权 MyBatis Mapper（仅限 platform.auth 使用，白名单 SQL）。
 */
public interface UserAdminMapper {

    long countUsers(@Param("keyword") String keyword,
                    @Param("roleCode") String roleCode,
                    @Param("enabled") Integer enabled);

    List<SysUser> selectUsers(@Param("keyword") String keyword,
                              @Param("roleCode") String roleCode,
                              @Param("enabled") Integer enabled,
                              @Param("offset") int offset,
                              @Param("size") int size);

    SysUser findById(@Param("id") Long id);

    SysUser findByUsername(@Param("username") String username);

    int insertUser(SysUser user);

    int updateUser(SysUser user);

    int updatePassword(@Param("id") Long id, @Param("passwordHash") String passwordHash);

    int updateDataScope(@Param("id") Long id, @Param("dataScope") String dataScope);

    long countEnabledAdmins();

    List<String> findPortIdsByUserId(@Param("userId") Long userId);

    int deleteUserPortfolios(@Param("userId") Long userId);

    int insertUserPortfolio(@Param("userId") Long userId, @Param("portId") String portId);
}
