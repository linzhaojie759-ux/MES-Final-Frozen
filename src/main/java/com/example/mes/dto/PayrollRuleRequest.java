package com.example.mes.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PayrollRuleRequest(@NotNull @Positive Long operationId, @Positive Long employeeId,
                                 @NotBlank @Pattern(regexp = "PIECE|TIME") String payType,
                                 @NotNull LocalDateTime effectiveFrom, LocalDateTime effectiveTo,
                                 @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 4) BigDecimal unitRate) {}
