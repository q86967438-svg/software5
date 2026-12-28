package com.eldercare.common;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface StatusMapper {
    @Select("SELECT 1")
    int ping();
}
