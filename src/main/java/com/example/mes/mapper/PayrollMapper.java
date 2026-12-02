package com.example.mes.mapper;

import com.example.mes.dto.PayrollRuleRequest;
import com.example.mes.entity.PayrollDetail;
import com.example.mes.entity.PayrollRule;
import org.apache.ibatis.annotations.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public interface PayrollMapper {
    String RULE = "SELECT id, operation_id, employee_id, pay_type, effective_from, effective_to, unit_rate FROM mes_payroll_rule ";
    String DETAIL = """
            SELECT p.id, p.work_report_id, p.payroll_rule_id, es.employee_id, es.shift_id, es.business_date,
                   d.operation_id, r.production_task_id, p.pay_type_snapshot, p.basis_value,
                   p.unit_rate_snapshot, p.amount, p.status, p.calculated_at
            """;
    String DETAIL_FROM = """
            FROM mes_payroll_detail p
            JOIN mes_work_report r ON r.id = p.work_report_id
            JOIN mes_employee_shift es ON es.id = r.employee_shift_id
            JOIN mes_production_task t ON t.id = r.production_task_id
            JOIN mes_schedule_result_detail d ON d.id = t.schedule_detail_id
            """;
    String FILTERS = """
            WHERE (#{employeeId} IS NULL OR es.employee_id = #{employeeId})
              AND (#{shiftId} IS NULL OR es.shift_id = #{shiftId})
              AND (#{from} IS NULL OR es.business_date >= #{from})
              AND (#{to} IS NULL OR es.business_date < #{to})
            """;

    @Select("SELECT id FROM mes_operation WHERE id = #{id} FOR UPDATE")
    Long lockOperation(Long id);

    @Select("""
            SELECT COUNT(*) FROM mes_payroll_rule
            WHERE operation_id = #{operationId} AND employee_id <=> #{employeeId}
              AND (#{effectiveTo} IS NULL OR effective_from < #{effectiveTo})
              AND (effective_to IS NULL OR effective_to > #{effectiveFrom})
            """)
    int overlapping(PayrollRuleRequest rule);

    @Select(RULE + " WHERE id = #{id}")
    PayrollRule rule(Long id);

    @Select("""
            SELECT MAX(r.worked_at) FROM mes_payroll_detail p
            JOIN mes_work_report r ON r.id = p.work_report_id WHERE p.payroll_rule_id = #{id}
            """)
    LocalDateTime lastCalculatedWork(Long id);

    @Update("UPDATE mes_payroll_rule SET effective_to = #{end} WHERE id = #{id}")
    int close(@Param("id") Long id, @Param("end") LocalDateTime end);

    @Insert("""
            INSERT INTO mes_payroll_rule (operation_id, employee_id, pay_type, effective_from, effective_to, unit_rate)
            VALUES (#{operationId}, #{employeeId}, #{payType}, #{effectiveFrom}, #{effectiveTo}, #{unitRate})
            """)
    int insertRule(PayrollRuleRequest rule);

    @Select(RULE + """
            WHERE operation_id = #{operationId} AND employee_id <=> #{employeeId}
              AND effective_from = #{effectiveFrom}
            """)
    PayrollRule ruleAtStart(PayrollRuleRequest rule);

    @Select(RULE + """
            WHERE (#{operationId} IS NULL OR operation_id = #{operationId})
              AND (#{employeeId} IS NULL OR employee_id = #{employeeId})
            ORDER BY effective_from DESC, id DESC
            """)
    List<PayrollRule> rules(@Param("operationId") Long operationId, @Param("employeeId") Long employeeId);

    @Select(RULE + """
            WHERE operation_id = #{operationId} AND (employee_id = #{employeeId} OR employee_id IS NULL)
              AND effective_from <= #{workedAt} AND (effective_to IS NULL OR effective_to > #{workedAt})
            ORDER BY employee_id IS NULL, effective_from DESC
            """)
    List<PayrollRule> applicable(@Param("operationId") Long operationId, @Param("employeeId") Long employeeId,
                                 @Param("workedAt") LocalDateTime workedAt);

    @Insert("""
            INSERT INTO mes_payroll_detail (work_report_id, payroll_rule_id, pay_type_snapshot,
                basis_value, unit_rate_snapshot, amount)
            VALUES (#{reportId}, #{rule.id}, #{rule.payType}, #{basisValue}, #{rule.unitRate}, #{amount})
            """)
    int insertDetail(@Param("reportId") Long reportId, @Param("rule") PayrollRule rule,
                     @Param("basisValue") int basisValue, @Param("amount") BigDecimal amount);

    @Select(DETAIL + DETAIL_FROM + " WHERE p.work_report_id = #{id}")
    PayrollDetail detail(Long id);

    @Select(DETAIL + DETAIL_FROM + FILTERS + " ORDER BY es.business_date DESC, p.id DESC")
    List<PayrollDetail> details(@Param("employeeId") Long employeeId, @Param("shiftId") Long shiftId,
                                @Param("from") LocalDate from, @Param("to") LocalDate to);

    @Select("""
            SELECT es.employee_id AS employeeId, COUNT(*) AS detailCount, SUM(p.amount) AS totalAmount
            """ + DETAIL_FROM + FILTERS + " AND p.status IN ('CALCULATED', 'CONFIRMED')"
            + " GROUP BY es.employee_id ORDER BY es.employee_id")
    List<Map<String, Object>> summary(@Param("employeeId") Long employeeId, @Param("shiftId") Long shiftId,
                                     @Param("from") LocalDate from, @Param("to") LocalDate to);
}
