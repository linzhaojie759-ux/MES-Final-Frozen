package com.example.mes.dto;

import jakarta.validation.constraints.*;

import java.time.LocalDateTime;

public record WorkReportRequest(@NotNull @Positive Long productionTaskId,
                                @NotNull @Positive Long employeeShiftId,
                                @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,64}") String submissionKey,
                                @NotNull @PositiveOrZero Integer completedQuantity,
                                @NotNull @PositiveOrZero Integer qualifiedQuantity,
                                @NotNull @PositiveOrZero Integer rejectedQuantity,
                                @NotNull @Positive Integer durationMinutes,
                                @Size(max = 500) String exceptionReason,
                                @NotNull LocalDateTime workedAt) {}
