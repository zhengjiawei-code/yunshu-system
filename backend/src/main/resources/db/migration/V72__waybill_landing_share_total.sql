-- ============================================================================
-- V72 · 运单冗余落货分成合计（原计划 V70，顺延）
-- 说明：本列由发车埋点汇总回写（P0.5），本轮只建列，不写回写逻辑；
--       用途：运单列表「落货分成」列展示与排序筛选、对账账单头核对。
--       毛利 RCP01 取数以车次级 biz_trip_waybill.landing_share 为准，
--       本列仅作「该票未拆分到车次时」的回退值，避免一票多车重复计入。
-- 依赖：V71
-- 回滚：
--   ALTER TABLE `biz_waybill` DROP INDEX `idx_wb_landing_share`,
--     DROP COLUMN `landing_share_calc_cnt`, DROP COLUMN `landing_share_total`;
-- ============================================================================
SET NAMES utf8mb4;

ALTER TABLE `biz_waybill`
  ADD COLUMN `landing_share_total` DECIMAL(14,2) NOT NULL DEFAULT 0
      COMMENT '落货分成合计(元)：各车次该票分成之和，发车时回写；0=未产生',
  ADD COLUMN `landing_share_calc_cnt` TINYINT UNSIGNED NOT NULL DEFAULT 0
      COMMENT '参与计算的子车次数（一票多车时 >1，供列表 hover 与核对使用）',
  ADD KEY `idx_wb_landing_share` (`landing_share_total`);
