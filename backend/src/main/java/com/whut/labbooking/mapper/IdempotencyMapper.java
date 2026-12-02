package com.whut.labbooking.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.whut.labbooking.entity.Idempotency;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface IdempotencyMapper extends BaseMapper<Idempotency> {
}
