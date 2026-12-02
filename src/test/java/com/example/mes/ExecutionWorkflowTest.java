package com.example.mes;

import com.example.mes.common.BusinessException;
import com.example.mes.dto.WorkReportRequest;
import com.example.mes.entity.*;
import com.example.mes.mapper.*;
import com.example.mes.service.*;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.*;

class ExecutionWorkflowTest {
    private final LocalDateTime starts = LocalDateTime.of(2026, 12, 2, 8, 0);

    @Test
    void orderCannotReleaseMoreThanRemainingQuantity() {
        var order = new ProductionOrder();
        order.id = 1L;
        order.quantity = 10;
        order.status = "RELEASED";
        var mapper = fixture(ProductionOrderMapper.class, (method, args) -> switch (method) {
            case "lock" -> order;
            case "releasedQuantity" -> 8L;
            default -> fail("Unexpected call: " + method);
        });
        var orders = new ProductionOrderService(mapper, null);
        assertThrows(BusinessException.class, () -> orders.release(1L, "TEST-OVER", 3, 9, 1));
    }

    @Test
    void reportingRejectsQuantityAboveTaskCapacity() {
        var task = new ProductionTask(1L, 1L, 1L, 1L, 1L, starts, starts.plusHours(1), 10, "IN_PROGRESS", 2L);
        var tasks = fixture(ProductionTaskMapper.class, (method, args) -> task);
        var reports = fixture(WorkReportMapper.class, (method, args) -> switch (method) {
            case "bySubmission" -> null;
            case "shift" -> new EmployeeShift(2L, 3L, 1L, starts.toLocalDate(), starts, starts.plusHours(8), 1);
            case "lockEmployeeForShift" -> 3L;
            case "overlapping" -> 0;
            case "reservedQuantity" -> 9L;
            default -> fail("Unexpected call: " + method);
        });
        var service = new WorkReportService(tasks, reports, null, null);
        var input = new WorkReportRequest(1L, 2L, "excess", 2, 1, 1, 15, null, starts);
        assertThrows(BusinessException.class, () -> service.submit(input));
    }

    @Test
    void payrollUsesQualifiedQuantityOrMinutesAndEmployeeRule() {
        var reports = fixture(WorkReportMapper.class, (method, args) -> {
            long id = (Long) args[0];
            return new WorkReport(id, 1L, 2L, 3L, 1L, 4L, 1L, "test", 10, 8, 2, 10,
                    "PARTIAL", id == 3L ? "SUBMITTED" : "APPROVED", null, starts);
        });
        var piece = new PayrollRule(1L, 4L, null, "PIECE", starts, null, new BigDecimal("2.50"));
        var time = new PayrollRule(2L, 4L, 3L, "TIME", starts, null, new BigDecimal("90"));
        var inserts = new ArrayList<List<Object>>();
        var mapper = fixture(PayrollMapper.class, (method, args) -> switch (method) {
            case "lockOperation" -> 4L;
            case "detail" -> null;
            case "applicable" -> inserts.isEmpty() ? List.of(piece) : List.of(time, piece);
            case "insertDetail" -> {
                inserts.add(List.of(args));
                yield 1;
            }
            default -> fail("Unexpected call: " + method);
        });
        var service = new PayrollService(mapper, reports, null);
        service.calculate(1L);
        service.calculate(2L);
        assertThrows(BusinessException.class, () -> service.calculate(3L));
        assertEquals(List.of(List.of(1L, piece, 8, new BigDecimal("20.00")),
                List.of(2L, time, 10, new BigDecimal("15.00"))), inserts);
    }

