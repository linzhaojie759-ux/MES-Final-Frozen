package com.example.mes;
import com.example.mes.entity.*;
import com.example.mes.service.DeliveryMetrics;
import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class DeliveryMetricsTest {
    @Test void separatesOnTimeLateAndIncomplete() {
        var due=LocalDateTime.of(2026,12,1,12,0);
        WorkOrder a=new WorkOrder();a.setId(1L);a.setDueTime(due);
        WorkOrder b=new WorkOrder();b.setId(2L);b.setDueTime(due);
        WorkOrder c=new WorkOrder();c.setId(3L);c.setDueTime(due);
        Operation x=new Operation();x.setId(10L);x.setWorkOrderId(1L);
        Operation y=new Operation();y.setId(20L);y.setWorkOrderId(2L);
        Operation z=new Operation();z.setId(30L);z.setWorkOrderId(3L);
        ScheduleResultDetail dx=new ScheduleResultDetail();dx.setOperationId(10L);dx.setPlannedEnd(due);
        ScheduleResultDetail dy=new ScheduleResultDetail();dy.setOperationId(20L);dy.setPlannedEnd(due.plusMinutes(1));
        var m=DeliveryMetrics.calculate(List.of(a,b,c),List.of(x,y,z),List.of(dx,dy));
        assertEquals(1,m.onTimeOrders());assertEquals(1,m.lateOrders());assertEquals(1,m.incompleteOrders());
        assertEquals(0,m.onTimeDeliveryRatePct().compareTo(new java.math.BigDecimal("50.00")));
    }
    @Test void zeroDenominatorIsZero() {assertEquals(0,DeliveryMetrics.calculate(List.of(),List.of(),List.of()).onTimeDeliveryRatePct().signum());}
}
