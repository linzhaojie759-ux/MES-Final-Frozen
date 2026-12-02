-- MES实验二数据库脚本（MySQL 8.0）
-- 策略：优先级降序 -> EDD最早交期 -> SPT最短加工时间
CREATE DATABASE IF NOT EXISTS mes_experiment2 DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE mes_experiment2;

SET FOREIGN_KEY_CHECKS = 0;
DROP TABLE IF EXISTS mes_schedule_result_detail;
DROP TABLE IF EXISTS mes_schedule_result;
DROP TABLE IF EXISTS mes_strategy_parameter;
DROP TABLE IF EXISTS mes_schedule_task;
DROP TABLE IF EXISTS mes_shift;
DROP TABLE IF EXISTS mes_equipment;
DROP TABLE IF EXISTS mes_operation;
DROP TABLE IF EXISTS mes_work_order;
SET FOREIGN_KEY_CHECKS = 1;

CREATE TABLE mes_work_order (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  work_order_no VARCHAR(50) NOT NULL UNIQUE COMMENT '工单编号',
  product_code VARCHAR(50) NOT NULL COMMENT '产品编码',
  quantity INT NOT NULL COMMENT '计划数量',
  priority INT NOT NULL DEFAULT 3 COMMENT '优先级，数值越大优先级越高',
  due_time DATETIME NOT NULL COMMENT '交期，EDD排序字段',
  material_ready TINYINT NOT NULL DEFAULT 0 COMMENT '物料齐套：1是0否',
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_work_order_dispatch (material_ready, status, priority DESC, due_time),
  INDEX idx_work_order_due (due_time)
) ENGINE=InnoDB COMMENT='生产工单';

CREATE TABLE mes_operation (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  work_order_id BIGINT NOT NULL,
  operation_code VARCHAR(50) NOT NULL,
  operation_name VARCHAR(100) NOT NULL,
  sequence_no INT NOT NULL COMMENT '工序顺序',
  predecessor_operation_id BIGINT NULL COMMENT '前置工序ID',
  required_equipment_type VARCHAR(50) NOT NULL COMMENT '所需设备类型',
  standard_minutes DECIMAL(10,2) NOT NULL COMMENT '标准加工分钟数，SPT排序字段',
  status VARCHAR(20) NOT NULL DEFAULT 'WAITING',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_order_operation (work_order_id, operation_code),
  INDEX idx_operation_order_sequence (work_order_id, sequence_no),
  CONSTRAINT fk_operation_work_order FOREIGN KEY (work_order_id) REFERENCES mes_work_order(id),
  CONSTRAINT fk_operation_predecessor FOREIGN KEY (predecessor_operation_id) REFERENCES mes_operation(id)
) ENGINE=InnoDB COMMENT='工单工序';

CREATE TABLE mes_equipment (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  equipment_code VARCHAR(50) NOT NULL UNIQUE,
  equipment_name VARCHAR(100) NOT NULL,
  equipment_type VARCHAR(50) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE',
  available_from DATETIME NULL,
  available_to DATETIME NULL,
  INDEX idx_equipment_type_status (equipment_type, status)
) ENGINE=InnoDB COMMENT='产线设备资源';

CREATE TABLE mes_shift (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  shift_code VARCHAR(30) NOT NULL UNIQUE,
  shift_name VARCHAR(50) NOT NULL,
  start_time TIME NOT NULL,
  end_time TIME NOT NULL,
  enabled TINYINT NOT NULL DEFAULT 1
) ENGINE=InnoDB COMMENT='生产班次';

CREATE TABLE mes_schedule_task (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_no VARCHAR(50) NOT NULL UNIQUE,
  strategy_type VARCHAR(50) NOT NULL COMMENT '如PRIORITY_EDD_SPT',
  work_order_ids JSON NOT NULL COMMENT '本次排产工单范围',
  params_snapshot JSON NOT NULL COMMENT '策略参数快照',
  status VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED',
  submit_message VARCHAR(255) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_task_strategy_status (strategy_type, status, created_at)
) ENGINE=InnoDB COMMENT='排产任务';

CREATE TABLE mes_strategy_parameter (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_id BIGINT NOT NULL,
  parameter_key VARCHAR(80) NOT NULL,
  parameter_value VARCHAR(255) NOT NULL,
  description VARCHAR(255) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_task_parameter (task_id, parameter_key),
  CONSTRAINT fk_parameter_task FOREIGN KEY (task_id) REFERENCES mes_schedule_task(id)
) ENGINE=InnoDB COMMENT='排产策略参数';

CREATE TABLE mes_schedule_result (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_id BIGINT NOT NULL,
  result_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  scheduled_count INT NOT NULL DEFAULT 0,
  unscheduled_count INT NOT NULL DEFAULT 0,
  summary VARCHAR(1000) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_result_task (task_id),
  CONSTRAINT fk_result_task FOREIGN KEY (task_id) REFERENCES mes_schedule_task(id)
) ENGINE=InnoDB COMMENT='排产结果主表';

CREATE TABLE mes_schedule_result_detail (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  result_id BIGINT NOT NULL,
  work_order_id BIGINT NOT NULL,
  operation_id BIGINT NOT NULL,
  equipment_id BIGINT NULL,
  planned_start DATETIME NULL,
  planned_end DATETIME NULL,
  detail_status VARCHAR(20) NOT NULL DEFAULT 'UNSCHEDULED',
  conflict_reason VARCHAR(500) NULL,
  INDEX idx_result_detail_resource_time (equipment_id, planned_start, planned_end),
  INDEX idx_result_detail_order (work_order_id, operation_id),
  CONSTRAINT fk_detail_result FOREIGN KEY (result_id) REFERENCES mes_schedule_result(id),
  CONSTRAINT fk_detail_work_order FOREIGN KEY (work_order_id) REFERENCES mes_work_order(id),
  CONSTRAINT fk_detail_operation FOREIGN KEY (operation_id) REFERENCES mes_operation(id),
  CONSTRAINT fk_detail_equipment FOREIGN KEY (equipment_id) REFERENCES mes_equipment(id)
) ENGINE=InnoDB COMMENT='排产结果明细';

-- 示例基础数据（用于接口测试）
INSERT INTO mes_work_order(work_order_no, product_code, quantity, priority, due_time, material_ready, status)
VALUES
('WO20261115001','BAG-A01',100,5,'2026-11-20 18:00:00',1,'PENDING'),
('WO20261115002','BAG-B02',80,3,'2026-11-18 18:00:00',1,'PENDING'),
('WO20261115003','BAG-C03',60,4,'2026-11-25 18:00:00',0,'PENDING');

INSERT INTO mes_operation(work_order_id, operation_code, operation_name, sequence_no, predecessor_operation_id, required_equipment_type, standard_minutes, status)
VALUES
(1,'OP10','裁剪',1,NULL,'CUTTING',35,'WAITING'),
(1,'OP20','缝制',2,1,'SEWING',25,'WAITING'),
(2,'OP10','裁剪',1,NULL,'CUTTING',20,'WAITING');

INSERT INTO mes_equipment(equipment_code,equipment_name,equipment_type,status,available_from)
VALUES
('EQ-CUT-01','裁剪设备01','CUTTING','AVAILABLE','2026-11-15 08:00:00'),
('EQ-SEW-01','缝制设备01','SEWING','AVAILABLE','2026-11-15 08:00:00');

INSERT INTO mes_shift(shift_code,shift_name,start_time,end_time,enabled)
VALUES ('DAY','白班','08:00:00','17:00:00',1),('NIGHT','夜班','18:00:00','22:00:00',1);