    @Test
    void schedulingPublishesOneTaskAndRetryReusesResult() {
        var task = new ScheduleTask();
        task.setId(1L);
        task.setStrategyType("PRIORITY_EDD_SPT");
        task.setWorkOrderIds("[1]");
        var order = new WorkOrder();
        order.setId(1L);
        order.setWorkOrderNo("TEST-WO");
        order.setMaterialReady(1);
        order.setQuantity(10);
        var operation = new Operation();
        operation.setId(1L);
        operation.setWorkOrderId(1L);
        operation.setRequiredEquipmentType("CUT");
        operation.setStandardMinutes(BigDecimal.TEN);
        var equipment = new Equipment();
        equipment.setId(1L);
        equipment.setEquipmentCode("TEST-EQ");
        equipment.setEquipmentType("CUT");
        equipment.setStatus("AVAILABLE");
        var shift = new Shift();
        shift.setStartTime(java.time.LocalTime.MIDNIGHT);
        shift.setEndTime(java.time.LocalTime.MIDNIGHT);
        var saved = new java.util.concurrent.atomic.AtomicReference<ScheduleResult>();
        var details = new ArrayList<ScheduleResultDetail>();
        var releases = new ArrayList<List<Object>>();
        var scheduler = new ScheduleExecutionService(
                fixture(ScheduleTaskMapper.class, (method, args) -> "lockById".equals(method) ? task : 1),
                fixture(WorkOrderMapper.class, (method, args) -> List.of(order)),
                fixture(OperationMapper.class, (method, args) -> List.of(operation)),
                fixture(EquipmentMapper.class, (method, args) -> List.of(equipment)),
                fixture(ShiftMapper.class, (method, args) -> List.of(shift)),
                fixture(ScheduleResultMapper.class, (method, args) -> {
                    if ("selectOne".equals(method)) return saved.get();
                    var result = (ScheduleResult) args[0];
                    result.setId(1L);
                    saved.set(result);
                    return 1;
                }),
                fixture(ScheduleResultDetailMapper.class, (method, args) -> {
                    if ("selectList".equals(method)) return details;
                    var detail = (ScheduleResultDetail) args[0];
                    detail.setId(1L);
                    details.add(detail);
                    return 1;
                }), new com.fasterxml.jackson.databind.ObjectMapper(),
                fixture(ProductionTaskMapper.class, (method, args) -> {
                    releases.add(List.of(args));
                    return 1;
                }));
        assertEquals("COMPLETED", scheduler.execute(1L, null).get("resultStatus"));
        assertEquals("COMPLETED", scheduler.execute(1L, null).get("resultStatus"));
        assertEquals(List.of(List.of(1L, 10)), releases);
    }

    @Test
    void reportingRejectsOverlappingEmployeeTimeBeforeInserting() {
        var task = new ProductionTask(1L, 1L, 1L, 1L, 1L, starts,
                starts.plusHours(1), 10, "IN_PROGRESS", 2L);
        var tasks = fixture(ProductionTaskMapper.class, (method, args) -> task);
        var reports = fixture(WorkReportMapper.class, (method, args) -> switch (method) {
            case "lockEmployeeForShift" -> 3L;
            case "bySubmission" -> null;
            case "shift" -> new EmployeeShift(2L, 3L, 1L, starts.toLocalDate(),
                    starts, starts.plusHours(8), 1);
            case "overlapping" -> {
                assertEquals(List.of(3L, starts, starts.plusMinutes(15)), List.of(args));
                yield 1;
            }
            default -> fail("Unexpected call: " + method);
        });
        var service = new WorkReportService(tasks, reports, null, null);
        var input = new WorkReportRequest(1L, 2L, "overlap", 1, 1, 0, 15, null, starts);
        assertThrows(BusinessException.class, () -> service.submit(input));
    }

    @Test
    void reviewUpdatesApprovalBeforeCalculatingAndRetriesWithoutUpdatingAgain() {
        var state = new java.util.concurrent.atomic.AtomicReference<>("SUBMITTED");
        var events = new ArrayList<String>();
        var row = new WorkReport(1L, 1L, 2L, 3L, 1L, 4L, 1L, "test", 10, 8, 2, 10,
                "PARTIAL", "SUBMITTED", null, starts);
        var reports = fixture(WorkReportMapper.class, (method, args) -> switch (method) {
            case "lock", "get" -> new WorkReport(row.id(), row.productionTaskId(), row.employeeShiftId(),
                    row.employeeId(), row.workOrderId(), row.operationId(), row.shiftId(), row.submissionKey(),
                    row.completedQuantity(), row.qualifiedQuantity(), row.rejectedQuantity(), row.durationMinutes(),
                    row.qualityStatus(), state.get(), row.exceptionReason(), row.workedAt());
            case "updateStatus" -> {
                events.add("approval");
                state.set((String) args[1]);
                yield 1;
            }
            case "approvedQuantity" -> 10L;
            default -> fail("Unexpected call: " + method);
        });
        var task = new ProductionTask(1L, 1L, 1L, 4L, 1L, starts,
                starts.plusHours(1), 20, "IN_PROGRESS", 2L);
        var tasks = fixture(ProductionTaskMapper.class, (method, args) -> task);
        var orders = fixture(WorkOrderMapper.class, (method, args) -> new WorkOrder());
        var payroll = new PayrollService(null, null, null) {
            @Override
            public PayrollDetail calculate(Long id) {
                assertEquals(1L, id);
                assertEquals("APPROVED", state.get());
                events.add("payroll");
                return null;
            }
        };
        var service = new WorkReportService(tasks, reports, orders, payroll);
        assertEquals("APPROVED", service.review(1L, true).status());
        assertEquals("APPROVED", service.review(1L, true).status());
        assertEquals(List.of("approval", "payroll", "payroll"), events);
    }

    private static <T> T fixture(Class<T> type, BiFunction<String, Object[], Object> implementation) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> implementation.apply(method.getName(), args)));
    }
}
