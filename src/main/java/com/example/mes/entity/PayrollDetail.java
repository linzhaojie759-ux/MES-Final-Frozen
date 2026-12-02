package com.example.mes.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record PayrollDetail(Long id, Long workReportId, Long payrollRuleId, Long employeeId,
                            Long shiftId, LocalDate businessDate, Long operationId, Long productionTaskId,
                            String payType, Integer basisValue, BigDecimal unitRate, BigDecimal amount,
                            String status, LocalDateTime calculatedAt) {}
