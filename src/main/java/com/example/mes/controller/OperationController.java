package com.example.mes.controller;

import com.example.mes.common.ApiResponse;
import com.example.mes.entity.Operation;
import com.example.mes.service.OperationService;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/operations")
public class OperationController {
    private final OperationService service;
    public OperationController(OperationService service) { this.service = service; }
    @GetMapping public ApiResponse<List<Operation>> list(){return ApiResponse.ok(service.list());}
    @GetMapping("/{id}") public ApiResponse<Operation> get(@PathVariable Long id){return ApiResponse.ok(service.get(id));}
    @PostMapping public ApiResponse<Operation> create(@RequestBody Operation e){return ApiResponse.ok("created",service.create(e));}
    @PutMapping("/{id}") public ApiResponse<Operation> update(@PathVariable Long id,@RequestBody Operation e){return ApiResponse.ok(service.update(id,e));}
    @DeleteMapping("/{id}") public ApiResponse<Void> delete(@PathVariable Long id){service.delete(id);return ApiResponse.ok(null);}
}
