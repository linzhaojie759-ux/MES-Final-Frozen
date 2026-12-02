package com.example.mes.controller;

import com.example.mes.common.ApiResponse;
import com.example.mes.entity.ProductionOrder;
import com.example.mes.entity.ProductionTask;
import com.example.mes.service.ProductionOrderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ProductionController {
    private final ProductionOrderService orders;

    public ProductionController(ProductionOrderService orders) {
        this.orders = orders;
    }

    public record OrderRequest(@NotBlank @Size(max = 50) String orderNo,
                               @NotBlank @Size(max = 50) String productCode,
                               @NotNull @Positive Integer quantity, @NotNull LocalDateTime dueTime) {}

    public record ReleaseRequest(@NotBlank @Size(max = 50) String workOrderNo,
                                 @NotNull @Positive Integer quantity, @NotNull Integer priority,
                                 @NotNull @Min(0) @Max(1) Integer materialReady) {}

    @PostMapping("/production-orders")
    public ApiResponse<ProductionOrder> create(@Valid @RequestBody OrderRequest request) {
        return ApiResponse.ok(orders.create(request.orderNo(), request.productCode(),
                request.quantity(), request.dueTime()));
    }

    @PostMapping("/production-orders/{id}/work-orders")
    public ApiResponse<Map<String, Long>> release(@PathVariable Long id, @Valid @RequestBody ReleaseRequest request) {
        return ApiResponse.ok(Map.of("workOrderId", orders.release(id, request.workOrderNo(),
                request.quantity(), request.priority(), request.materialReady())));
    }

    @GetMapping("/production-tasks")
    public ApiResponse<List<ProductionTask>> tasks(@RequestParam(required = false) String status,
                                                   @RequestParam(required = false) Long workOrderId) {
        return ApiResponse.ok(orders.tasks(status, workOrderId));
    }

    @GetMapping("/production-tasks/{id}")
    public ApiResponse<ProductionTask> task(@PathVariable Long id) {
        return ApiResponse.ok(orders.task(id));
    }
}
