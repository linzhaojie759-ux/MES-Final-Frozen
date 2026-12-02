package com.example.mes.controller;

import com.example.mes.common.ApiResponse;
import com.example.mes.dto.PayrollRuleRequest;
import com.example.mes.entity.PayrollDetail;
import com.example.mes.entity.PayrollRule;
import com.example.mes.service.PayrollService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class PayrollController {
    private final PayrollService service;

    public PayrollController(PayrollService service) {
        this.service = service;
    }

    public record CalculateRequest(@NotNull @Positive Long workReportId) {}

    @PostMapping("/payroll-rules")
    public ApiResponse<PayrollRule> createRule(@Valid @RequestBody PayrollRuleRequest request) {
        return ApiResponse.ok(service.createRule(request));
    }

    @GetMapping("/payroll-rules")
    public ApiResponse<List<PayrollRule>> rules(@RequestParam(required = false) Long operationId,
                                               @RequestParam(required = false) Long employeeId) {
        return ApiResponse.ok(service.rules(operationId, employeeId));
    }

    public record CloseRuleRequest(@NotNull @Positive Long operationId, @NotNull LocalDateTime effectiveTo) {}

    @PatchMapping("/payroll-rules/{id}/close")
    public ApiResponse<PayrollRule> close(@PathVariable Long id, @Valid @RequestBody CloseRuleRequest request) {
        return ApiResponse.ok(service.closeRule(request.operationId(), id, request.effectiveTo()));
    }

    @PostMapping("/payroll/calculate")
    public ApiResponse<PayrollDetail> calculate(@Valid @RequestBody CalculateRequest request) {
        return ApiResponse.ok(service.calculate(request.workReportId()));
    }

    @GetMapping("/payroll/details")
    public ApiResponse<List<PayrollDetail>> details(@RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) Long shiftId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(service.details(employeeId, shiftId, from, to));
    }

    @GetMapping("/payroll/summary")
    public ApiResponse<List<Map<String, Object>>> summary(@RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) Long shiftId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(service.summary(employeeId, shiftId, from, to));
    }
}
