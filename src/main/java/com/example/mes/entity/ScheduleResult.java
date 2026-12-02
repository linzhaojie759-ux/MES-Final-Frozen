package com.example.mes.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.LocalDateTime;

@TableName("mes_schedule_result")
public class ScheduleResult {
    @TableId(type = IdType.AUTO) private Long id;
    private Long taskId;
    private String resultStatus;
    private Integer scheduledCount;
    private Integer unscheduledCount;
    private String summary;
    private LocalDateTime createdAt;
    public Long getId(){return id;} public void setId(Long v){id=v;}
    public Long getTaskId(){return taskId;} public void setTaskId(Long v){taskId=v;}
    public String getResultStatus(){return resultStatus;} public void setResultStatus(String v){resultStatus=v;}
    public Integer getScheduledCount(){return scheduledCount;} public void setScheduledCount(Integer v){scheduledCount=v;}
    public Integer getUnscheduledCount(){return unscheduledCount;} public void setUnscheduledCount(Integer v){unscheduledCount=v;}
    public String getSummary(){return summary;} public void setSummary(String v){summary=v;}
    public LocalDateTime getCreatedAt(){return createdAt;} public void setCreatedAt(LocalDateTime v){createdAt=v;}
}
