package com.example.mes.controller;

import com.example.mes.common.ApiResponse;
import com.example.mes.dto.WorkReportRequest;
import com.example.mes.entity.ProductionTask;
import com.example.mes.entity.WorkReport;
import com.example.mes.service.WorkReportService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class WorkReportController {
    private final WorkReportService service;

    public WorkReportController(WorkReportService service) {
        this.service = service;
    }

    public record ClaimRequest(@NotNull @Positive Long employeeShiftId) {}
    public record ReviewRequest(@NotNull Boolean approve) {}
    public record ExceptionRequest(@NotBlank @Size(max = 500) String reason) {}

    @PostMapping("/production-tasks/{id}/claim")
    public ApiResponse<ProductionTask> claim(@PathVariable Long id, @Valid @RequestBody ClaimRequest request) {
        return ApiResponse.ok(service.claim(id, request.employeeShiftId()));
    }

    @PostMapping("/work-reports")
    public ApiResponse<WorkReport> submit(@Valid @RequestBody WorkReportRequest request) {
        return ApiResponse.ok(service.submit(request));
    }

    @GetMapping("/work-reports")
    public ApiResponse<List<WorkReport>> list(@RequestParam(required = false) Long productionTaskId,
                                               @RequestParam(required = false) Long employeeId,
                                               @RequestParam(required = false) String status) {
        return ApiResponse.ok(service.list(productionTaskId, employeeId, status));
    }

    @PostMapping("/work-reports/{id}/review")
    public ApiResponse<WorkReport> review(@PathVariable Long id, @Valid @RequestBody ReviewRequest request) {
        return ApiResponse.ok(service.review(id, request.approve()));
    }

    @PatchMapping("/work-reports/{id}/exception")
    public ApiResponse<WorkReport> exception(@PathVariable Long id, @Valid @RequestBody ExceptionRequest request) {
        return ApiResponse.ok(service.markException(id, request.reason()));
    }
}
