package com.example.mes.entity;

import java.time.LocalDateTime;

public record ProductionTask(Long id, Long scheduleDetailId, Long workOrderId,
                             Long operationId, Long equipmentId, LocalDateTime plannedStart,
                             LocalDateTime plannedEnd, Integer plannedQuantity, String status,
                             Long claimedShiftId) {
}
