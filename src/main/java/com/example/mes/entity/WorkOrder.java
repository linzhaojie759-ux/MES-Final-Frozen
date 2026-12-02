package com.example.mes.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@TableName("mes_work_order")
public class WorkOrder {
    @TableId(type = IdType.AUTO) private Long id;
    private String workOrderNo;
    private String productCode;
    private Integer quantity;
    private Integer priority;
    private LocalDateTime dueTime;
    private Integer materialReady;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    public Long getId(){return id;} public void setId(Long v){id=v;}
    public String getWorkOrderNo(){return workOrderNo;} public void setWorkOrderNo(String v){workOrderNo=v;}
    public String getProductCode(){return productCode;} public void setProductCode(String v){productCode=v;}
    public Integer getQuantity(){return quantity;} public void setQuantity(Integer v){quantity=v;}
    public Integer getPriority(){return priority;} public void setPriority(Integer v){priority=v;}
    public LocalDateTime getDueTime(){return dueTime;} public void setDueTime(LocalDateTime v){dueTime=v;}
    public Integer getMaterialReady(){return materialReady;} public void setMaterialReady(Integer v){materialReady=v;}
    public String getStatus(){return status;} public void setStatus(String v){status=v;}
    public LocalDateTime getCreatedAt(){return createdAt;} public void setCreatedAt(LocalDateTime v){createdAt=v;}
    public LocalDateTime getUpdatedAt(){return updatedAt;} public void setUpdatedAt(LocalDateTime v){updatedAt=v;}
}
