package com.example.mes.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.LocalDateTime;

@TableName("mes_production_order")
public class ProductionOrder {
    @TableId(type = IdType.AUTO)
    public Long id;
    public String orderNo;
    public String productCode;
    public Integer quantity;
    public LocalDateTime dueTime;
    public String status;
}
