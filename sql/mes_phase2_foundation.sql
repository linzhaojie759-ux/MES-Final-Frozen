-- Phase 2 foundation. Apply to a selected MySQL 8.0 schema with the eight base tables.
-- Take a database backup first. Run once in a maintenance window.
-- DDL commits per statement. Resume at the first unapplied statement after inspecting the schema.

CREATE TABLE mes_production_order (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    order_no VARCHAR(50) NOT NULL UNIQUE,
    product_code VARCHAR(50) NOT NULL,
    quantity INT NOT NULL CHECK (quantity > 0),
    due_time DATETIME NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'RELEASED', 'CANCELLED')),
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

CREATE TABLE mes_employee (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    employee_no VARCHAR(50) NOT NULL UNIQUE,
    employee_name VARCHAR(100) NOT NULL,
    active TINYINT NOT NULL DEFAULT 1 CHECK (active IN (0, 1))
) ENGINE=InnoDB;

CREATE TABLE mes_employee_shift (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    employee_id BIGINT NOT NULL,
    shift_id BIGINT NOT NULL,
    business_date DATE NOT NULL,
    starts_at DATETIME NOT NULL,
    ends_at DATETIME NOT NULL,
    UNIQUE KEY uk_employee_shift_day (employee_id, shift_id, business_date),
    CONSTRAINT fk_emp_shift_employee FOREIGN KEY (employee_id) REFERENCES mes_employee(id),
    CONSTRAINT fk_emp_shift_template FOREIGN KEY (shift_id) REFERENCES mes_shift(id),
    CHECK (ends_at > starts_at AND business_date = DATE(starts_at))
) ENGINE=InnoDB;

CREATE TABLE mes_production_task (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    schedule_detail_id BIGINT NOT NULL UNIQUE,
    planned_quantity INT NOT NULL CHECK (planned_quantity > 0),
    status VARCHAR(20) NOT NULL DEFAULT 'RELEASED'
        CHECK (status IN ('RELEASED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    released_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_production_task_detail FOREIGN KEY (schedule_detail_id)
        REFERENCES mes_schedule_result_detail(id)
) ENGINE=InnoDB;

CREATE TABLE mes_work_report (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    production_task_id BIGINT NOT NULL,
    employee_shift_id BIGINT NOT NULL,
    submission_key VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    completed_quantity INT NOT NULL CHECK (completed_quantity >= 0),
    qualified_quantity INT NOT NULL CHECK (qualified_quantity >= 0),
    duration_minutes INT NOT NULL CHECK (duration_minutes > 0),
    quality_status VARCHAR(20) NOT NULL CHECK (quality_status IN ('PASS', 'PARTIAL', 'FAIL', 'NOT_APPLICABLE')),
    status VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED'
        CHECK (status IN ('SUBMITTED', 'APPROVED', 'REJECTED', 'VOIDED')),
    exception_reason VARCHAR(500) NULL,
    worked_at DATETIME NOT NULL,
    submitted_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_report_submission (employee_shift_id, submission_key),
    KEY idx_report_task_state (production_task_id, status),
    KEY idx_report_worked_at (worked_at),
    CONSTRAINT fk_report_production_task FOREIGN KEY (production_task_id) REFERENCES mes_production_task(id),
    CONSTRAINT fk_report_employee_shift FOREIGN KEY (employee_shift_id) REFERENCES mes_employee_shift(id),
    CHECK (qualified_quantity <= completed_quantity),
    CHECK (
        (quality_status = 'PASS' AND completed_quantity > 0 AND qualified_quantity = completed_quantity)
        OR (quality_status = 'PARTIAL' AND qualified_quantity > 0 AND qualified_quantity < completed_quantity)
        OR (quality_status = 'FAIL' AND completed_quantity > 0 AND qualified_quantity = 0)
        OR (quality_status = 'NOT_APPLICABLE' AND completed_quantity = 0)
    )
) ENGINE=InnoDB;

CREATE TABLE mes_payroll_rule (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    operation_id BIGINT NOT NULL,
    pay_type VARCHAR(10) NOT NULL CHECK (pay_type IN ('PIECE', 'TIME')),
    effective_from DATETIME NOT NULL,
    effective_to DATETIME NULL,
    unit_rate DECIMAL(12, 4) NOT NULL CHECK (unit_rate >= 0),
    UNIQUE KEY uk_payroll_rule_start (operation_id, effective_from),
    CONSTRAINT fk_payroll_rule_operation FOREIGN KEY (operation_id) REFERENCES mes_operation(id),
    CHECK (effective_to IS NULL OR effective_to > effective_from)
) ENGINE=InnoDB;

CREATE TABLE mes_payroll_detail (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    work_report_id BIGINT NOT NULL UNIQUE,
    payroll_rule_id BIGINT NOT NULL,
    pay_type_snapshot VARCHAR(10) NOT NULL CHECK (pay_type_snapshot IN ('PIECE', 'TIME')),
    basis_value INT NOT NULL CHECK (basis_value >= 0),
    unit_rate_snapshot DECIMAL(12, 4) NOT NULL CHECK (unit_rate_snapshot >= 0),
    amount DECIMAL(18, 2) NOT NULL CHECK (amount >= 0),
    status VARCHAR(20) NOT NULL DEFAULT 'CALCULATED'
        CHECK (status IN ('CALCULATED', 'CONFIRMED', 'VOIDED')),
    calculated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_payroll_detail_report FOREIGN KEY (work_report_id) REFERENCES mes_work_report(id),
    CONSTRAINT fk_payroll_detail_rule FOREIGN KEY (payroll_rule_id) REFERENCES mes_payroll_rule(id)
) ENGINE=InnoDB;

ALTER TABLE mes_work_order
    ADD COLUMN production_order_id BIGINT NULL,
    ADD INDEX idx_work_order_production_order (production_order_id),
    ADD CONSTRAINT fk_work_order_production_order FOREIGN KEY (production_order_id)
        REFERENCES mes_production_order(id);
