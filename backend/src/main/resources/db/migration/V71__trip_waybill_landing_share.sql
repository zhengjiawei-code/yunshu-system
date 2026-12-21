-- ============================================================================
-- V71 · 落货分成在车次-运单维度建列（原计划 V69，因 V68/V69/V70 被占用而顺延）
-- 说明：本轮只建列与索引，不写发车埋点（发车计算属 P0.5，另行实施）。
--       列建成后：未跑埋点 → 全部 NULL，毛利里 RCP01 取数为 0，不会算错但会「少一块成本」。
-- 依赖：V65（公式表）
-- 回滚：
--   ALTER TABLE `biz_trip_waybill` DROP INDEX `idx_tw_landing_share`, DROP COLUMN `landing_share_calc_source`,
--     DROP COLUMN `landing_share_calc_at`, DROP COLUMN `landing_share_status`, DROP COLUMN `landing_share_ratio`,
--     DROP COLUMN `landing_share_formula_ver`, DROP COLUMN `landing_share_formula_id`, DROP COLUMN `landing_share`;
-- ============================================================================
SET NAMES utf8mb4;

ALTER TABLE `biz_trip_waybill`
  ADD COLUMN `landing_share`            DECIMAL(14,2) NULL
      COMMENT '落货分成(元)：发车时按机构落货分成公式逐票计算并落库；NULL=未计算；毛利 RCP01 取数口径=本列',
  ADD COLUMN `landing_share_formula_id` BIGINT UNSIGNED NULL
      COMMENT '计算时使用的落货分成公式 sys_recon_formula.id',
  ADD COLUMN `landing_share_formula_ver` INT UNSIGNED NULL
      COMMENT '计算时使用的公式版本号：公式改了历史数据也能按当版复算',
  ADD COLUMN `landing_share_ratio`      DECIMAL(9,4) NULL
      COMMENT '计算时使用的结算比例(%)快照（sys_dept.settle_ratio 或一票一议比例）',
  ADD COLUMN `landing_share_status`     TINYINT UNSIGNED NULL
      COMMENT '落货分成状态：0=未算 1=已算 2=计算失败 3=已失效（取消发车/重算覆盖）',
  ADD COLUMN `landing_share_calc_at`    DATETIME NULL
      COMMENT '落货分成计算时间',
  ADD COLUMN `landing_share_calc_source` TINYINT UNSIGNED NULL
      COMMENT '计算来源：1=发车 2=按新配置重算 3=补偿任务 4=对账前补算',
  ADD KEY `idx_tw_landing_share` (`trip_id`, `landing_share_status`);
