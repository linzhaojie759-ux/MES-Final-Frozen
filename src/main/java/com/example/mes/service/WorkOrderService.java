package com.example.mes.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.example.mes.common.BusinessException;
import com.example.mes.entity.WorkOrder;
import com.example.mes.mapper.WorkOrderMapper;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class WorkOrderService {
    private final WorkOrderMapper mapper;
    public WorkOrderService(WorkOrderMapper mapper) { this.mapper = mapper; }
    public List<WorkOrder> list() { return mapper.selectList(null); }
    public WorkOrder get(Long id) { WorkOrder e=mapper.selectById(id); if(e==null) throw new BusinessException("工单不存在"); return e; }
    public WorkOrder create(WorkOrder e) { if(e.getWorkOrderNo()==null || e.getWorkOrderNo().isBlank()) throw new BusinessException("工单编号不能为空"); mapper.insert(e); return e; }
    public WorkOrder update(Long id, WorkOrder e) { get(id); e.setId(id); mapper.updateById(e); return get(id); }
    public void delete(Long id) { get(id); mapper.deleteById(id); }
}
