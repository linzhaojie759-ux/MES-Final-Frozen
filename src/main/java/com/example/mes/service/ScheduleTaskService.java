package com.example.mes.service;

import com.example.mes.common.BusinessException;
import com.example.mes.dto.ScheduleTaskRequest;
import com.example.mes.dto.StrategyOptions;
import com.example.mes.entity.StrategyParameter;
import com.example.mes.mapper.StrategyParameterMapper;
import com.example.mes.entity.ScheduleTask;
import com.example.mes.entity.WorkOrder;
import com.example.mes.mapper.ScheduleTaskMapper;
import com.example.mes.mapper.WorkOrderMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ScheduleTaskService {
    private final ScheduleTaskMapper taskMapper;
    private final WorkOrderMapper workOrderMapper;
    private final ObjectMapper objectMapper;
    private final StrategyParameterMapper parameterMapper;

    public ScheduleTaskService(ScheduleTaskMapper taskMapper, WorkOrderMapper workOrderMapper,
                               ObjectMapper objectMapper, StrategyParameterMapper parameterMapper) {
        this.taskMapper = taskMapper;
        this.workOrderMapper = workOrderMapper;
        this.objectMapper = objectMapper;
        this.parameterMapper = parameterMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public ScheduleTask submit(ScheduleTaskRequest request) {
        if (!"PRIORITY_EDD_SPT".equals(request.getStrategyType())) {
            throw new BusinessException("当前实验策略类型应为 PRIORITY_EDD_SPT");
        }
        List<Long> ids = request.getWorkOrderIds().stream().distinct().toList();
        if (ids.size() != request.getWorkOrderIds().size()) {
            throw new BusinessException("工单ID不能重复");
        }
        StrategyOptions options = StrategyOptions.from(request.getParameters());
        for (Long id : ids) {
            WorkOrder order = workOrderMapper.selectById(id);
            if (order == null) throw new BusinessException("工单不存在，ID=" + id);
            if (options.materialReadyRequired() && (order.getMaterialReady() == null || order.getMaterialReady() != 1)) {
                throw new BusinessException("工单物料未齐套，不能提交排产，工单ID=" + id);
            }
        }
        try {
            ScheduleTask task = new ScheduleTask();
            task.setTaskNo("SCH-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase());
            task.setStrategyType(request.getStrategyType());
            task.setWorkOrderIds(objectMapper.writeValueAsString(ids));
            Map<String, Object> params = options.asMap();
            task.setParamsSnapshot(objectMapper.writeValueAsString(params));
            task.setStatus("SUBMITTED");
            task.setSubmitMessage("任务已接收，等待实验三排产算法执行");
            task.setCreatedAt(LocalDateTime.now());
            taskMapper.insert(task);
            for (Map.Entry<String,Object> entry : params.entrySet()) {
                StrategyParameter p = new StrategyParameter();
                p.setTaskId(task.getId()); p.setParameterKey(entry.getKey());
                p.setParameterValue(String.valueOf(entry.getValue()));
                p.setDescription("任务策略快照"); p.setCreatedAt(LocalDateTime.now());
                parameterMapper.insert(p);
            }
            return task;
        } catch (JsonProcessingException e) {
            throw new BusinessException("排产参数序列化失败");
        }
    }

    public List<ScheduleTask> list() {
        return taskMapper.selectList(null);
    }
}
