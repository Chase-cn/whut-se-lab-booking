package com.whut.labbooking.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.whut.labbooking.entity.User;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserMapper extends BaseMapper<User> {
}
