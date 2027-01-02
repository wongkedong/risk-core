package com.risk.platform.audit.mapper.mysql;

import com.risk.platform.audit.entity.SysAuditLogEntity;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 审计日志 MySQL Mapper（仅插入与只读分页查询，严禁修改/删除）。
 */
public interface SysAuditLogMapper {

    int insert(SysAuditLogEntity entity);

    long countLogs(@Param("startTime") LocalDateTime startTime,
                   @Param("endTime") LocalDateTime endTime,
                   @Param("username") String username,
                   @Param("category") String category,
                   @Param("onlySlow") boolean onlySlow,
                   @Param("onlyFailed") boolean onlyFailed);

    List<SysAuditLogEntity> selectLogs(@Param("startTime") LocalDateTime startTime,
                                       @Param("endTime") LocalDateTime endTime,
                                       @Param("username") String username,
                                       @Param("category") String category,
                                       @Param("onlySlow") boolean onlySlow,
                                       @Param("onlyFailed") boolean onlyFailed,
                                       @Param("offset") int offset,
                                       @Param("size") int size);
}
