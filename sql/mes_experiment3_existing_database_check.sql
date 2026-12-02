-- 非破坏性检查：本次代码沿用已有 8 张表，不增加或修改字段。
-- 执行前请在客户端选定要检查的数据库；该脚本只读取元数据，不会修改数据。
SELECT table_name, engine FROM information_schema.tables
WHERE table_schema = DATABASE() AND table_name IN
('mes_work_order','mes_operation','mes_equipment','mes_shift','mes_schedule_task',
 'mes_strategy_parameter','mes_schedule_result','mes_schedule_result_detail');
SELECT column_name,column_type,is_nullable FROM information_schema.columns
WHERE table_schema=DATABASE() AND table_name='mes_strategy_parameter' ORDER BY ordinal_position;
SELECT index_name,column_name,seq_in_index,non_unique FROM information_schema.statistics
WHERE table_schema=DATABASE() AND table_name IN ('mes_strategy_parameter','mes_schedule_result')
ORDER BY table_name,index_name,seq_in_index;
