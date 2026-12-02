package com.example.mes.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.LocalTime;

@TableName("mes_shift")
public class Shift {
    @TableId(type = IdType.AUTO) private Long id;
    private String shiftCode;
    private String shiftName;
    private LocalTime startTime;
    private LocalTime endTime;
    private Integer enabled;
    public Long getId(){return id;} public void setId(Long v){id=v;}
    public String getShiftCode(){return shiftCode;} public void setShiftCode(String v){shiftCode=v;}
    public String getShiftName(){return shiftName;} public void setShiftName(String v){shiftName=v;}
    public LocalTime getStartTime(){return startTime;} public void setStartTime(LocalTime v){startTime=v;}
    public LocalTime getEndTime(){return endTime;} public void setEndTime(LocalTime v){endTime=v;}
    public Integer getEnabled(){return enabled;} public void setEnabled(Integer v){enabled=v;}
}
