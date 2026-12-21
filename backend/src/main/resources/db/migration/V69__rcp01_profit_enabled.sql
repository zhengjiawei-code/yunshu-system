-- ============================================================================
-- V69 · RCP01 落货分成改为参与毛利（家伟 2026-12-21 口径变更）
-- 背景：落货分成是真实成本，毛利必须体现；原 V67 按「不参与毛利」登记，此处纠正。
-- 影响面：
--   1) sys_fee_type 的 RCP01：enabled 0→1（毛利候选条件要求 enabled=1）、
--      profit_enabled 0→1（进入毛利成本候选）、source_field 置为真实取数落点
--      biz_trip_waybill.landing_share（本车次该票分成，V71 建列）；
--   2) 备注改为中性业务表述，删除「不参与毛利/核销」这类已过期的说法；
--   3) 录入下拉不受影响：车次/到站费用可录项按 source_field LIKE 'biz_trip.%' /
--      'biz_trip_dest.%' 过滤，RCP01 的取数来源是 biz_trip_waybill.*，不会出现；
--   4) 不写 biz_waybill_fee，不存在「费用行 + 分成」双份数据。
-- 回滚：
--   UPDATE `sys_fee_type` SET enabled=0, profit_enabled=0, source_field=NULL WHERE fee_code='RCP01';
-- ============================================================================
SET NAMES utf8mb4;

UPDATE `sys_fee_type`
SET `enabled`        = 1,
    `profit_enabled` = 1,
    `profit_direction` = 2,
    `source_field`   = 'biz_trip_waybill.landing_share',
    `remark`         = '账单侧计算项，由落货分成公式按票计算（运单级口径、按车次落库）。金额取该票落货分成合计，不写 biz_waybill_fee，不与其他费用项重叠；参与毛利计算，可从毛利成本候选中取消勾选。'
WHERE `fee_code` = 'RCP01';
