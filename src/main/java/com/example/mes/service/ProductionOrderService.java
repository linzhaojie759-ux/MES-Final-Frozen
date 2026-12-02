package com.example.mes.service;

import com.example.mes.common.BusinessException;
import com.example.mes.entity.ProductionOrder;
import com.example.mes.entity.ProductionTask;
import com.example.mes.mapper.ProductionTaskMapper;
import java.util.List;
import com.example.mes.mapper.ProductionOrderMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class ProductionOrderService {
    private final ProductionOrderMapper mapper;

    private final ProductionTaskMapper tasks;

    public ProductionOrderService(ProductionOrderMapper mapper, ProductionTaskMapper tasks) {
        this.mapper = mapper;
        this.tasks = tasks;
    }

    public List<ProductionTask> tasks(String status, Long workOrderId) {
        return tasks.list(status, workOrderId);
    }

    public ProductionTask task(Long id) {
        ProductionTask task = tasks.get(id);
        if (task == null) throw new BusinessException("生产任务不存在");
        return task;
    }

    public ProductionOrder create(String orderNo, String productCode, int quantity, LocalDateTime dueTime) {
        ProductionOrder order = new ProductionOrder();
        order.orderNo = orderNo;
        order.productCode = productCode;
        order.quantity = quantity;
        order.dueTime = dueTime;
        order.status = "PENDING";
        mapper.insert(order);
        return order;
    }

    @Transactional
    public Long release(Long id, String number, int quantity, int priority, int materialReady) {
        ProductionOrder order = mapper.lock(id);
        if (order == null || "CANCELLED".equals(order.status)) {
            throw new BusinessException("生产订单不存在或已取消");
        }
        if (mapper.releasedQuantity(id) + quantity > order.quantity) {
            throw new BusinessException("累计下达数量超过生产订单数量");
        }
        mapper.release(order, number, quantity, priority, materialReady);
        order.status = "RELEASED";
        mapper.updateById(order);
        return mapper.workOrderId(number);
    }
}
