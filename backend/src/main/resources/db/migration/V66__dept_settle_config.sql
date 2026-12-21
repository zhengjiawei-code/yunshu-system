-- ============================================================================
-- V66 · 机构结算配置（网点对账口径）
-- 对应方案：2026-12-21/branch-reconciliation-design/README.md §4.2
-- 影响面：
--   1) sys_dept 新增 3 列，均有默认值，存量行不受影响（settle_mode=0 未配置）；
--   2) 不改变现有 4 个业务授权开关；
--   3) 仅 dept_type=5 末端网点可配置，校验在服务层（SysDeptServiceImpl）。
-- 回滚：
--   ALTER TABLE `sys_dept`
--     DROP COLUMN `settle_mode`, DROP COLUMN `settle_ratio`, DROP COLUMN `landing_share_formula_id`;
-- ============================================================================
SET NAMES utf8mb4;

ALTER TABLE `sys_dept`
  ADD COLUMN `settle_mode` TINYINT UNSIGNED NOT NULL DEFAULT 0
    COMMENT '末端网点结算方式：0=未配置 1=一票一议 2=按比例；仅 dept_type=5 可配，不随上级继承'
    AFTER `allow_collect_unpaid_sign`,
  ADD COLUMN `settle_ratio` DECIMAL(9,4) NULL DEFAULT NULL
    COMMENT '结算比例(%)：按比例结算时使用，4 位小数（3.5000=3.5%）；一票一议/未配置时为空'
    AFTER `settle_mode`,
  ADD COLUMN `landing_share_formula_id` BIGINT UNSIGNED NULL DEFAULT NULL
    COMMENT '落货分成公式ID：引用 sys_recon_formula.id（formula_type=2）；为空表示跟随系统默认公式'
    AFTER `settle_ratio`;
