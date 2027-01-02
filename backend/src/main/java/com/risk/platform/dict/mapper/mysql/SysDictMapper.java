package com.risk.platform.dict.mapper.mysql;

import com.risk.platform.dict.entity.SysDictEntity;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * MySQL 数据字典 Mapper（sys_dict 只读查询 + 管理写操作，白名单 SQL 见 SysDictMapper.xml）。
 */
public interface SysDictMapper {

    List<SysDictEntity> selectEnabledAll();

    List<SysDictEntity> selectPage(@Param("dictType") String dictType,
                                   @Param("offset") int offset,
                                   @Param("size") int size);

    long countByType(@Param("dictType") String dictType);

    SysDictEntity findById(@Param("id") Long id);

    int insert(SysDictEntity entity);

    int update(SysDictEntity entity);

    int deleteById(@Param("id") Long id);
}
