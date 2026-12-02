package com.example.mes;

import com.example.mes.dto.StrategyOptions;
import com.example.mes.entity.*;
import com.example.mes.service.ScheduleExecutionService;
import org.junit.jupiter.api.Test;
import java.lang.reflect.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class SchedulingCoreTest {
    final LocalDateTime start=LocalDateTime.of(2026,12,1,8,0);
    WorkOrder order(long id,int priority,int ready) { WorkOrder o=new WorkOrder();o.setId(id);o.setWorkOrderNo("W"+id);o.setPriority(priority);o.setDueTime(start.plusDays(1));o.setMaterialReady(ready);return o; }
    Operation op(long id,long order,Long predecessor,String type,int minutes) { Operation o=new Operation();o.setId(id);o.setWorkOrderId(order);o.setPredecessorOperationId(predecessor);o.setRequiredEquipmentType(type);o.setStandardMinutes(BigDecimal.valueOf(minutes));o.setSequenceNo((int)id);o.setStatus("WAITING");return o; }
    Equipment equipment(String type,String status) { Equipment e=new Equipment();e.setId(1L);e.setEquipmentCode("E1");e.setEquipmentType(type);e.setStatus(status);return e; }
    Shift shift() { Shift s=new Shift();s.setStartTime(LocalTime.of(8,0));s.setEndTime(LocalTime.of(17,0));return s; }
    @SuppressWarnings("unchecked") List<ScheduleResultDetail>[] simulate(List<WorkOrder> orders,List<Operation> ops,List<Equipment> eq,List<ScheduleResultDetail> reservations,Map<Long,Operation> external,StrategyOptions options) throws Exception {
        return simulate(orders, ops, eq, reservations, external, options, "PRIORITY_EDD_SPT");
    }
    @SuppressWarnings("unchecked")
    List<ScheduleResultDetail>[] simulate(List<WorkOrder> orders,List<Operation> ops,List<Equipment> eq,List<ScheduleResultDetail> reservations,Map<Long,Operation> external,StrategyOptions options,String strategy) throws Exception {
        var service=new ScheduleExecutionService(null,null,null,null,null,null,null,null,null);
        Method m=ScheduleExecutionService.class.getDeclaredMethod("simulate",List.class,List.class,List.class,List.class,List.class,String.class,StrategyOptions.class,Map.class,LocalDateTime.class);
        m.setAccessible(true); Object result=m.invoke(service,orders,ops,eq,List.of(shift()),reservations,strategy,options,external,start);
        Field a=result.getClass().getDeclaredField("scheduled"), b=result.getClass().getDeclaredField("unscheduled");a.setAccessible(true);b.setAccessible(true);
        return new List[]{(List<ScheduleResultDetail>)a.get(result),(List<ScheduleResultDetail>)b.get(result)};
    }
    @Test void batchMinutesAndShiftBoundaryPreservePrecedence() throws Exception {
        WorkOrder batch = order(1, 5, 1);
        batch.setQuantity(100);
        Operation first = op(1, 1, null, "CUT", 539);
        first.setStandardMinutes(new BigDecimal("539.25"));
        var rows = simulate(List.of(batch), List.of(first, op(2, 1, 1L, "CUT", 20)),
                List.of(equipment("CUT", "AVAILABLE")), List.of(), Map.of(), defaults())[0];
        assertEquals(2, rows.size());
        assertEquals(start.plusHours(9), rows.get(0).getPlannedEnd());
        assertEquals(start.plusDays(1), rows.get(1).getPlannedStart());
        assertEquals(start.plusDays(1).plusMinutes(20), rows.get(1).getPlannedEnd());
    }

    @Test void comparePriorityDueDateAndProcessingTimeOnIdenticalFixture() throws Exception {
        WorkOrder early = order(1, 1, 1);
        early.setDueTime(start.plusMinutes(35));
        WorkOrder longBatch = order(2, 9, 1);
        WorkOrder shortBatch = order(3, 9, 1);
        WorkOrder blocked = order(4, 0, 0);
        var orders = List.of(early, longBatch, shortBatch, blocked);
        var ops = List.of(op(1,1,null,"CUT",30), op(2,2,null,"CUT",60),
                op(3,3,null,"CUT",20), op(4,4,null,"CUT",10));
        var equipment = List.of(equipment("CUT","AVAILABLE"));
        var mixed = simulate(orders, ops, equipment, List.of(), Map.of(), defaults(), "PRIORITY_EDD_SPT");
        var edd = simulate(orders, ops, equipment, List.of(), Map.of(), defaults(), "EDD");
        assertEquals(List.of(3L,2L,1L), mixed[0].stream().map(ScheduleResultDetail::getWorkOrderId).toList());
        assertEquals(List.of(1L,2L,3L), edd[0].stream().map(ScheduleResultDetail::getWorkOrderId).toList());
        for (var run : List.of(mixed, edd)) {
            assertEquals("MATERIAL_NOT_READY", run[1].get(0).getConflictReason());
            assertEquals(start.plusMinutes(110), run[0].get(2).getPlannedEnd());
        }
        var mixedDelivery = com.example.mes.service.DeliveryMetrics.calculate(orders, ops, mixed[0]);
        var eddDelivery = com.example.mes.service.DeliveryMetrics.calculate(orders, ops, edd[0]);
        assertEquals(2, mixedDelivery.onTimeOrders());
        assertEquals(3, eddDelivery.onTimeOrders());
        System.out.println("SIMULATION: 3 scheduled, 1 blocked, 110 minutes, utilization 110/540 (20.37%), on-time mixed=2 EDD=3");
    }

    StrategyOptions defaults(){return StrategyOptions.from(Map.of());}
    @Test void normal() throws Exception {var r=simulate(List.of(order(1,5,1)),List.of(op(1,1,null,"CUT",20)),List.of(equipment("CUT","AVAILABLE")),List.of(),Map.of(),defaults());assertEquals(1,r[0].size());assertEquals(start,r[0].get(0).getPlannedStart());}
    @Test void materialNotReady() throws Exception {var r=simulate(List.of(order(1,5,0)),List.of(op(1,1,null,"CUT",20)),List.of(equipment("CUT","AVAILABLE")),List.of(),Map.of(),defaults());assertEquals("MATERIAL_NOT_READY",r[1].get(0).getConflictReason());}
    @Test void missingPredecessorBlocksOperation() throws Exception {var r=simulate(List.of(order(1,5,1)),List.of(op(2,1,99L,"CUT",20)),List.of(equipment("CUT","AVAILABLE")),List.of(),Map.of(),defaults());assertEquals("PREDECESSOR_NOT_SCHEDULED_OR_CYCLE",r[1].get(0).getConflictReason());}
    @Test void externalCompletedPredecessorAllowsOperation() throws Exception {Operation prev=op(99,2,null,"CUT",10);prev.setStatus("COMPLETED");var r=simulate(List.of(order(1,5,1)),List.of(op(2,1,99L,"CUT",20)),List.of(equipment("CUT","AVAILABLE")),List.of(),Map.of(99L,prev),defaults());assertEquals(1,r[0].size());}
    @Test void equipmentUnavailable() throws Exception {var r=simulate(List.of(order(1,5,1)),List.of(op(1,1,null,"CUT",20)),List.of(equipment("CUT","MAINTENANCE")),List.of(),Map.of(),defaults());assertEquals("NO_MATCHING_AVAILABLE_EQUIPMENT",r[1].get(0).getConflictReason());}
    @Test void wrongEquipmentType() throws Exception {var r=simulate(List.of(order(1,5,1)),List.of(op(1,1,null,"CUT",20)),List.of(equipment("SEW","AVAILABLE")),List.of(),Map.of(),defaults());assertEquals(0,r[0].size());}
    @Test void conflictMovesStartToReservationEnd() throws Exception {var d=new ScheduleResultDetail();d.setEquipmentId(1L);d.setOperationId(99L);d.setPlannedStart(start);d.setPlannedEnd(start.plusMinutes(30));var r=simulate(List.of(order(1,5,1)),List.of(op(1,1,null,"CUT",20)),List.of(equipment("CUT","AVAILABLE")),List.of(d),Map.of(),defaults());assertEquals(start.plusMinutes(30),r[0].get(0).getPlannedStart());}
    @Test void explicitPriorityDirectionChangesFirstOperation() throws Exception {var orders=List.of(order(1,9,1),order(2,1,1));var ops=List.of(op(1,1,null,"CUT",20),op(2,2,null,"CUT",20));var r=simulate(orders,ops,List.of(equipment("CUT","AVAILABLE")),List.of(),Map.of(),StrategyOptions.from(Map.of("priorityRule","ASC")));assertEquals(2L,r[0].get(0).getWorkOrderId());}
    @Test void cycleBlocksBoth() throws Exception {var r=simulate(List.of(order(1,5,1)),List.of(op(1,1,2L,"CUT",20),op(2,1,1L,"CUT",20)),List.of(equipment("CUT","AVAILABLE")),List.of(),Map.of(),defaults());assertEquals(2,r[1].size());assertTrue(r[0].isEmpty());}
}
