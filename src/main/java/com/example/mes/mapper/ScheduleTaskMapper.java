package com.example.mes.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.mes.entity.ScheduleTask;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface ScheduleTaskMapper extends BaseMapper<ScheduleTask> {
    @Select("SELECT * FROM mes_schedule_task WHERE id = #{id} FOR UPDATE")
    ScheduleTask lockById(@Param("id") Long id);
}
