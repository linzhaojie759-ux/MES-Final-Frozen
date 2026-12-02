package com.example.mes.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.mes.entity.Equipment;
import java.util.List;
import org.apache.ibatis.annotations.Select;

public interface EquipmentMapper extends BaseMapper<Equipment> {
    @Select("SELECT * FROM mes_equipment ORDER BY id FOR UPDATE")
    List<Equipment> lockAll();
}
