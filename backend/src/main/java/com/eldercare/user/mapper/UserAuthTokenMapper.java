package com.eldercare.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eldercare.user.entity.UserAuthToken;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserAuthTokenMapper extends BaseMapper<UserAuthToken> {
}