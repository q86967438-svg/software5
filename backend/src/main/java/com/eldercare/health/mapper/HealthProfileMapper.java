package com.eldercare.health.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eldercare.health.entity.HealthProfile;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface HealthProfileMapper extends BaseMapper<HealthProfile> {
}