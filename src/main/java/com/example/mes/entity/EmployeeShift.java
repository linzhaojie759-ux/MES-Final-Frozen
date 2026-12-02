package com.example.mes.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record EmployeeShift(Long id, Long employeeId, Long shiftId, LocalDate businessDate,
                            LocalDateTime startsAt, LocalDateTime endsAt, Integer active) {}
