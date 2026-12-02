package com.example.mes.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.LocalDateTime;

@TableName("mes_equipment")
public class Equipment {
    @TableId(type = IdType.AUTO) private Long id;
    private String equipmentCode;
    private String equipmentName;
    private String equipmentType;
    private String status;
    private LocalDateTime availableFrom;
    private LocalDateTime availableTo;
    public Long getId(){return id;} public void setId(Long v){id=v;}
    public String getEquipmentCode(){return equipmentCode;} public void setEquipmentCode(String v){equipmentCode=v;}
    public String getEquipmentName(){return equipmentName;} public void setEquipmentName(String v){equipmentName=v;}
    public String getEquipmentType(){return equipmentType;} public void setEquipmentType(String v){equipmentType=v;}
    public String getStatus(){return status;} public void setStatus(String v){status=v;}
    public LocalDateTime getAvailableFrom(){return availableFrom;} public void setAvailableFrom(LocalDateTime v){availableFrom=v;}
    public LocalDateTime getAvailableTo(){return availableTo;} public void setAvailableTo(LocalDateTime v){availableTo=v;}
}
