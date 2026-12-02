package com.example.mes.controller;

import com.example.mes.common.ApiResponse;
import com.example.mes.service.ScheduleExecutionService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ScheduleExecutionController {
    private final ScheduleExecutionService service;

    public ScheduleExecutionController(ScheduleExecutionService service) {
        this.service = service;
    }

    /** 执行已提交任务。可选 strategyType 仅用于校验，必须与任务快照一致。 */
    @PostMapping("/schedule-tasks/{taskId}/execute")
    public ApiResponse<Map<String, Object>> execute(
            @PathVariable Long taskId,
            @RequestParam(required = false) String strategyType) {
        return ApiResponse.ok("排产执行完成", service.execute(taskId, strategyType));
    }

    /** 同一批数据对照运行推荐策略与EDD，不写入正式结果表。 */
    @GetMapping("/schedule-tasks/{taskId}/compare")
    public ApiResponse<Map<String, Object>> compare(@PathVariable Long taskId) {
        return ApiResponse.ok("策略对照完成", service.compare(taskId));
    }

    /** 按任务查询结果，并可选按工单、设备和日期过滤。 */
    @GetMapping("/schedule-results/{taskId}")
    public ApiResponse<Map<String, Object>> result(
            @PathVariable Long taskId,
            @RequestParam(required = false) Long workOrderId,
            @RequestParam(required = false) Long equipmentId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String detailStatus) {
        return ApiResponse.ok(service.getResult(taskId, workOrderId, equipmentId, fromDate, toDate, detailStatus));
    }
}
