-- 核销管理查询性能索引（SQL 分页 + 费用聚合下推）
--
-- 覆盖场景：
--   1) 运单 Tab 按 waybill_id 取费用事实（按费用编码分摊）
--   2) 车次 Tab 按 trip_id 聚合运输费
--   3) 子车次 Tab 按 trip_dest_id 聚合落货费
--   4) 三态金额（未核/核销中/已核）按 source 关联核销明细
--
-- 幂等：索引已存在时不执行任何变更，可安全重复执行。

SET @idx_exists := (
    SELECT COUNT(*) FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'biz_waybill_fee'
      AND index_name = 'idx_verify_fee_waybill'
);
SET @ddl := IF(@idx_exists = 0,
    'ALTER TABLE biz_waybill_fee ADD INDEX idx_verify_fee_waybill (waybill_id, fee_code, fee_level, row_type, fee_status, deleted, amount)',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx_exists := (
    SELECT COUNT(*) FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'biz_waybill_fee'
      AND index_name = 'idx_verify_fee_trip'
);
SET @ddl := IF(@idx_exists = 0,
    'ALTER TABLE biz_waybill_fee ADD INDEX idx_verify_fee_trip (trip_id, fee_code, fee_level, row_type, fee_status, deleted, trip_dest_id, amount)',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx_exists := (
    SELECT COUNT(*) FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'biz_waybill_fee'
      AND index_name = 'idx_verify_fee_dest'
);
SET @ddl := IF(@idx_exists = 0,
    'ALTER TABLE biz_waybill_fee ADD INDEX idx_verify_fee_dest (trip_dest_id, fee_code, fee_level, row_type, fee_status, deleted, amount)',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx_exists := (
    SELECT COUNT(*) FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'biz_verification_item'
      AND index_name = 'idx_item_verify'
);
SET @ddl := IF(@idx_exists = 0,
    'ALTER TABLE biz_verification_item ADD INDEX idx_item_verify (source_type, source_id, fee_code, deleted, bill_id, actual_amount)',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
