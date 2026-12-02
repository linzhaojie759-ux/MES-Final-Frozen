package com.example.mes;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@org.springframework.test.context.TestExecutionListeners(org.springframework.test.context.support.DependencyInjectionTestExecutionListener.class)
@EnabledIfEnvironmentVariable(named = "MES_PHASE3_INTEGRATION", matches = "true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CoreWorkflowIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    long employeeId;
    long orderId;
    long firstOperation;
    long secondOperation;
    long firstTask;
    long secondTask;
    long firstReport;
    long ruleId;
    long secondReport;
    LocalDateTime firstStart;
    LocalDateTime secondStart;

    @Test
    @Order(1)
    void schedulingPublishesEligibleOperationsOnce() throws Exception {
        jdbc.update("INSERT INTO mes_shift(shift_code,shift_name,start_time,end_time) VALUES ('TEST24','Test 24h','00:00:00','00:00:00')");
        orderId = call(post("/api/production-orders"), Map.of("orderNo", "TEST-PO", "productCode", "BAG-TEST",
                "quantity", 10, "dueTime", fmt(LocalDateTime.now().plusDays(8))), 200).path("id").asLong();
        long workOrderId = call(post("/api/production-orders/{id}/work-orders", orderId), Map.of(
                "workOrderNo", "TEST-WO", "quantity", 10, "priority", 9, "materialReady", 1), 200).path("workOrderId").asLong();
        call(post("/api/production-orders/{id}/work-orders", orderId), Map.of(
                "workOrderNo", "TEST-EXCESS", "quantity", 1, "priority", 9, "materialReady", 1), 400);
        firstOperation = operation(workOrderId, "CUT", 1, "CUTTING", 0);
        secondOperation = operation(workOrderId, "SEW", 2, "SEWING", firstOperation);
        operation(workOrderId, "PACK", 3, "NO_SUCH_DEVICE", secondOperation);
        long schedule = call(post("/api/schedule-tasks"), Map.of("strategyType", "PRIORITY_EDD_SPT",
                "workOrderIds", new long[]{workOrderId}), 200).path("id").asLong();
        long relaxed = call(post("/api/schedule-tasks"), Map.of("strategyType", "PRIORITY_EDD_SPT",
                "workOrderIds", new long[]{workOrderId}, "parameters", Map.of("resourceNoOverlapRequired", false)), 200)
                .path("id").asLong();
        call(post("/api/schedule-tasks/{id}/execute", relaxed), null, 400);
        var execution = call(post("/api/schedule-tasks/{id}/execute", schedule), null, 200);
        assertEquals("PARTIAL", execution.path("resultStatus").asText());
        assertEquals(2, execution.path("scheduledOperations").asInt());
        assertEquals("NO_MATCHING_AVAILABLE_EQUIPMENT", execution.path("details").get(2).path("conflictReason").asText());
        call(post("/api/schedule-tasks/{id}/execute", schedule), null, 200);
        assertTrue(call(get("/api/schedule-tasks/{id}/compare", schedule), null, 200).path("sameInputAndConstraints").asBoolean());
        var tasks = call(get("/api/production-tasks").param("workOrderId", Long.toString(workOrderId)), null, 200);
        assertEquals(2, tasks.size());
        firstTask = tasks.get(0).path("id").asLong();
        secondTask = tasks.get(1).path("id").asLong();
        firstStart = LocalDateTime.parse(tasks.get(0).path("plannedStart").asText());
        secondStart = LocalDateTime.parse(tasks.get(1).path("plannedStart").asText());
        assertFalse(secondStart.isBefore(LocalDateTime.parse(tasks.get(0).path("plannedEnd").asText())));
        assertTrue(call(get("/api/production-tasks/{id}", firstTask), null, 200).path("scheduleDetailId").asLong() > 0);
    }

    @Test
    @Order(2)
    void reportClaimsChecksPredecessorDeduplicatesAndClosesTask() throws Exception {
        employeeId = call(post("/api/employees"), Map.of("employeeNo", "TEST-EMP", "employeeName", "Integration test"), 200)
                .path("employeeId").asLong();
        long shiftTemplate = jdbc.queryForObject("SELECT id FROM mes_shift WHERE shift_code='TEST24'", Long.class);
        long firstShift = shift(shiftTemplate, firstStart);
        long secondShift = firstStart.toLocalDate().equals(secondStart.toLocalDate()) ? firstShift : shift(shiftTemplate, secondStart);
        call(post("/api/production-tasks/{id}/claim", secondTask), Map.of("employeeShiftId", secondShift), 400);
        firstReport = submitAndApprove(firstTask, firstShift, firstStart, "first", 8);
        secondReport = submitAndApprove(secondTask, secondShift, secondStart, "second", 10);
        var records = call(get("/api/work-reports").param("employeeId", Long.toString(employeeId)), null, 200);
        assertEquals(2, records.size());
        assertEquals("COMPLETED", call(get("/api/production-tasks/{id}", firstTask), null, 200).path("status").asText());
        assertEquals(firstOperation, records.get(1).path("operationId").asLong());
        assertEquals(2, records.get(1).path("rejectedQuantity").asInt());
    }

    @Test
    @Order(3)
    void payrollPersistsPieceAndHourlyAmountsAndTheirSource() throws Exception {
        assertEquals(2, call(get("/api/payroll/details").param("employeeId", Long.toString(employeeId)), null, 200).size());
        var piece = call(post("/api/payroll/calculate"), Map.of("workReportId", firstReport), 200);
        var time = call(post("/api/payroll/calculate"), Map.of("workReportId", secondReport), 200);
        assertEquals(20.0, piece.path("amount").asDouble());
        assertEquals(15.0, time.path("amount").asDouble());
        call(patch("/api/payroll-rules/{id}/close", ruleId), Map.of("operationId", firstOperation,
                "effectiveTo", fmt(firstStart)), 400);
        call(patch("/api/payroll-rules/{id}/close", ruleId), Map.of("operationId", firstOperation,
                "effectiveTo", fmt(firstStart.plusDays(1))), 200);
        assertEquals(piece.path("id"), call(post("/api/payroll/calculate"), Map.of("workReportId", firstReport), 200).path("id"));
        assertEquals(2, call(get("/api/payroll/details").param("employeeId", Long.toString(employeeId)), null, 200).size());
        assertEquals(35.0, call(get("/api/payroll/summary"), null, 200).get(0).path("totalAmount").asDouble());
        var links = jdbc.queryForObject("""
                SELECT COUNT(*) FROM mes_payroll_detail p
                JOIN mes_work_report r ON r.id=p.work_report_id
                JOIN mes_production_task t ON t.id=r.production_task_id
                JOIN mes_schedule_result_detail d ON d.id=t.schedule_detail_id
                JOIN mes_work_order w ON w.id=d.work_order_id
                WHERE w.production_order_id=?
                """, Long.class, orderId);
        assertEquals(2L, links);
        System.out.printf("PHASE3 VERIFIED pay: piece=%s time=%s summary=35.00 linkedDetails=%d%n",
                piece.path("amount"), time.path("amount"), links);
    }

    private long operation(long order, String code, int sequence, String equipment, long previous) throws Exception {
        var body = new java.util.HashMap<String, Object>(Map.of("workOrderId", order, "operationCode", code,
                "operationName", code, "sequenceNo", sequence, "requiredEquipmentType", equipment, "standardMinutes", 10));
        if (previous != 0) body.put("predecessorOperationId", previous);
        return call(post("/api/operations"), body, 200).path("id").asLong();
    }

    private long shift(long template, LocalDateTime start) throws Exception {
        return call(post("/api/employees/{id}/shifts", employeeId), Map.of("shiftId", template,
                "businessDate", start.toLocalDate().toString()), 200).path("id").asLong();
    }

    private long submitAndApprove(long task, long shift, LocalDateTime start, String key, int qualified) throws Exception {
        call(post("/api/production-tasks/{id}/claim", task), Map.of("employeeShiftId", shift), 200);
        var body = Map.of("productionTaskId", task, "employeeShiftId", shift, "submissionKey", key,
                "completedQuantity", 10, "qualifiedQuantity", qualified, "rejectedQuantity", 10 - qualified,
                "durationMinutes", 10, "workedAt", fmt(start));
        var record = call(post("/api/work-reports"), body, 200);
        long id = record.path("id").asLong();
        assertEquals(id, call(post("/api/work-reports"), body, 200).path("id").asLong());
        var excess = new java.util.HashMap<String, Object>(body);
        excess.put("submissionKey", key + "excess");
        call(post("/api/work-reports"), excess, 400);
        call(patch("/api/work-reports/{id}/exception", id), Map.of("reason", "Test exception"), 200);
        call(post("/api/payroll/calculate"), Map.of("workReportId", id), 400);
        call(post("/api/work-reports/{id}/review", id), Map.of("approve", true), 400);
        assertEquals("SUBMITTED", jdbc.queryForObject("SELECT status FROM mes_work_report WHERE id=?", String.class, id));
        boolean first = task == firstTask;
        var rule = new java.util.HashMap<String, Object>(Map.of(
                "operationId", first ? firstOperation : secondOperation, "payType", first ? "PIECE" : "TIME",
                "effectiveFrom", fmt(start.minusDays(1)), "unitRate", first ? 2.50 : 90));
        if (!first) rule.put("employeeId", employeeId);
        long createdRule = call(post("/api/payroll-rules"), rule, 200).path("id").asLong();
        if (first) ruleId = createdRule;
        call(post("/api/payroll-rules"), rule, 400);
        assertEquals("APPROVED", call(post("/api/work-reports/{id}/review", id), Map.of("approve", true), 200)
                .path("status").asText());
        call(post("/api/work-reports/{id}/review", id), Map.of("approve", true), 200);
        assertEquals(1L, jdbc.queryForObject("SELECT COUNT(*) FROM mes_payroll_detail WHERE work_report_id=?", Long.class, id));
        return id;
    }

    private JsonNode call(MockHttpServletRequestBuilder request, Object body, int expected) throws Exception {
        if (body != null) request.contentType("application/json").content(json.writeValueAsBytes(body));
        var exchange = mvc.perform(request).andExpect(status().is(expected)).andReturn();
        var response = exchange.getResponse();
        var result = json.readTree(response.getContentAsByteArray());
        var built = exchange.getRequest();
        System.out.printf("PHASE3 HTTP %s %s %d %s%n", built.getMethod(), built.getRequestURI(),
                response.getStatus(), result);
        return result.path("data");
    }

    private String fmt(LocalDateTime value) {
        return value.withNano(0).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    }
}
