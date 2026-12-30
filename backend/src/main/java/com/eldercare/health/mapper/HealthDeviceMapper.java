package com.eldercare.health.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eldercare.health.entity.HealthDevice;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface HealthDeviceMapper extends BaseMapper<HealthDevice> {
}