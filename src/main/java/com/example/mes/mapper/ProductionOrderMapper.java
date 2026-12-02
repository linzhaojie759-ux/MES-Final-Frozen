package com.example.mes.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.mes.entity.ProductionOrder;
import org.apache.ibatis.annotations.*;

public interface ProductionOrderMapper extends BaseMapper<ProductionOrder> {
    @Select("SELECT * FROM mes_production_order WHERE id = #{id} FOR UPDATE")
    ProductionOrder lock(Long id);

    @Select("SELECT COALESCE(SUM(quantity), 0) FROM mes_work_order WHERE production_order_id = #{id}")
    long releasedQuantity(Long id);

    @Insert("""
            INSERT INTO mes_work_order (production_order_id, work_order_no, product_code,
                quantity, due_time, priority, material_ready)
            VALUES (#{order.id}, #{number}, #{order.productCode}, #{quantity},
                #{order.dueTime}, #{priority}, #{materialReady})
            """)
    int release(@Param("order") ProductionOrder order, @Param("number") String number,
                @Param("quantity") int quantity, @Param("priority") int priority,
                @Param("materialReady") int materialReady);

    @Select("SELECT id FROM mes_work_order WHERE work_order_no = #{number}")
    Long workOrderId(String number);
}
