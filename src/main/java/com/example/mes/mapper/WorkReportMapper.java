package com.example.mes.mapper;

import com.example.mes.entity.EmployeeShift;
import com.example.mes.entity.WorkReport;
import org.apache.ibatis.annotations.*;

import java.time.LocalDateTime;
import java.util.List;

public interface WorkReportMapper {
    String VIEW = """
            SELECT r.id, r.production_task_id, r.employee_shift_id, es.employee_id,
                   d.work_order_id, d.operation_id, es.shift_id, r.submission_key,
                   r.completed_quantity, r.qualified_quantity,
                   r.completed_quantity - r.qualified_quantity AS rejected_quantity,
                   r.duration_minutes, r.quality_status, r.status, r.exception_reason, r.worked_at
            FROM mes_work_report r
            JOIN mes_employee_shift es ON es.id = r.employee_shift_id
            JOIN mes_production_task t ON t.id = r.production_task_id
            JOIN mes_schedule_result_detail d ON d.id = t.schedule_detail_id
            """;

    @Select("""
            SELECT es.id, es.employee_id, es.shift_id, es.business_date, es.starts_at, es.ends_at, e.active
            FROM mes_employee_shift es JOIN mes_employee e ON e.id = es.employee_id
            WHERE es.id = #{id}
            """)
    EmployeeShift shift(Long id);

    @Select("""
            SELECT e.id FROM mes_employee e
            JOIN mes_employee_shift es ON es.employee_id = e.id
            WHERE es.id = #{shiftId} FOR UPDATE OF e
            """)
    Long lockEmployeeForShift(Long shiftId);

    @Select("""
            SELECT COUNT(*) FROM mes_work_report r
            JOIN mes_employee_shift es ON es.id = r.employee_shift_id
            WHERE es.employee_id = #{employeeId} AND r.status IN ('SUBMITTED', 'APPROVED')
              AND r.worked_at < #{end}
              AND TIMESTAMPADD(MINUTE, r.duration_minutes, r.worked_at) > #{start}
            """)
    int overlapping(@Param("employeeId") Long employeeId, @Param("start") LocalDateTime start,
                    @Param("end") LocalDateTime end);

    @Select(VIEW + " WHERE r.employee_shift_id = #{shiftId} AND r.submission_key = #{key}")
    WorkReport bySubmission(@Param("shiftId") Long shiftId, @Param("key") String key);

    @Select(VIEW + " WHERE r.id = #{id} FOR UPDATE OF r")
    WorkReport lock(Long id);

    @Select(VIEW + " WHERE r.id = #{id}")
    WorkReport get(Long id);

    @Select(VIEW + """
            WHERE (#{taskId} IS NULL OR r.production_task_id = #{taskId})
              AND (#{employeeId} IS NULL OR es.employee_id = #{employeeId})
              AND (#{status} IS NULL OR r.status = #{status})
            ORDER BY r.id DESC
            """)
    List<WorkReport> list(@Param("taskId") Long taskId, @Param("employeeId") Long employeeId,
                          @Param("status") String status);

    @Insert("""
            INSERT INTO mes_work_report (production_task_id, employee_shift_id, submission_key,
                completed_quantity, qualified_quantity, duration_minutes, quality_status,
                exception_reason, worked_at)
            VALUES (#{productionTaskId}, #{employeeShiftId}, #{submissionKey}, #{completedQuantity},
                #{qualifiedQuantity}, #{durationMinutes}, #{qualityStatus}, #{exceptionReason}, #{workedAt})
            """)
    int insert(WorkReport report);

    @Select("""
            SELECT COALESCE(SUM(completed_quantity), 0) FROM mes_work_report
            WHERE production_task_id = #{id} AND status IN ('SUBMITTED', 'APPROVED')
            """)
    long reservedQuantity(Long id);

    @Select("""
            SELECT COALESCE(SUM(completed_quantity), 0) FROM mes_work_report
            WHERE production_task_id = #{id} AND status = 'APPROVED'
            """)
    long approvedQuantity(Long id);

    @Update("UPDATE mes_work_report SET status = #{status} WHERE id = #{id}")
    int updateStatus(@Param("id") Long id, @Param("status") String status);

    @Update("UPDATE mes_work_report SET exception_reason = #{reason} WHERE id = #{id}")
    int markException(@Param("id") Long id, @Param("reason") String reason);

    @Update("UPDATE mes_operation SET status = 'COMPLETED' WHERE id = #{id}")
    int completeOperation(Long id);

    @Update("UPDATE mes_work_order SET status = 'IN_PROGRESS' WHERE id = #{id} AND status = 'PENDING'")
    int startWorkOrder(Long id);

    @Update("""
            UPDATE mes_work_order w SET status = 'COMPLETED'
            WHERE w.id = #{id} AND w.status IN ('PENDING', 'IN_PROGRESS')
              AND NOT EXISTS (SELECT 1 FROM mes_operation o
                      WHERE o.work_order_id = w.id AND o.status NOT IN ('COMPLETED', 'DONE'))
            """)
    int completeWorkOrder(Long id);

    @Select("""
            SELECT COUNT(*) FROM mes_operation current_op
            JOIN mes_operation previous_op ON previous_op.id = COALESCE(current_op.predecessor_operation_id,
                (SELECT earlier.id FROM mes_operation earlier
                 WHERE earlier.work_order_id = current_op.work_order_id
                   AND (earlier.sequence_no < current_op.sequence_no
                        OR (earlier.sequence_no = current_op.sequence_no AND earlier.id < current_op.id))
                 ORDER BY earlier.sequence_no DESC, earlier.id DESC LIMIT 1))
            WHERE current_op.id = #{id} AND previous_op.status NOT IN ('COMPLETED', 'DONE')
            """)
    int incompletePredecessor(Long id);
}
