package com.example.mes.mapper;

import com.example.mes.entity.ProductionTask;
import org.apache.ibatis.annotations.*;

import java.util.List;

public interface ProductionTaskMapper {
    String VIEW = """
            SELECT t.id, t.schedule_detail_id, d.work_order_id, d.operation_id, d.equipment_id,
                   d.planned_start, d.planned_end, t.planned_quantity, t.status, t.claimed_shift_id
            FROM mes_production_task t
            JOIN mes_schedule_result_detail d ON d.id = t.schedule_detail_id
            """;

    @Insert("""
            INSERT INTO mes_production_task (schedule_detail_id, planned_quantity)
            VALUES (#{detailId}, #{quantity})
            """)
    int release(@Param("detailId") long detailId, @Param("quantity") int quantity);

    @Select(VIEW + """
            WHERE (#{status} IS NULL OR t.status = #{status})
              AND (#{workOrderId} IS NULL OR d.work_order_id = #{workOrderId})
            ORDER BY d.planned_start, t.id
            """)
    List<ProductionTask> list(@Param("status") String status, @Param("workOrderId") Long workOrderId);

    @Select(VIEW + " WHERE t.id = #{id}")
    ProductionTask get(Long id);

    @Select(VIEW + " WHERE t.id = #{id} FOR UPDATE OF t")
    ProductionTask lock(Long id);

    @Update("""
            UPDATE mes_production_task SET claimed_shift_id = #{shiftId}, status = 'IN_PROGRESS'
            WHERE id = #{id}
            """)
    int claim(@Param("id") Long id, @Param("shiftId") Long shiftId);

    @Update("UPDATE mes_production_task SET status = 'COMPLETED' WHERE id = #{id}")
    int complete(Long id);
}
