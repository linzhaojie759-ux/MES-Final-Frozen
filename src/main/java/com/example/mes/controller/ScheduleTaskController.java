package com.example.mes.controller;

import com.example.mes.common.ApiResponse;
import com.example.mes.dto.ScheduleTaskRequest;
import com.example.mes.entity.ScheduleTask;
import com.example.mes.service.ScheduleTaskService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/schedule-tasks")
public class ScheduleTaskController {
    private final ScheduleTaskService service;
    public ScheduleTaskController(ScheduleTaskService service) { this.service = service; }

    @PostMapping
    public ApiResponse<ScheduleTask> submit(@Valid @RequestBody ScheduleTaskRequest request) {
        return ApiResponse.ok("排产任务提交成功", service.submit(request));
    }

    @GetMapping
    public ApiResponse<List<ScheduleTask>> list() {
        return ApiResponse.ok(service.list());
    }
}
