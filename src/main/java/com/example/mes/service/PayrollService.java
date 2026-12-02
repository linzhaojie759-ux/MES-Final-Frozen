package com.example.mes.service;

import com.example.mes.common.BusinessException;
import com.example.mes.dto.PayrollRuleRequest;
import com.example.mes.entity.PayrollDetail;
import com.example.mes.entity.PayrollRule;
import com.example.mes.mapper.PayrollMapper;
import com.example.mes.mapper.PersonnelMapper;
import com.example.mes.mapper.WorkReportMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class PayrollService {
    private final PayrollMapper payroll;
    private final WorkReportMapper reports;
    private final PersonnelMapper personnel;

    public PayrollService(PayrollMapper payroll, WorkReportMapper reports, PersonnelMapper personnel) {
        this.payroll = payroll;
        this.reports = reports;
        this.personnel = personnel;
    }

    @Transactional
    public PayrollRule createRule(PayrollRuleRequest request) {
        if (payroll.lockOperation(request.operationId()) == null) throw new BusinessException("工序不存在");
        if (request.employeeId() != null && personnel.active(request.employeeId()) == null) {
            throw new BusinessException("员工不存在");
        }
        if (request.effectiveFrom().getNano() != 0 || request.effectiveTo() != null
                && (request.effectiveTo().getNano() != 0 || !request.effectiveTo().isAfter(request.effectiveFrom()))) {
            throw new BusinessException("规则时间须使用秒精度，结束时间须晚于开始时间");
        }
        if (payroll.overlapping(request) != 0) throw new BusinessException("同工序、同员工范围的规则时间重叠");
        payroll.insertRule(request);
        return payroll.ruleAtStart(request);
    }

    @Transactional
    public PayrollRule closeRule(Long operationId, Long ruleId, LocalDateTime end) {
        if (payroll.lockOperation(operationId) == null) throw new BusinessException("工序不存在");
        PayrollRule rule = payroll.rule(ruleId);
        if (rule == null || !operationId.equals(rule.operationId())) throw new BusinessException("规则不存在");
        LocalDateTime lastWork = payroll.lastCalculatedWork(ruleId);
        if (end.getNano() != 0 || !end.isAfter(rule.effectiveFrom())
                || rule.effectiveTo() != null && end.isAfter(rule.effectiveTo())
                || lastWork != null && !end.isAfter(lastWork)) {
            throw new BusinessException("规则截止时间不得覆盖已核算记录或延长既有规则");
        }
        payroll.close(ruleId, end);
        return payroll.rule(ruleId);
    }

    @Transactional
    public PayrollDetail calculate(Long reportId) {
        var report = reports.lock(reportId);
        if (report == null || !"APPROVED".equals(report.status())) {
            throw new BusinessException("只允许核算已审核通过的报工");
        }
        payroll.lockOperation(report.operationId());
        PayrollDetail previous = payroll.detail(reportId);
        if (previous != null) return previous;

        List<PayrollRule> rules = payroll.applicable(report.operationId(), report.employeeId(), report.workedAt());
        if (rules.isEmpty()) throw new BusinessException("报工时间无适用工资规则");
        PayrollRule rule = rules.get(0);
        if (rules.size() > 1 && Objects.equals(rule.employeeId(), rules.get(1).employeeId())) {
            throw new BusinessException("同一范围存在多条生效工资规则");
        }
        boolean piece = "PIECE".equals(rule.payType());
        int basisValue = piece ? report.qualifiedQuantity() : report.durationMinutes();
        BigDecimal subtotal = rule.unitRate().multiply(BigDecimal.valueOf(basisValue));
        BigDecimal amount = piece ? subtotal.setScale(2, RoundingMode.HALF_UP)
                : subtotal.divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
        payroll.insertDetail(reportId, rule, basisValue, amount);
        return payroll.detail(reportId);
    }

    public List<PayrollRule> rules(Long operationId, Long employeeId) {
        return payroll.rules(operationId, employeeId);
    }

    public List<PayrollDetail> details(Long employeeId, Long shiftId, LocalDate from, LocalDate to) {
        validateRange(from, to);
        return payroll.details(employeeId, shiftId, from, to);
    }

    public List<Map<String, Object>> summary(Long employeeId, Long shiftId, LocalDate from, LocalDate to) {
        validateRange(from, to);
        return payroll.summary(employeeId, shiftId, from, to);
    }

    private void validateRange(LocalDate from, LocalDate to) {
        if (from != null && to != null && !from.isBefore(to)) {
            throw new BusinessException("起始业务日期必须早于截止业务日期");
        }
    }
}
