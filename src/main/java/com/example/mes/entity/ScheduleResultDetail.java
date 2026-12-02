package com.example.mes.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.LocalDateTime;

@TableName("mes_schedule_result_detail")
public class ScheduleResultDetail {
    @TableId(type = IdType.AUTO) private Long id;
    private Long resultId;
    private Long workOrderId;
    private Long operationId;
    private Long equipmentId;
    private LocalDateTime plannedStart;
    private LocalDateTime plannedEnd;
    private String detailStatus;
    private String conflictReason;
    public Long getId(){return id;} public void setId(Long v){id=v;}
    public Long getResultId(){return resultId;} public void setResultId(Long v){resultId=v;}
    public Long getWorkOrderId(){return workOrderId;} public void setWorkOrderId(Long v){workOrderId=v;}
    public Long getOperationId(){return operationId;} public void setOperationId(Long v){operationId=v;}
    public Long getEquipmentId(){return equipmentId;} public void setEquipmentId(Long v){equipmentId=v;}
    public LocalDateTime getPlannedStart(){return plannedStart;} public void setPlannedStart(LocalDateTime v){plannedStart=v;}
    public LocalDateTime getPlannedEnd(){return plannedEnd;} public void setPlannedEnd(LocalDateTime v){plannedEnd=v;}
    public String getDetailStatus(){return detailStatus;} public void setDetailStatus(String v){detailStatus=v;}
    public String getConflictReason(){return conflictReason;} public void setConflictReason(String v){conflictReason=v;}
}
