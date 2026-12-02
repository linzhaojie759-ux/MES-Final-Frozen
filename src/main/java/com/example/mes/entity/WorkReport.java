package com.example.mes.entity;

import java.time.LocalDateTime;

public record WorkReport(Long id, Long productionTaskId, Long employeeShiftId, Long employeeId,
                         Long workOrderId, Long operationId, Long shiftId, String submissionKey,
                         Integer completedQuantity, Integer qualifiedQuantity, Integer rejectedQuantity,
                         Integer durationMinutes, String qualityStatus, String status,
                         String exceptionReason, LocalDateTime workedAt) {}
