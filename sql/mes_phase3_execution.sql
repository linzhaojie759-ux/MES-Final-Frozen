-- Apply once after mes_phase2_foundation.sql to the selected development schema.
ALTER TABLE mes_production_task
    ADD COLUMN claimed_shift_id BIGINT NULL,
    ADD CONSTRAINT fk_production_task_claim FOREIGN KEY (claimed_shift_id) REFERENCES mes_employee_shift(id);

ALTER TABLE mes_payroll_rule
    ADD COLUMN employee_id BIGINT NULL,
    ADD COLUMN employee_scope BIGINT GENERATED ALWAYS AS (COALESCE(employee_id, 0)) STORED,
    ADD CONSTRAINT fk_payroll_rule_employee FOREIGN KEY (employee_id) REFERENCES mes_employee(id),
    DROP INDEX uk_payroll_rule_start,
    ADD UNIQUE KEY uk_payroll_rule_scope (operation_id, employee_scope, effective_from),
    ADD INDEX idx_payroll_rule_operation (operation_id, employee_id, effective_from);
ALTER TABLE mes_work_report
    ADD UNIQUE KEY uk_report_task_event (production_task_id, employee_shift_id, worked_at);
