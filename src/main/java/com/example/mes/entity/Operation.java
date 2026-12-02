package com.example.mes.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@TableName("mes_operation")
public class Operation {
    @TableId(type = IdType.AUTO) private Long id;
    private Long workOrderId;
    private String operationCode;
    private String operationName;
    private Integer sequenceNo;
    private Long predecessorOperationId;
    private String requiredEquipmentType;
    private BigDecimal standardMinutes;
    private String status;
    private LocalDateTime createdAt;
    public Long getId(){return id;} public void setId(Long v){id=v;}
    public Long getWorkOrderId(){return workOrderId;} public void setWorkOrderId(Long v){workOrderId=v;}
    public String getOperationCode(){return operationCode;} public void setOperationCode(String v){operationCode=v;}
    public String getOperationName(){return operationName;} public void setOperationName(String v){operationName=v;}
    public Integer getSequenceNo(){return sequenceNo;} public void setSequenceNo(Integer v){sequenceNo=v;}
    public Long getPredecessorOperationId(){return predecessorOperationId;} public void setPredecessorOperationId(Long v){predecessorOperationId=v;}
    public String getRequiredEquipmentType(){return requiredEquipmentType;} public void setRequiredEquipmentType(String v){requiredEquipmentType=v;}
    public BigDecimal getStandardMinutes(){return standardMinutes;} public void setStandardMinutes(BigDecimal v){standardMinutes=v;}
    public String getStatus(){return status;} public void setStatus(String v){status=v;}
    public LocalDateTime getCreatedAt(){return createdAt;} public void setCreatedAt(LocalDateTime v){createdAt=v;}
}
