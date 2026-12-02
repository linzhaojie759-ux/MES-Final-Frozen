# 核心业务 ER 关系图

## 订单到车间任务

```mermaid
erDiagram
    PRODUCTION_ORDER o|--o{ WORK_ORDER : "production_order_id"
    WORK_ORDER ||--o{ OPERATION : "work_order_id"
    WORK_ORDER ||--o{ SCHEDULE_DETAIL : "work_order_id"
    OPERATION ||--o{ SCHEDULE_DETAIL : "operation_id"
    EQUIPMENT o|--o{ SCHEDULE_DETAIL : "equipment_id"
    SCHEDULE_TASK ||--o| SCHEDULE_RESULT : "task_id"
    SCHEDULE_RESULT ||--o{ SCHEDULE_DETAIL : "result_id"
    SCHEDULE_DETAIL ||--o| PRODUCTION_TASK : "schedule_detail_id"
```

## 员工报工到薪资

```mermaid
erDiagram
    PRODUCTION_TASK ||--o{ WORK_REPORT : "production_task_id"
    EMPLOYEE ||--o{ EMPLOYEE_SHIFT : "employee_id"
    SHIFT ||--o{ EMPLOYEE_SHIFT : "shift_id"
    EMPLOYEE_SHIFT ||--o{ WORK_REPORT : "employee_shift_id"
    WORK_REPORT ||--o| PAYROLL_DETAIL : "work_report_id"
    OPERATION ||--o{ PAYROLL_RULE : "operation_id"
    PAYROLL_RULE ||--o{ PAYROLL_DETAIL : "payroll_rule_id"
```

图中实体对应同名小写 `mes_` 表。SCHEDULE_DETAIL 对应 `mes_schedule_result_detail`。两个子图通过生产任务和工序衔接。图中的零或一用于历史工单订单来源、未排明细设备以及尚未产生的结果、任务或薪资记录。关系图表达 DDL 外键基数，发布及审核等跨表条件见关联说明。
