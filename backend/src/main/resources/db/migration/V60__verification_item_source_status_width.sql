-- 源单据状态快照列宽度：运单作废状态为 900，TINYINT（上限 127）会溢出
-- 与 biz_waybill.status（smallint unsigned）保持同量级
ALTER TABLE `biz_verification_item`
  MODIFY COLUMN `source_status` SMALLINT NULL COMMENT '源单据状态快照';
