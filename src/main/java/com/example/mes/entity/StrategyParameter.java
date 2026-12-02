package com.example.mes.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.LocalDateTime;

@TableName("mes_strategy_parameter")
public class StrategyParameter {
    @TableId(type = IdType.AUTO) private Long id;
    private Long taskId;
    private String parameterKey;
    private String parameterValue;
    private String description;
    private LocalDateTime createdAt;
    public Long getId(){return id;} public void setId(Long v){id=v;}
    public Long getTaskId(){return taskId;} public void setTaskId(Long v){taskId=v;}
    public String getParameterKey(){return parameterKey;} public void setParameterKey(String v){parameterKey=v;}
    public String getParameterValue(){return parameterValue;} public void setParameterValue(String v){parameterValue=v;}
    public String getDescription(){return description;} public void setDescription(String v){description=v;}
    public LocalDateTime getCreatedAt(){return createdAt;} public void setCreatedAt(LocalDateTime v){createdAt=v;}
}
