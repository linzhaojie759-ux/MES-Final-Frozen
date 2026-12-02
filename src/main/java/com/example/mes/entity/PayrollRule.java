package com.example.mes.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PayrollRule(Long id, Long operationId, Long employeeId, String payType,
                          LocalDateTime effectiveFrom, LocalDateTime effectiveTo, BigDecimal unitRate) {}
