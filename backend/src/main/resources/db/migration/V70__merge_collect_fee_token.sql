-- ============================================================================
-- V70 · 合并 COLLECT / COLLECT_FEE 两个同源变量 token（家伟 2026-12-21 定，方案 A）
-- 背景：两者同取 biz_waybill.collect_fee，变量字典里会出现两个「到付运费」，
--       只保留 COLLECT（结算公式已用它），COLLECT_FEE 删除。
-- 影响面：
--   1) 主表与历史表 expression 同批改写，保证「回滚旧版本」不会带回已删 token；
--   2) 词边界正则 \bCOLLECT_FEE\b：COLLECT 是 COLLECT_FEE 的前缀，普通替换会误伤；
--   3) 两 token 求值完全同源，改写后金额不变，历史账单复算不受影响。
-- 回滚：
--   UPDATE `sys_recon_formula` SET expression = REPLACE(expression,'COLLECT','COLLECT_FEE')
--    WHERE formula_type=2 AND expression REGEXP '\\bCOLLECT\\b';  -- 仅示意，回滚无意义
-- ============================================================================
SET NAMES utf8mb4;

UPDATE `sys_recon_formula`
SET `expression` = REGEXP_REPLACE(`expression`, '\\bCOLLECT_FEE\\b', 'COLLECT')
WHERE `expression` REGEXP '\\bCOLLECT_FEE\\b';

UPDATE `sys_recon_formula_history`
SET `expression` = REGEXP_REPLACE(`expression`, '\\bCOLLECT_FEE\\b', 'COLLECT')
WHERE `expression` REGEXP '\\bCOLLECT_FEE\\b';
