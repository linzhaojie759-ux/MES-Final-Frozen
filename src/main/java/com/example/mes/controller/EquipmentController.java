package com.example.mes.controller;

import com.example.mes.common.ApiResponse;
import com.example.mes.entity.Equipment;
import com.example.mes.service.EquipmentService;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/equipment")
public class EquipmentController {
    private final EquipmentService service;
    public EquipmentController(EquipmentService service) { this.service = service; }
    @GetMapping public ApiResponse<List<Equipment>> list(){return ApiResponse.ok(service.list());}
    @GetMapping("/{id}") public ApiResponse<Equipment> get(@PathVariable Long id){return ApiResponse.ok(service.get(id));}
    @PostMapping public ApiResponse<Equipment> create(@RequestBody Equipment e){return ApiResponse.ok("created",service.create(e));}
    @PutMapping("/{id}") public ApiResponse<Equipment> update(@PathVariable Long id,@RequestBody Equipment e){return ApiResponse.ok(service.update(id,e));}
    @DeleteMapping("/{id}") public ApiResponse<Void> delete(@PathVariable Long id){service.delete(id);return ApiResponse.ok(null);}
}
