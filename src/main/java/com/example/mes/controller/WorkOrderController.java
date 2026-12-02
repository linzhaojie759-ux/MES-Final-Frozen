package com.example.mes.controller;

import com.example.mes.common.ApiResponse;
import com.example.mes.entity.WorkOrder;
import com.example.mes.service.WorkOrderService;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/work-orders")
public class WorkOrderController {
    private final WorkOrderService service;
    public WorkOrderController(WorkOrderService service) { this.service = service; }
    @GetMapping public ApiResponse<List<WorkOrder>> list(){return ApiResponse.ok(service.list());}
    @GetMapping("/{id}") public ApiResponse<WorkOrder> get(@PathVariable Long id){return ApiResponse.ok(service.get(id));}
    @PostMapping public ApiResponse<WorkOrder> create(@RequestBody WorkOrder e){return ApiResponse.ok("created",service.create(e));}
    @PutMapping("/{id}") public ApiResponse<WorkOrder> update(@PathVariable Long id,@RequestBody WorkOrder e){return ApiResponse.ok(service.update(id,e));}
    @DeleteMapping("/{id}") public ApiResponse<Void> delete(@PathVariable Long id){service.delete(id);return ApiResponse.ok(null);}
}
