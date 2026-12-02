package com.example.mes;
import com.example.mes.common.BusinessException;
import com.example.mes.dto.ScheduleTaskRequest;
import com.example.mes.entity.*;
import com.example.mes.mapper.*;
import com.example.mes.service.ScheduleTaskService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.lang.reflect.Proxy;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class ScheduleTaskServiceTest {
    @SuppressWarnings("unchecked") private static <T> T proxy(Class<T> t, java.lang.reflect.InvocationHandler h) {
        return (T)Proxy.newProxyInstance(t.getClassLoader(),new Class<?>[]{t},h);
    }
    @Test void storesEightParametersWithGeneratedTaskId() throws Exception {
        List<StrategyParameter> saved=new ArrayList<>(); WorkOrder o=new WorkOrder(); o.setId(1L); o.setMaterialReady(1);
        var tasks=proxy(ScheduleTaskMapper.class,(p,m,a)-> { if(m.getName().equals("insert")){((ScheduleTask)a[0]).setId(42L);return 1;}return null; });
        var orders=proxy(WorkOrderMapper.class,(p,m,a)->m.getName().equals("selectById") ? o : null);
        var params=proxy(StrategyParameterMapper.class,(p,m,a)-> {if(m.getName().equals("insert")){saved.add((StrategyParameter)a[0]);return 1;}return null;});
        var request=new ScheduleTaskRequest(); request.setStrategyType("PRIORITY_EDD_SPT"); request.setWorkOrderIds(List.of(1L));
        var mapper=new ObjectMapper(); var task=new ScheduleTaskService(tasks,orders,mapper,params).submit(request);
        assertEquals(8,saved.size()); assertEquals(8,saved.stream().map(StrategyParameter::getParameterKey).distinct().count());
        assertTrue(saved.stream().allMatch(v->v.getTaskId().equals(42L)));
        var snapshot=mapper.readTree(task.getParamsSnapshot());
        for(var p:saved) assertEquals(snapshot.get(p.getParameterKey()).asText(),p.getParameterValue());
    }
    @Test void missingOrderIsRejectedBeforeParameterInsert() {
        List<StrategyParameter> saved=new ArrayList<>();
        var tasks=proxy(ScheduleTaskMapper.class,(p,m,a)->null);
        var orders=proxy(WorkOrderMapper.class,(p,m,a)->null);
        var params=proxy(StrategyParameterMapper.class,(p,m,a)->{saved.add((StrategyParameter)a[0]);return 1;});
        var request=new ScheduleTaskRequest(); request.setStrategyType("PRIORITY_EDD_SPT"); request.setWorkOrderIds(List.of(999L));
        assertThrows(BusinessException.class,()->new ScheduleTaskService(tasks,orders,new ObjectMapper(),params).submit(request));
        assertTrue(saved.isEmpty());
    }
}
