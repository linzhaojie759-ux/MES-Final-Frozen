package com.example.mes.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.example.mes.common.BusinessException;
import com.example.mes.dto.StrategyOptions;
import com.example.mes.entity.*;
import com.example.mes.mapper.*;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 实验三核心：读取实验二任务快照，执行规则排产并保存结果。
 * 推荐策略：优先级降序 -> EDD交期升序 -> SPT加工分钟升序。
 * 备选策略：EDD交期升序（其余约束保持完全相同）。
 */
@Service
public class ScheduleExecutionService {
    private final ScheduleTaskMapper taskMapper;
    private final WorkOrderMapper workOrderMapper;
    private final OperationMapper operationMapper;
    private final EquipmentMapper equipmentMapper;
    private final ShiftMapper shiftMapper;
    private final ScheduleResultMapper resultMapper;
    private final ScheduleResultDetailMapper detailMapper;
    private final ObjectMapper objectMapper;
    private final ProductionTaskMapper productionTaskMapper;

    public ScheduleExecutionService(ScheduleTaskMapper taskMapper,
                                    WorkOrderMapper workOrderMapper,
                                    OperationMapper operationMapper,
                                    EquipmentMapper equipmentMapper,
                                    ShiftMapper shiftMapper,
                                    ScheduleResultMapper resultMapper,
                                    ScheduleResultDetailMapper detailMapper,
                                    ObjectMapper objectMapper, ProductionTaskMapper productionTaskMapper) {
        this.taskMapper = taskMapper;
        this.workOrderMapper = workOrderMapper;
        this.operationMapper = operationMapper;
        this.equipmentMapper = equipmentMapper;
        this.shiftMapper = shiftMapper;
        this.resultMapper = resultMapper;
        this.detailMapper = detailMapper;
        this.objectMapper = objectMapper;
        this.productionTaskMapper = productionTaskMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> execute(Long taskId, String requestedStrategy) {
        ScheduleTask task = taskMapper.lockById(taskId);
        if (task == null) throw new BusinessException("排产任务不存在，taskId=" + taskId);

        // 串行化设备资源分配，避免两个任务同时读取空闲时段并写入重叠计划。
        List<Equipment> lockedEquipment = equipmentMapper.lockAll();

        ScheduleResult old = resultMapper.selectOne(
                new QueryWrapper<ScheduleResult>().eq("task_id", taskId));
        if (old != null) {
            return buildResultView(task, old, detailMapper.selectList(
                    new QueryWrapper<ScheduleResultDetail>().eq("result_id", old.getId())));
        }

        String strategy = normalizeStrategy(requestedStrategy == null ? task.getStrategyType() : requestedStrategy);
        String taskStrategy = normalizeStrategy(task.getStrategyType());
        if (!taskStrategy.equals(strategy)) {
            throw new BusinessException("执行策略必须与任务快照一致；任务策略=" + taskStrategy);
        }
        StrategyOptions options = StrategyOptions.parse(task.getParamsSnapshot(), objectMapper);
        if (!options.materialReadyRequired() || !options.precedenceRequired()
                || !options.equipmentTypeMatchRequired() || !options.shiftWindowRequired()
                || !options.resourceNoOverlapRequired()) {
            throw new BusinessException("正式排产必须启用全部硬约束");
        }
        List<Long> orderIds = parseIds(task.getWorkOrderIds());
        if (orderIds.isEmpty()) throw new BusinessException("排产任务工单范围为空");

        List<WorkOrder> orders = workOrderMapper.selectBatchIds(orderIds);
        Map<Long, WorkOrder> orderMap = orders.stream()
                .collect(Collectors.toMap(WorkOrder::getId, x -> x));
        List<Long> missing = orderIds.stream().filter(id -> !orderMap.containsKey(id)).toList();
        if (!missing.isEmpty()) throw new BusinessException("任务引用的工单不存在：" + missing);

        List<Operation> operations = operationMapper.selectList(
                new QueryWrapper<Operation>().in("work_order_id", orderIds)
                        .orderByAsc("work_order_id", "sequence_no"));
        List<Equipment> equipment = lockedEquipment;
        List<Shift> shifts = shiftMapper.selectList(
                new QueryWrapper<Shift>().eq("enabled", 1).orderByAsc("start_time"));
        if (operations.isEmpty()) throw new BusinessException("所选工单没有可排工序");
        if (options.shiftWindowRequired() && shifts.isEmpty()) throw new BusinessException("没有启用的生产班次，无法执行排产");

        List<ScheduleResultDetail> existingDetails = detailMapper.selectList(
                new QueryWrapper<ScheduleResultDetail>().eq("detail_status", "SCHEDULED"));
        Simulation simulation = simulate(orders, operations, equipment, shifts, existingDetails, strategy, options, loadExternalPredecessors(operations), LocalDateTime.now().withSecond(0).withNano(0));

        ScheduleResult result = new ScheduleResult();
        result.setTaskId(taskId);
        result.setScheduledCount(simulation.scheduled.size());
        result.setUnscheduledCount(simulation.unscheduled.size());
        result.setResultStatus(simulation.unscheduled.isEmpty() ? "COMPLETED" :
                (simulation.scheduled.isEmpty() ? "FAILED" : "PARTIAL"));
        result.setSummary("策略=" + strategy + "；总工序=" + operations.size()
                + "；已排=" + simulation.scheduled.size()
                + "；未排=" + simulation.unscheduled.size());
        result.setCreatedAt(LocalDateTime.now());
        resultMapper.insert(result);

        List<ScheduleResultDetail> rows = new ArrayList<>();
        rows.addAll(simulation.scheduled);
        rows.addAll(simulation.unscheduled);
        for (ScheduleResultDetail row : rows) row.setResultId(result.getId());
        for (ScheduleResultDetail row : rows) {
            detailMapper.insert(row);
            if ("SCHEDULED".equals(row.getDetailStatus())) {
                productionTaskMapper.release(row.getId(), orderMap.get(row.getWorkOrderId()).getQuantity());
            }
        }

        task.setStatus(result.getResultStatus());
        task.setSubmitMessage("排产执行完成：" + result.getSummary());
        taskMapper.updateById(task);

        return buildResultView(task, result, rows);
    }

    /** 同一批输入、同一硬约束，分别模拟推荐策略与EDD，不写入数据库。 */
    @Transactional(readOnly = true)
    public Map<String, Object> compare(Long taskId) {
        ScheduleTask task = taskMapper.selectById(taskId);
        if (task == null) throw new BusinessException("排产任务不存在，taskId=" + taskId);
        StrategyOptions options = StrategyOptions.parse(task.getParamsSnapshot(), objectMapper);
        List<Long> ids = parseIds(task.getWorkOrderIds());
        List<WorkOrder> orders = workOrderMapper.selectBatchIds(ids);
        if (orders.size() != ids.size()) throw new BusinessException("任务包含不存在的工单");
        List<Operation> operations = operationMapper.selectList(
                new QueryWrapper<Operation>().in("work_order_id", ids).orderByAsc("work_order_id", "sequence_no"));
        List<Equipment> equipment = equipmentMapper.selectList(null);
        List<Shift> shifts = shiftMapper.selectList(new QueryWrapper<Shift>().eq("enabled", 1).orderByAsc("start_time"));
        List<ScheduleResultDetail> existing = detailMapper.selectList(
                new QueryWrapper<ScheduleResultDetail>().eq("detail_status", "SCHEDULED"));
        ScheduleResult ownResult = resultMapper.selectOne(new QueryWrapper<ScheduleResult>().eq("task_id", taskId));
        if (ownResult != null) existing.removeIf(d -> Objects.equals(d.getResultId(), ownResult.getId()));
        LocalDateTime simulationStart = LocalDateTime.now().withSecond(0).withNano(0);
        Map<Long, Operation> externalPredecessors = loadExternalPredecessors(operations);

        long t1 = System.nanoTime();
        Simulation recommended = simulate(orders, operations, equipment, shifts, existing, "PRIORITY_EDD_SPT", options, externalPredecessors, simulationStart);
        long recommendedMs = (System.nanoTime() - t1) / 1_000_000;
        long t2 = System.nanoTime();
        Simulation edd = simulate(orders, operations, equipment, shifts, existing, "EDD", options, externalPredecessors, simulationStart);
        long eddMs = (System.nanoTime() - t2) / 1_000_000;

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("taskId", taskId);
        out.put("sameInputAndConstraints", true);
        out.put("simulation", true);
        out.put("simulationStart", simulationStart);
        out.put("recommended", metrics(recommended, operations, orders, equipment, shifts, recommendedMs));
        out.put("edd", metrics(edd, operations, orders, equipment, shifts, eddMs));
        out.put("note", "对照为内存模拟，不写入正式排产结果；耗时仅代表本机本次样例，不能视为压力测试结论。");
        return out;
    }

    public Map<String, Object> getResult(Long taskId, Long workOrderId, Long equipmentId,
                                         LocalDate fromDate, LocalDate toDate, String detailStatus) {
        ScheduleResult result = resultMapper.selectOne(
                new QueryWrapper<ScheduleResult>().eq("task_id", taskId));
        if (result == null) throw new BusinessException("该任务尚无排产结果");
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new BusinessException("开始日期不能晚于结束日期");
        }
        QueryWrapper<ScheduleResultDetail> q = new QueryWrapper<ScheduleResultDetail>()
                .eq("result_id", result.getId());
        if (detailStatus != null) {
            if (!Set.of("SCHEDULED", "UNSCHEDULED").contains(detailStatus)) {
                throw new BusinessException("排产明细状态必须为 SCHEDULED 或 UNSCHEDULED");
            }
            if ("UNSCHEDULED".equals(detailStatus) && (equipmentId != null || fromDate != null || toDate != null)) {
                throw new BusinessException("未排产明细没有设备或计划日期，请按工单筛选");
            }
            q.eq("detail_status", detailStatus);
        }
        if (workOrderId != null) q.eq("work_order_id", workOrderId);
        if (equipmentId != null) q.eq("equipment_id", equipmentId);
        if (fromDate != null) q.ge("planned_start", fromDate.atStartOfDay());
        if (toDate != null) q.lt("planned_start", toDate.plusDays(1).atStartOfDay());
        List<ScheduleResultDetail> details = detailMapper.selectList(q.orderByAsc("planned_start"));
        Map<String, Object> out = buildResultView(taskMapper.selectById(taskId), result, details);
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("workOrderId", workOrderId);
        filters.put("equipmentId", equipmentId);
        if (detailStatus != null) filters.put("detailStatus", detailStatus);
        filters.put("fromDate", fromDate);
        filters.put("toDate", toDate);
        out.put("filters", filters);
        return out;
    }

