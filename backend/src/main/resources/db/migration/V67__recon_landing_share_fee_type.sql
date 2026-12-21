-- ============================================================================
-- V67 · 落货分成登记为正式费用项（RCP01）
-- 对应方案：2026-12-21/branch-reconciliation-design/README.md §4.7
-- 影响面：
--   1) sys_fee_type 新增 1 行，fee_code=RCP01；
--   2) enabled=0 + profit_enabled=0 + source_field=NULL，保证它：
--      - 不出现在「车次/到站费用录入」下拉（enabled=0）；
--      - 不进毛利成本候选（毛利候选条件 enabled=1 AND fee_category=2 AND profit_enabled=1）；
--      - 不按 source_field 去业务表取数；
--   3) 不进 FinanceEnums.VerifyTab，任何核销 Tab 都取不到它；
--   4) 唯一入口是网点对账账单明细（biz_verification_item.fee_code）。
-- 回滚：
--   DELETE FROM `sys_fee_type` WHERE `fee_code` = 'RCP01';
-- ============================================================================
SET NAMES utf8mb4;

INSERT INTO `sys_fee_type`
(`fee_code`,`fee_name`,`fee_category`,`enabled`,`profit_enabled`,`profit_direction`,
 `source_field`,`sort_order`,`remark`,`dept_id`) VALUES
('RCP01','落货分成',2,0,0,2,NULL,99,
 '网点对账按比例结算时由落货分成公式逐票计算的分成（运单级、按单计算、按车次汇总）。账单侧计算项，非票级事实：不参与毛利、不进核销、不写 biz_waybill_fee，仅用于账单明细归类与报表展示。家伟 2026-12-21 定：登记为正式费用项但关闭录入与毛利。',
 1);
