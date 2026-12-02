package com.example.mes.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.example.mes.common.BusinessException;
import com.example.mes.entity.Operation;
import com.example.mes.mapper.OperationMapper;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class OperationService {
    private final OperationMapper mapper;
    public OperationService(OperationMapper mapper) { this.mapper = mapper; }
    public List<Operation> list() { return mapper.selectList(null); }
    public Operation get(Long id) { Operation e=mapper.selectById(id); if(e==null) throw new BusinessException("工序不存在"); return e; }
    public Operation create(Operation e) { if(e.getWorkOrderId()==null || e.getSequenceNo()==null) throw new BusinessException("工单ID和工序顺序不能为空"); mapper.insert(e); return e; }
    public Operation update(Long id, Operation e) { get(id); e.setId(id); mapper.updateById(e); return get(id); }
    public void delete(Long id) { get(id); mapper.deleteById(id); }
}
