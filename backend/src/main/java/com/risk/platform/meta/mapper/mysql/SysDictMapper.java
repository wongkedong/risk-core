package com.risk.platform.meta.mapper.mysql;

import com.risk.platform.meta.dto.DictItemDto;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * MySQL 静态字典 Mapper（sys_dict 只读）。
 */
public interface SysDictMapper {

    List<DictItemDto> findEnabledByType(@Param("dictType") String dictType);
}
