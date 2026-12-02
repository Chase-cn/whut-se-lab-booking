package com.whut.labbooking.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.whut.labbooking.entity.AuditLog;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface AuditLogMapper extends BaseMapper<AuditLog> {
}
