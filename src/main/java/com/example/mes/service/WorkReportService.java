package com.example.mes.service;

import com.example.mes.common.BusinessException;
import com.example.mes.dto.WorkReportRequest;
import com.example.mes.entity.EmployeeShift;
import com.example.mes.entity.ProductionTask;
import com.example.mes.entity.WorkReport;
import com.example.mes.mapper.ProductionTaskMapper;
import com.example.mes.mapper.WorkReportMapper;
import com.example.mes.mapper.WorkOrderMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
public class WorkReportService {
    private final ProductionTaskMapper tasks;
    private final WorkReportMapper reports;
    private final WorkOrderMapper orders;
    private final PayrollService payroll;

    public WorkReportService(ProductionTaskMapper tasks, WorkReportMapper reports, WorkOrderMapper orders, PayrollService payroll) {
        this.tasks = tasks;
        this.reports = reports;
        this.orders = orders;
        this.payroll = payroll;
    }

    @Transactional
    public ProductionTask claim(Long taskId, Long shiftId) {
        ProductionTask task = lockTask(taskId);
        if (Objects.equals(shiftId, task.claimedShiftId())) return task;
        EmployeeShift shift = reports.shift(shiftId);
        if (shift == null || shift.active() != 1) throw new BusinessException("员工班次不存在或员工已停用");
        if (!"RELEASED".equals(task.status()) || task.claimedShiftId() != null) {
            throw new BusinessException("任务不可领取或已被领取");
        }
        if (reports.incompletePredecessor(task.operationId()) != 0) {
            throw new BusinessException("前置工序尚未实际完工");
        }
        if (!shift.startsAt().isBefore(task.plannedEnd()) || !shift.endsAt().isAfter(task.plannedStart())) {
            throw new BusinessException("员工班次与任务计划时段不相交");
        }
        tasks.claim(taskId, shiftId);
        reports.startWorkOrder(task.workOrderId());
        return tasks.get(taskId);
    }

    @Transactional
    public WorkReport submit(WorkReportRequest input) {
        ProductionTask task = lockTask(input.productionTaskId());
        Long employeeId = reports.lockEmployeeForShift(input.employeeShiftId());
        if (employeeId == null) throw new BusinessException("员工班次不存在");
        WorkReport previous = reports.bySubmission(input.employeeShiftId(), input.submissionKey());
        if (previous != null) {
            if (!sameSubmission(previous, input)) throw new BusinessException("提交键已用于其他报工数据");
            return previous;
        }
        if (!"IN_PROGRESS".equals(task.status()) || !Objects.equals(task.claimedShiftId(), input.employeeShiftId())) {
            throw new BusinessException("仅任务领取班次可报工");
        }
        EmployeeShift shift = reports.shift(input.employeeShiftId());
        if (shift == null || shift.active() != 1 || input.workedAt().getNano() != 0
                || input.workedAt().isBefore(shift.startsAt())
                || input.workedAt().isBefore(task.plannedStart())
                || input.workedAt().plusMinutes(input.durationMinutes()).isAfter(shift.endsAt())) {
            throw new BusinessException("实际工时须位于领取班次内并使用秒精度");
        }
        if (reports.overlapping(employeeId, input.workedAt(),
                        input.workedAt().plusMinutes(input.durationMinutes())) != 0) {
            throw new BusinessException("实际工时与已有报工重叠");
        }
        if (input.qualifiedQuantity().longValue() + input.rejectedQuantity() != input.completedQuantity()) {
            throw new BusinessException("合格数量与不良数量之和必须等于完成数量");
        }
        if (reports.reservedQuantity(task.id()) + input.completedQuantity() > task.plannedQuantity()) {
            throw new BusinessException("累计报工数量超过任务计划数量");
        }
        String quality = input.completedQuantity() == 0 ? "NOT_APPLICABLE"
                : input.rejectedQuantity() == 0 ? "PASS"
                : input.qualifiedQuantity() == 0 ? "FAIL" : "PARTIAL";
        reports.insert(new WorkReport(null, task.id(), shift.id(), shift.employeeId(), task.workOrderId(),
                task.operationId(), shift.shiftId(), input.submissionKey(), input.completedQuantity(),
                input.qualifiedQuantity(), input.rejectedQuantity(), input.durationMinutes(), quality,
                "SUBMITTED", input.exceptionReason(), input.workedAt()));
        return reports.bySubmission(shift.id(), input.submissionKey());
    }

    private boolean sameSubmission(WorkReport existing, WorkReportRequest input) {
        return existing.productionTaskId().equals(input.productionTaskId())
                && existing.completedQuantity().equals(input.completedQuantity())
                && existing.qualifiedQuantity().equals(input.qualifiedQuantity())
                && existing.rejectedQuantity().equals(input.rejectedQuantity())
                && existing.durationMinutes().equals(input.durationMinutes())
                && existing.workedAt().equals(input.workedAt());
    }

    @Transactional
    public WorkReport review(Long id, boolean approve) {
        WorkReport report = lockReport(id);
        String target = approve ? "APPROVED" : "REJECTED";
        if (target.equals(report.status())) {
            if (approve) payroll.calculate(id);
            return report;
        }
        if (!"SUBMITTED".equals(report.status())) throw new BusinessException("报工已处理");
        ProductionTask task = lockTask(report.productionTaskId());
        var order = orders.lock(task.workOrderId());
        if (!"IN_PROGRESS".equals(task.status()) || order == null || "CANCELLED".equals(order.getStatus())) {
            throw new BusinessException("生产任务或工单不可审核");
        }
        reports.updateStatus(id, target);
        if (approve) payroll.calculate(id);
        if (approve && reports.approvedQuantity(task.id()) >= task.plannedQuantity()) {
            tasks.complete(task.id());
            reports.completeOperation(task.operationId());
            reports.completeWorkOrder(task.workOrderId());
        }
        return reports.get(id);
    }

    @Transactional
    public WorkReport markException(Long id, String reason) {
        WorkReport report = lockReport(id);
        if (!"SUBMITTED".equals(report.status())) throw new BusinessException("只有待审核报工可标记异常");
        reports.markException(id, reason);
        return reports.get(id);
    }

    public List<WorkReport> list(Long taskId, Long employeeId, String status) {
        return reports.list(taskId, employeeId, status);
    }

    private ProductionTask lockTask(Long id) {
        ProductionTask task = tasks.lock(id);
        if (task == null) throw new BusinessException("生产任务不存在");
        return task;
    }

    private WorkReport lockReport(Long id) {
        WorkReport report = reports.lock(id);
        if (report == null) throw new BusinessException("报工记录不存在");
        return report;
    }
}
