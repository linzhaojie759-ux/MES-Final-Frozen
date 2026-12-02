package com.example.mes.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;

public class ScheduleTaskRequest {
    @NotBlank(message = "策略类型不能为空")
    private String strategyType;

    @NotEmpty(message = "工单范围不能为空")
    private List<@NotNull(message = "工单ID不能为空") Long> workOrderIds;

    private Map<String, Object> parameters;

    public String getStrategyType(){return strategyType;}
    public void setStrategyType(String v){strategyType=v;}
    public List<Long> getWorkOrderIds(){return workOrderIds;}
    public void setWorkOrderIds(List<Long> v){workOrderIds=v;}
    public Map<String,Object> getParameters(){return parameters;}
    public void setParameters(Map<String,Object> v){parameters=v;}
}
