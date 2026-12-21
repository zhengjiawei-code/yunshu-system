-- ============================================================================
-- V68 · 取消对账公式的「基数变量」base_var（家伟 2026-12-21 决定）
-- 背景：基数不再单独配置，改由公式表达式自身出现的变量决定（表达式即口径），
--       base_var 只服务于「基数×比例」展示与 calc_base 落库，属于冗余字段。
-- 影响面：
--   1) sys_recon_formula 删 1 列（V65 建，NOT NULL，无默认值）；
--   2) sys_recon_formula_history 删同名快照列（V65 建，NOT NULL）；
--   3) 两表其余列、唯一键、种子结算公式均不变；
--   4) 原计划的 V68 发车落库顺延为 V69，后续 V69–V71 → V70–V72（见 README §4.10）。
-- 回滚：
--   ALTER TABLE `sys_recon_formula`         ADD COLUMN `base_var` VARCHAR(32) NOT NULL DEFAULT '' AFTER `expression`;
--   ALTER TABLE `sys_recon_formula_history` ADD COLUMN `base_var` VARCHAR(32) NOT NULL DEFAULT '' AFTER `expression`;
--   （回滚只能补回空值，历史基数不可恢复。）
-- ============================================================================
SET NAMES utf8mb4;

ALTER TABLE `sys_recon_formula`
  DROP COLUMN `base_var`;

ALTER TABLE `sys_recon_formula_history`
  DROP COLUMN `base_var`;
