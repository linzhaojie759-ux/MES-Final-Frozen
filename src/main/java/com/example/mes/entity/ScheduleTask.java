package com.example.mes.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.LocalDateTime;

@TableName("mes_schedule_task")
public class ScheduleTask {
    @TableId(type = IdType.AUTO) private Long id;
    private String taskNo;
    private String strategyType;
    private String workOrderIds;
    private String paramsSnapshot;
    private String status;
    private String submitMessage;
    private LocalDateTime createdAt;
    public Long getId(){return id;} public void setId(Long v){id=v;}
    public String getTaskNo(){return taskNo;} public void setTaskNo(String v){taskNo=v;}
    public String getStrategyType(){return strategyType;} public void setStrategyType(String v){strategyType=v;}
    public String getWorkOrderIds(){return workOrderIds;} public void setWorkOrderIds(String v){workOrderIds=v;}
    public String getParamsSnapshot(){return paramsSnapshot;} public void setParamsSnapshot(String v){paramsSnapshot=v;}
    public String getStatus(){return status;} public void setStatus(String v){status=v;}
    public String getSubmitMessage(){return submitMessage;} public void setSubmitMessage(String v){submitMessage=v;}
    public LocalDateTime getCreatedAt(){return createdAt;} public void setCreatedAt(LocalDateTime v){createdAt=v;}
}
