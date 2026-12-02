package com.example.mes.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.mes.entity.WorkOrder;
import org.apache.ibatis.annotations.Select;

public interface WorkOrderMapper extends BaseMapper<WorkOrder> {
    @Select("SELECT * FROM mes_work_order WHERE id = #{id} FOR UPDATE")
    WorkOrder lock(Long id);
}
