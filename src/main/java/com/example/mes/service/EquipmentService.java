package com.example.mes.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.example.mes.common.BusinessException;
import com.example.mes.entity.Equipment;
import com.example.mes.mapper.EquipmentMapper;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class EquipmentService {
    private final EquipmentMapper mapper;
    public EquipmentService(EquipmentMapper mapper) { this.mapper = mapper; }
    public List<Equipment> list() { return mapper.selectList(null); }
    public Equipment get(Long id) { Equipment e=mapper.selectById(id); if(e==null) throw new BusinessException("设备不存在"); return e; }
    public Equipment create(Equipment e) { if(e.getEquipmentCode()==null || e.getEquipmentCode().isBlank()) throw new BusinessException("设备编号不能为空"); mapper.insert(e); return e; }
    public Equipment update(Long id, Equipment e) { get(id); e.setId(id); mapper.updateById(e); return get(id); }
    public void delete(Long id) { get(id); mapper.deleteById(id); }
}