    private String normalizeStrategy(String strategy) {
        if ("PRIORITY_EDD_SPT".equalsIgnoreCase(strategy)) return "PRIORITY_EDD_SPT";
        if ("EDD".equalsIgnoreCase(strategy)) return "EDD";
        throw new BusinessException("不支持的排产策略：" + strategy);
    }

    private List<Long> parseIds(String json) {
        try { return objectMapper.readValue(json, new TypeReference<List<Long>>() {}); }
        catch (Exception e) { throw new BusinessException("排产任务工单范围格式错误"); }
    }

    private Map<Long, Operation> loadExternalPredecessors(List<Operation> ops) {
        Set<Long> ids = ops.stream().map(Operation::getId).collect(Collectors.toSet());
        List<Long> external = ops.stream().map(Operation::getPredecessorOperationId).filter(Objects::nonNull)
                .filter(id -> !ids.contains(id)).distinct().toList();
        if (external.isEmpty()) return Map.of();
        return operationMapper.selectBatchIds(external).stream().collect(Collectors.toMap(Operation::getId, x -> x));
    }

    private Simulation simulate(List<WorkOrder> orders, List<Operation> operations,
                                List<Equipment> equipment, List<Shift> shifts,
                                List<ScheduleResultDetail> existing, String strategy, StrategyOptions options,
                                Map<Long, Operation> externalPredecessors, LocalDateTime now) {
        Simulation sim = new Simulation();
        Map<Long, Long> predecessors = new HashMap<>();
        Map<Long, Long> lastByOrder = new HashMap<>();
        operations.stream()
                .sorted(Comparator.comparing(Operation::getSequenceNo, Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(Operation::getId))
                .forEach(op -> {
                    Long previous = lastByOrder.put(op.getWorkOrderId(), op.getId());
                    predecessors.put(op.getId(), op.getPredecessorOperationId() == null
                            ? previous : op.getPredecessorOperationId());
                });
        Map<Long, WorkOrder> orderMap = orders.stream().collect(Collectors.toMap(WorkOrder::getId, x -> x));
        Map<Long, Operation> opMap = operations.stream().collect(Collectors.toMap(Operation::getId, x -> x));
        opMap.putAll(externalPredecessors);
        Set<Long> pending = operations.stream().map(Operation::getId).collect(Collectors.toCollection(LinkedHashSet::new));
        Set<Long> completed = operations.stream()
                .filter(o -> "COMPLETED".equalsIgnoreCase(o.getStatus()) || "DONE".equalsIgnoreCase(o.getStatus()))
                .map(Operation::getId).collect(Collectors.toSet());
        pending.removeAll(completed);

        List<Reservation> reservations = new ArrayList<>();
        Map<Long, LocalDateTime> plannedEndByOperation = new HashMap<>();
        for (ScheduleResultDetail d : existing) {
            if (d.getEquipmentId() != null && d.getPlannedStart() != null && d.getPlannedEnd() != null) {
                reservations.add(new Reservation(d.getEquipmentId(), d.getPlannedStart(), d.getPlannedEnd()));
                plannedEndByOperation.merge(d.getOperationId(), d.getPlannedEnd(),
                        (first, second) -> first.isAfter(second) ? first : second);
            }
        }
        Set<Long> alreadyScheduled = existing.stream().map(ScheduleResultDetail::getOperationId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        for (Operation op : operations) {
            if (pending.contains(op.getId()) && alreadyScheduled.contains(op.getId())) {
                pending.remove(op.getId());
                sim.unscheduled.add(detail(op, "OPERATION_ALREADY_SCHEDULED"));
            }
        }

        for (Operation op : operations) {
            WorkOrder order = orderMap.get(op.getWorkOrderId());
            if (pending.contains(op.getId()) && (order.getQuantity() != null && order.getQuantity() <= 0
                    || "CANCELLED".equals(order.getStatus()) || "COMPLETED".equals(order.getStatus()))) {
                pending.remove(op.getId());
                sim.unscheduled.add(detail(op, "WORK_ORDER_NOT_ELIGIBLE"));
            }
        }

        for (WorkOrder order : orders) {
            if (options.materialReadyRequired() && (order.getMaterialReady() == null || order.getMaterialReady() != 1)) {
                for (Operation op : operations) if (Objects.equals(op.getWorkOrderId(), order.getId()) && pending.contains(op.getId())) {
                    pending.remove(op.getId());
                    sim.unscheduled.add(detail(op, "MATERIAL_NOT_READY"));
                }
            }
        }

        Comparator<Operation> comparator = (a, b) -> {
            WorkOrder wa = orderMap.get(a.getWorkOrderId());
            WorkOrder wb = orderMap.get(b.getWorkOrderId());
            if ("PRIORITY_EDD_SPT".equals(strategy)) {
                int p = "DESC".equals(options.priorityRule()) ? Integer.compare(nvl(wb.getPriority()), nvl(wa.getPriority())) : Integer.compare(nvl(wa.getPriority()), nvl(wb.getPriority()));
                if (p != 0) return p;
            }
            int due = compareNullable(wa.getDueTime(), wb.getDueTime());
            if ("DESC".equals(options.dueDateRule()) && !"EDD".equals(strategy)) due = -due;
            if (due != 0) return due;
            // EDD 只以交期为业务排序依据；推荐策略才在同优先级、同交期时
            // 使用 SPT。这样两种策略的对照口径清晰且可复现。
            if ("PRIORITY_EDD_SPT".equals(strategy)) {
                int duration = Comparator.nullsLast(BigDecimal::compareTo).compare(a.getStandardMinutes(), b.getStandardMinutes());
                if ("DESC".equals(options.processingTimeRule())) duration = -duration;
                if (duration != 0) return duration;
            }
            int order = wa.getWorkOrderNo().compareTo(wb.getWorkOrderNo());
            if (order != 0) return order;
            return Integer.compare(nvl(a.getSequenceNo()), nvl(b.getSequenceNo()));
        };

        int guard = operations.size() + 1;
        while (!pending.isEmpty() && guard-- > 0) {
            List<Operation> ready = pending.stream().map(opMap::get).filter(Objects::nonNull)
                    .filter(op -> {
                        Long previous = predecessors.get(op.getId());
                        return !options.precedenceRequired() || previous == null
                                || plannedEndByOperation.containsKey(previous) || completed.contains(previous)
                                || predecessorCompletedInDb(previous, opMap);
                    })
                    .sorted(comparator).toList();
            if (ready.isEmpty()) break;
            Operation op = ready.get(0);
            pending.remove(op.getId());
            WorkOrder order = orderMap.get(op.getWorkOrderId());
            if (options.materialReadyRequired() && (order.getMaterialReady() == null || order.getMaterialReady() != 1)) continue;

            List<Equipment> matches = equipment.stream()
                    .filter(e -> !options.equipmentTypeMatchRequired() || Objects.equals(e.getEquipmentType(), op.getRequiredEquipmentType()))
                    .filter(e -> "AVAILABLE".equalsIgnoreCase(e.getStatus()))
                    .sorted(Comparator.comparing(e -> e.getEquipmentCode()))
                    .toList();
            LocalDateTime predecessorEnd = !options.precedenceRequired() ? now
                    : plannedEndByOperation.getOrDefault(predecessors.get(op.getId()), now);
            Allocation best = null;
            for (Equipment e : matches) {
                Allocation allocation = findSlot(e, op, shifts, reservations, now, predecessorEnd, options);
                if (allocation != null && (best == null || allocation.start.isBefore(best.start))) best = allocation;
            }
            Allocation allocation = best;
            if (allocation == null) {
                String reason = matches.isEmpty() ? "NO_MATCHING_AVAILABLE_EQUIPMENT"
                        : "SHIFT_OR_RESOURCE_TIME_CONFLICT";
                sim.unscheduled.add(detail(op, reason));
            } else {
                ScheduleResultDetail d = detail(op, null);
                d.setEquipmentId(allocation.equipmentId);
                d.setPlannedStart(allocation.start);
                d.setPlannedEnd(allocation.end);
                d.setDetailStatus("SCHEDULED");
                sim.scheduled.add(d);
                reservations.add(new Reservation(allocation.equipmentId, allocation.start, allocation.end));
                plannedEndByOperation.put(op.getId(), allocation.end);
                completed.add(op.getId());
            }
        }
        for (Long id : pending) {
            Operation op = opMap.get(id);
            if (op != null) sim.unscheduled.add(detail(op, "PREDECESSOR_NOT_SCHEDULED_OR_CYCLE"));
        }
        return sim;
    }

    private boolean predecessorCompletedInDb(Long predecessorId, Map<Long, Operation> opMap) {
        Operation predecessor = opMap.get(predecessorId);
        return predecessor != null && ("COMPLETED".equalsIgnoreCase(predecessor.getStatus())
                || "DONE".equalsIgnoreCase(predecessor.getStatus()));
    }

    private Allocation findSlot(Equipment e, Operation op, List<Shift> shifts,
                                List<Reservation> reservations, LocalDateTime now,
                                LocalDateTime predecessorEnd, StrategyOptions options) {
        // standard_minutes describes one batch operation for this work order.
        long minutes = op.getStandardMinutes() == null ? 0 :
                op.getStandardMinutes().setScale(0, java.math.RoundingMode.CEILING).longValueExact();
        if (minutes <= 0) return null;
        LocalDateTime cursor = predecessorEnd != null && predecessorEnd.isAfter(now)
                ? predecessorEnd : now;
        if (e.getAvailableFrom() != null && e.getAvailableFrom().isAfter(cursor))
            cursor = e.getAvailableFrom();
        if (!options.shiftWindowRequired()) {
            LocalDateTime candidate=cursor;
            while (true) {
                LocalDateTime finish=candidate.plusMinutes(minutes);
                if (e.getAvailableTo()!=null && finish.isAfter(e.getAvailableTo())) return null;
                final LocalDateTime start=candidate;
                Reservation conflict=options.resourceNoOverlapRequired() ? reservations.stream()
                        .filter(r -> r.equipmentId.equals(e.getId()) && start.isBefore(r.end) && finish.isAfter(r.start))
                        .min(Comparator.comparing(Reservation::end)).orElse(null) : null;
                if (conflict==null) return new Allocation(e.getId(),candidate,finish);
                candidate=conflict.end;
            }
        }
        LocalDate maxDate = cursor.toLocalDate().plusDays(180);
        for (LocalDate day = cursor.toLocalDate().minusDays(1); !day.isAfter(maxDate); day = day.plusDays(1)) {
            for (Shift shift : shifts) {
                LocalDateTime start = LocalDateTime.of(day, shift.getStartTime());
                LocalDateTime end = LocalDateTime.of(day, shift.getEndTime());
                if (!end.isAfter(start)) end = end.plusDays(1);
                LocalDateTime candidate = cursor.isAfter(start) ? cursor : start;
                if (e.getAvailableFrom() != null && candidate.isBefore(e.getAvailableFrom()))
                    candidate = e.getAvailableFrom();
                while (!candidate.isBefore(start) && candidate.plusMinutes(minutes).compareTo(end) <= 0) {
                    LocalDateTime finish = candidate.plusMinutes(minutes);
                    if (e.getAvailableTo() != null && finish.isAfter(e.getAvailableTo())) break;
                    final LocalDateTime slotStart = candidate;
                    Reservation conflict = !options.resourceNoOverlapRequired() ? null : reservations.stream()
                            .filter(r -> r.equipmentId.equals(e.getId())
                                    && slotStart.isBefore(r.end) && finish.isAfter(r.start))
                            .min(Comparator.comparing(Reservation::end)).orElse(null);
                    if (conflict == null) return new Allocation(e.getId(), candidate, finish);
                    candidate = conflict.end;
                }
            }
        }
        return null;
    }

    private ScheduleResultDetail detail(Operation op, String reason) {
        ScheduleResultDetail d = new ScheduleResultDetail();
        d.setWorkOrderId(op.getWorkOrderId());
        d.setOperationId(op.getId());
        d.setDetailStatus("UNSCHEDULED");
        d.setConflictReason(reason);
        return d;
    }

    private Map<String, Object> buildResultView(ScheduleTask task, ScheduleResult result,
                                                List<ScheduleResultDetail> details) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("taskId", task.getId());
        out.put("taskNo", task.getTaskNo());
        out.put("strategyType", task.getStrategyType());
        out.put("resultId", result.getId());
        out.put("resultStatus", result.getResultStatus());
        out.put("totalOperations", result.getScheduledCount() + result.getUnscheduledCount());
        out.put("scheduledOperations", result.getScheduledCount());
        out.put("unscheduledOperations", result.getUnscheduledCount());
        out.put("summary", result.getSummary());

        List<Long> operationIds = details.stream().map(ScheduleResultDetail::getOperationId)
                .filter(Objects::nonNull).distinct().toList();
        List<Long> workOrderIds = details.stream().map(ScheduleResultDetail::getWorkOrderId)
                .filter(Objects::nonNull).distinct().toList();
        List<Long> equipmentIds = details.stream().map(ScheduleResultDetail::getEquipmentId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, Operation> operationMap = operationIds.isEmpty() ? Map.of() :
                operationMapper.selectBatchIds(operationIds).stream()
                        .collect(Collectors.toMap(Operation::getId, x -> x));
        Map<Long, WorkOrder> workOrderMap = workOrderIds.isEmpty() ? Map.of() :
                workOrderMapper.selectBatchIds(workOrderIds).stream()
                        .collect(Collectors.toMap(WorkOrder::getId, x -> x));
        Map<Long, Equipment> equipmentMap = equipmentIds.isEmpty() ? Map.of() :
                equipmentMapper.selectBatchIds(equipmentIds).stream()
                        .collect(Collectors.toMap(Equipment::getId, x -> x));

        List<Map<String, Object>> detailViews = new ArrayList<>();
        for (ScheduleResultDetail d : details) {
            Operation op = operationMap.get(d.getOperationId());
            WorkOrder wo = workOrderMap.get(d.getWorkOrderId());
            Equipment eq = d.getEquipmentId() == null ? null : equipmentMap.get(d.getEquipmentId());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("detailId", d.getId());
            item.put("workOrderId", d.getWorkOrderId());
            item.put("workOrderNo", wo == null ? null : wo.getWorkOrderNo());
            item.put("operationId", d.getOperationId());
            item.put("operationCode", op == null ? null : op.getOperationCode());
            item.put("operationName", op == null ? null : op.getOperationName());
            item.put("equipmentId", d.getEquipmentId());
            item.put("equipmentCode", eq == null ? null : eq.getEquipmentCode());
            item.put("plannedStart", d.getPlannedStart());
            item.put("plannedEnd", d.getPlannedEnd());
            item.put("detailStatus", d.getDetailStatus());
            item.put("conflictReason", d.getConflictReason());
            detailViews.add(item);
        }
        out.put("details", detailViews);
        return out;
    }

    private Map<String, Object> metrics(Simulation sim, List<Operation> operations, List<WorkOrder> orders,
                                        List<Equipment> equipment, List<Shift> shifts, long elapsedMs) {
        int total = operations.size();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalOperations", total);
        m.put("scheduledOperations", sim.scheduled.size());
        m.put("unscheduledOperations", sim.unscheduled.size());
        m.put("completionRate", total == 0 ? 0 : BigDecimal.valueOf(sim.scheduled.size() * 100.0 / total)
                .setScale(2, java.math.RoundingMode.HALF_UP));
        m.put("makespanMinutes", makespan(sim.scheduled));
        m.put("equipmentUtilizationPct", utilization(sim.scheduled, equipment, shifts));
        m.put("plannedFinish", sim.scheduled.stream().map(ScheduleResultDetail::getPlannedEnd)
                .max(LocalDateTime::compareTo).orElse(null));
        m.put("plannedOperations", sim.scheduled);
        m.put("responseTimeMs", elapsedMs);
        DeliveryMetrics delivery=DeliveryMetrics.calculate(orders,operations,sim.scheduled);
        m.put("onTimeOrders",delivery.onTimeOrders()); m.put("lateOrders",delivery.lateOrders()); m.put("incompleteOrders",delivery.incompleteOrders());
        m.put("onTimeDeliveryRatePct",delivery.onTimeDeliveryRatePct());
        m.put("unscheduledReasons", sim.unscheduled.stream().collect(Collectors.groupingBy(
                ScheduleResultDetail::getConflictReason, Collectors.counting())));
        return m;
    }

    private BigDecimal utilization(List<ScheduleResultDetail> rows, List<Equipment> equipment, List<Shift> shifts) {
        long processing = rows.stream().filter(r -> r.getPlannedStart() != null && r.getPlannedEnd() != null)
                .mapToLong(r -> Duration.between(r.getPlannedStart(), r.getPlannedEnd()).toMinutes()).sum();
        if (rows.isEmpty()) return BigDecimal.ZERO;
        LocalDate first = rows.stream().map(ScheduleResultDetail::getPlannedStart)
                .filter(Objects::nonNull).map(LocalDateTime::toLocalDate).min(LocalDate::compareTo).orElse(LocalDate.now());
        LocalDate last = rows.stream().map(ScheduleResultDetail::getPlannedEnd)
                .filter(Objects::nonNull).map(LocalDateTime::toLocalDate).max(LocalDate::compareTo).orElse(first);
        long days = Math.max(1, Duration.between(first.atStartOfDay(), last.plusDays(1).atStartOfDay()).toDays());
        long oneDayShiftMinutes = shifts.stream()
                .mapToLong(sh -> {
                    long mins = Duration.between(sh.getStartTime(), sh.getEndTime()).toMinutes();
                    return mins > 0 ? mins : mins + 24 * 60;
                }).sum();
        long resourceCount = Math.max(1, equipment.stream().filter(e -> "AVAILABLE".equalsIgnoreCase(e.getStatus())).count());
        long capacity = Math.max(1, oneDayShiftMinutes * days * resourceCount);
        return BigDecimal.valueOf(processing * 100.0 / capacity)
                .setScale(2, java.math.RoundingMode.HALF_UP);
    }

    private long makespan(List<ScheduleResultDetail> rows) {
        if (rows.isEmpty()) return 0;
        LocalDateTime min = rows.stream().map(ScheduleResultDetail::getPlannedStart).min(LocalDateTime::compareTo).orElseThrow();
        LocalDateTime max = rows.stream().map(ScheduleResultDetail::getPlannedEnd).max(LocalDateTime::compareTo).orElseThrow();
        return Duration.between(min, max).toMinutes();
    }
    private int nvl(Integer v) { return v == null ? 0 : v; }
    private int compareNullable(LocalDateTime a, LocalDateTime b) {
        if (a == null && b == null) return 0;
        if (a == null) return 1;
        if (b == null) return -1;
        return a.compareTo(b);
    }

    private static class Simulation {
        final List<ScheduleResultDetail> scheduled = new ArrayList<>();
        final List<ScheduleResultDetail> unscheduled = new ArrayList<>();
    }
    private record Reservation(Long equipmentId, LocalDateTime start, LocalDateTime end) {}
    private record Allocation(Long equipmentId, LocalDateTime start, LocalDateTime end) {}
}
