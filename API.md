# MES 接口索引与实测入口

统一响应包含 success、message、data。业务拒绝返回 400，数据库约束冲突由全局处理器返回 409。以下接口实际请求与响应见 evidence/mes-http-evidence.jsonl。示例请求数据由 scripts/Test-MesWorkflow.ps1 生成，历史接口示例见 project_audit。

| 流程 | 方法与接口 | 输入和响应重点 |
|---|---|---|
| 建订单及工单 | POST /api/production-orders；POST /api/production-orders/{id}/work-orders | 订单号、产品、数量、交期；工单号、数量、优先级、齐套标识。返回订单 id 或 workOrderId |
| 工序与设备 | /api/operations、/api/equipment、/api/work-orders | GET/POST 集合，GET/PUT/DELETE 单笔。工序接工单 ID、序号、可选前置、设备类型和标准分钟 |
| 排产 | POST/GET /api/schedule-tasks；POST /api/schedule-tasks/{taskId}/execute | 提交 strategyType、workOrderIds、可选 parameters。执行事务保存结果并发布可排生产任务，重试复用结果 |
| 查询排产 | GET /api/schedule-results/{taskId}；GET /api/schedule-tasks/{taskId}/compare | 可按工单、设备、日期及 detailStatus 筛选。UNSCHEDULED 只与工单条件组合；compare 为同输入策略模拟 |
| 生产任务 | GET /api/production-tasks；GET /api/production-tasks/{id} | 集合支持 status、workOrderId；返回明细、工单、工序、设备、计划时间和任务状态 |
| 人员和领取 | POST /api/employees；POST /api/employees/{id}/shifts；POST /api/production-tasks/{id}/claim | 员工编号、姓名，班次编号及业务日，领取使用 employeeShiftId |
| 报工 | POST/GET /api/work-reports；PATCH /api/work-reports/{id}/exception；POST /api/work-reports/{id}/review | 提交任务、员工班次、提交键、完成/合格/不良量、分钟、实际开始时间；异常 reason；审核 approve。查询可按任务、员工、状态 |
| 薪资规则 | POST/GET /api/payroll-rules；PATCH /api/payroll-rules/{id}/close | 工序、可选员工、PIECE/TIME、费率、有效期。关闭规则需 operationId 和 effectiveTo |
| 工资计算与对账 | POST /api/payroll/calculate；GET /api/payroll/details；GET /api/payroll/summary | 计算仅接收 workReportId；明细保留规则、基数、费率和金额；查询按 employeeId、shiftId、from/to，日期左闭右开 |

报工实际时间使用 ISO 本地日期时间、秒精度。计时费率按小时，核算以实际报工分钟换算。审核通过接口在同一事务内自动计算并保存工资。无生效工资规则时返回 400，并回滚审核。手动核算接口继续支持查询式重试和历史已审核记录的补算。重复审核和重复核算复用原明细。
