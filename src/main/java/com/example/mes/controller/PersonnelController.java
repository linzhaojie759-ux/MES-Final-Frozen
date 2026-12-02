package com.example.mes.controller;

import com.example.mes.common.ApiResponse;
import com.example.mes.entity.EmployeeShift;
import com.example.mes.service.PersonnelService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api/employees")
public class PersonnelController {
    private final PersonnelService service;

    public PersonnelController(PersonnelService service) {
        this.service = service;
    }

    public record EmployeeRequest(@NotBlank @Size(max = 50) String employeeNo,
                                  @NotBlank @Size(max = 100) String employeeName) {}
    public record ShiftRequest(@NotNull @Positive Long shiftId, @NotNull LocalDate businessDate) {}

    @PostMapping
    public ApiResponse<Map<String, Long>> create(@Valid @RequestBody EmployeeRequest request) {
        return ApiResponse.ok(Map.of("employeeId", service.create(request.employeeNo(), request.employeeName())));
    }

    @PostMapping("/{id}/shifts")
    public ApiResponse<EmployeeShift> assign(@PathVariable Long id, @Valid @RequestBody ShiftRequest request) {
        return ApiResponse.ok(service.assign(id, request.shiftId(), request.businessDate()));
    }
}
