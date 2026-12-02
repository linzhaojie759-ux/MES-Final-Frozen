package com.example.mes.service;

import com.example.mes.entity.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/** 已经实际完工但没有计划结束时间的历史工序无法判断交期，按未完整排产统计。 */
public record DeliveryMetrics(int onTimeOrders, int lateOrders, int incompleteOrders, BigDecimal onTimeDeliveryRatePct) {
    public static DeliveryMetrics calculate(List<WorkOrder> orders, List<Operation> operations, List<ScheduleResultDetail> scheduled) {
        Map<Long,List<Operation>> byOrder=operations.stream().collect(Collectors.groupingBy(Operation::getWorkOrderId));
        Map<Long,LocalDateTime> ends=scheduled.stream().filter(d -> d.getPlannedEnd()!=null)
                .collect(Collectors.toMap(ScheduleResultDetail::getOperationId,ScheduleResultDetail::getPlannedEnd));
        int onTime=0,late=0,incomplete=0;
        for (WorkOrder o:orders) {
            List<Operation> ops=byOrder.getOrDefault(o.getId(),List.of());
            if (ops.isEmpty() || o.getDueTime()==null || ops.stream().anyMatch(op -> !ends.containsKey(op.getId()))) { incomplete++; continue; }
            LocalDateTime end=ops.stream().map(op->ends.get(op.getId())).max(LocalDateTime::compareTo).orElseThrow();
            if (!end.isAfter(o.getDueTime())) onTime++; else late++;
        }
        BigDecimal rate=onTime+late==0 ? BigDecimal.ZERO : BigDecimal.valueOf(onTime*100.0/(onTime+late)).setScale(2,RoundingMode.HALF_UP);
        return new DeliveryMetrics(onTime,late,incomplete,rate);
    }
}
