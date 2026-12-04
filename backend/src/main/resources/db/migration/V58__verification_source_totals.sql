-- 核销三态金额冗余列：把“已核 / 核销中”按费用编码冗余到来源单据，
-- 使核销列表的筛选、排序、汇总全部走普通列查询，去掉对 biz_verification_item 的聚合 JOIN。
--
-- 口径（与 VerificationService.sumOccupied 一致）：
--   已核   = 账单 audit_status=1 AND settle_status=1 的 actual_amount 之和
--   核销中 = 账单 audit_status IN (0,1) AND settle_status=0 的 actual_amount 之和
-- 冗余列一律存正数原始金额；“全部”Tab 的返款减项在查询 SQL 中处理。
--
-- 幂等：首列已存在时跳过加列；回填为全量覆盖，可重复执行。

-- ==================== biz_waybill ====================

SET @col_exists := (
    SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'biz_waybill'
      AND column_name = 'verified_inc01'
);
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE biz_waybill
        ADD COLUMN verified_inc01 DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN pending_inc01  DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN verified_inc02 DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN pending_inc02  DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN verified_inc03 DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN pending_inc03  DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN verified_inc04 DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN pending_inc04  DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN verified_fee0022 DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN pending_fee0022  DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN verified_fee0023 DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN pending_fee0023  DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN verified_fee0024 DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN pending_fee0024  DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN verified_fee0025 DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN pending_fee0025  DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN verified_fee0026 DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN pending_fee0026  DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN verified_fee0027 DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN pending_fee0027  DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN verified_fee0029 DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN pending_fee0029  DECIMAL(14,2) NOT NULL DEFAULT 0.00',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ==================== biz_trip ====================

SET @col_exists := (
    SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'biz_trip'
      AND column_name = 'verified_fee0010'
);
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE biz_trip
        ADD COLUMN verified_fee0010 DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN pending_fee0010  DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN verified_fee0011 DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN pending_fee0011  DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN verified_fee0013 DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN pending_fee0013  DECIMAL(14,2) NOT NULL DEFAULT 0.00',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ==================== biz_trip_dest ====================

SET @col_exists := (
    SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'biz_trip_dest'
      AND column_name = 'verified_fee0012'
);
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE biz_trip_dest
        ADD COLUMN verified_fee0012 DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN pending_fee0012  DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN verified_fee0019 DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN pending_fee0019  DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN verified_fee0020 DECIMAL(14,2) NOT NULL DEFAULT 0.00,
        ADD COLUMN pending_fee0020  DECIMAL(14,2) NOT NULL DEFAULT 0.00',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ==================== 全量回填：运单（source_type = 1） ====================

UPDATE biz_waybill w
LEFT JOIN (
    SELECT
        i.source_id,
        SUM(CASE WHEN i.fee_code = 'INC01' AND b.audit_status = 1 AND b.settle_status = 1 THEN i.actual_amount ELSE 0 END) AS v_inc01,
        SUM(CASE WHEN i.fee_code = 'INC01' AND b.audit_status IN (0,1) AND b.settle_status = 0 THEN i.actual_amount ELSE 0 END) AS p_inc01,
        SUM(CASE WHEN i.fee_code = 'INC02' AND b.audit_status = 1 AND b.settle_status = 1 THEN i.actual_amount ELSE 0 END) AS v_inc02,
        SUM(CASE WHEN i.fee_code = 'INC02' AND b.audit_status IN (0,1) AND b.settle_status = 0 THEN i.actual_amount ELSE 0 END) AS p_inc02,
        SUM(CASE WHEN i.fee_code = 'INC03' AND b.audit_status = 1 AND b.settle_status = 1 THEN i.actual_amount ELSE 0 END) AS v_inc03,
        SUM(CASE WHEN i.fee_code = 'INC03' AND b.audit_status IN (0,1) AND b.settle_status = 0 THEN i.actual_amount ELSE 0 END) AS p_inc03,
        SUM(CASE WHEN i.fee_code = 'INC04' AND b.audit_status = 1 AND b.settle_status = 1 THEN i.actual_amount ELSE 0 END) AS v_inc04,
        SUM(CASE WHEN i.fee_code = 'INC04' AND b.audit_status IN (0,1) AND b.settle_status = 0 THEN i.actual_amount ELSE 0 END) AS p_inc04,
        SUM(CASE WHEN i.fee_code = 'FEE0022' AND b.audit_status = 1 AND b.settle_status = 1 THEN i.actual_amount ELSE 0 END) AS v_fee0022,
        SUM(CASE WHEN i.fee_code = 'FEE0022' AND b.audit_status IN (0,1) AND b.settle_status = 0 THEN i.actual_amount ELSE 0 END) AS p_fee0022,
        SUM(CASE WHEN i.fee_code = 'FEE0023' AND b.audit_status = 1 AND b.settle_status = 1 THEN i.actual_amount ELSE 0 END) AS v_fee0023,
        SUM(CASE WHEN i.fee_code = 'FEE0023' AND b.audit_status IN (0,1) AND b.settle_status = 0 THEN i.actual_amount ELSE 0 END) AS p_fee0023,
        SUM(CASE WHEN i.fee_code = 'FEE0024' AND b.audit_status = 1 AND b.settle_status = 1 THEN i.actual_amount ELSE 0 END) AS v_fee0024,
        SUM(CASE WHEN i.fee_code = 'FEE0024' AND b.audit_status IN (0,1) AND b.settle_status = 0 THEN i.actual_amount ELSE 0 END) AS p_fee0024,
        SUM(CASE WHEN i.fee_code = 'FEE0025' AND b.audit_status = 1 AND b.settle_status = 1 THEN i.actual_amount ELSE 0 END) AS v_fee0025,
        SUM(CASE WHEN i.fee_code = 'FEE0025' AND b.audit_status IN (0,1) AND b.settle_status = 0 THEN i.actual_amount ELSE 0 END) AS p_fee0025,
        SUM(CASE WHEN i.fee_code = 'FEE0026' AND b.audit_status = 1 AND b.settle_status = 1 THEN i.actual_amount ELSE 0 END) AS v_fee0026,
        SUM(CASE WHEN i.fee_code = 'FEE0026' AND b.audit_status IN (0,1) AND b.settle_status = 0 THEN i.actual_amount ELSE 0 END) AS p_fee0026,
        SUM(CASE WHEN i.fee_code = 'FEE0027' AND b.audit_status = 1 AND b.settle_status = 1 THEN i.actual_amount ELSE 0 END) AS v_fee0027,
        SUM(CASE WHEN i.fee_code = 'FEE0027' AND b.audit_status IN (0,1) AND b.settle_status = 0 THEN i.actual_amount ELSE 0 END) AS p_fee0027,
        SUM(CASE WHEN i.fee_code = 'FEE0029' AND b.audit_status = 1 AND b.settle_status = 1 THEN i.actual_amount ELSE 0 END) AS v_fee0029,
        SUM(CASE WHEN i.fee_code = 'FEE0029' AND b.audit_status IN (0,1) AND b.settle_status = 0 THEN i.actual_amount ELSE 0 END) AS p_fee0029
    FROM biz_verification_item i
    JOIN biz_verification_bill b ON b.id = i.bill_id AND b.deleted = 0
    WHERE i.deleted = 0 AND i.source_type = 1
    GROUP BY i.source_id
) t ON t.source_id = w.id
SET
    w.verified_inc01 = IFNULL(t.v_inc01, 0), w.pending_inc01 = IFNULL(t.p_inc01, 0),
    w.verified_inc02 = IFNULL(t.v_inc02, 0), w.pending_inc02 = IFNULL(t.p_inc02, 0),
    w.verified_inc03 = IFNULL(t.v_inc03, 0), w.pending_inc03 = IFNULL(t.p_inc03, 0),
    w.verified_inc04 = IFNULL(t.v_inc04, 0), w.pending_inc04 = IFNULL(t.p_inc04, 0),
    w.verified_fee0022 = IFNULL(t.v_fee0022, 0), w.pending_fee0022 = IFNULL(t.p_fee0022, 0),
    w.verified_fee0023 = IFNULL(t.v_fee0023, 0), w.pending_fee0023 = IFNULL(t.p_fee0023, 0),
    w.verified_fee0024 = IFNULL(t.v_fee0024, 0), w.pending_fee0024 = IFNULL(t.p_fee0024, 0),
    w.verified_fee0025 = IFNULL(t.v_fee0025, 0), w.pending_fee0025 = IFNULL(t.p_fee0025, 0),
    w.verified_fee0026 = IFNULL(t.v_fee0026, 0), w.pending_fee0026 = IFNULL(t.p_fee0026, 0),
    w.verified_fee0027 = IFNULL(t.v_fee0027, 0), w.pending_fee0027 = IFNULL(t.p_fee0027, 0),
    w.verified_fee0029 = IFNULL(t.v_fee0029, 0), w.pending_fee0029 = IFNULL(t.p_fee0029, 0);

-- ==================== 全量回填：车次（source_type = 2） ====================

UPDATE biz_trip t
LEFT JOIN (
    SELECT
        i.source_id,
        SUM(CASE WHEN i.fee_code = 'FEE0010' AND b.audit_status = 1 AND b.settle_status = 1 THEN i.actual_amount ELSE 0 END) AS v_fee0010,
        SUM(CASE WHEN i.fee_code = 'FEE0010' AND b.audit_status IN (0,1) AND b.settle_status = 0 THEN i.actual_amount ELSE 0 END) AS p_fee0010,
        SUM(CASE WHEN i.fee_code = 'FEE0011' AND b.audit_status = 1 AND b.settle_status = 1 THEN i.actual_amount ELSE 0 END) AS v_fee0011,
        SUM(CASE WHEN i.fee_code = 'FEE0011' AND b.audit_status IN (0,1) AND b.settle_status = 0 THEN i.actual_amount ELSE 0 END) AS p_fee0011,
        SUM(CASE WHEN i.fee_code = 'FEE0013' AND b.audit_status = 1 AND b.settle_status = 1 THEN i.actual_amount ELSE 0 END) AS v_fee0013,
        SUM(CASE WHEN i.fee_code = 'FEE0013' AND b.audit_status IN (0,1) AND b.settle_status = 0 THEN i.actual_amount ELSE 0 END) AS p_fee0013
    FROM biz_verification_item i
    JOIN biz_verification_bill b ON b.id = i.bill_id AND b.deleted = 0
    WHERE i.deleted = 0 AND i.source_type = 2
    GROUP BY i.source_id
) x ON x.source_id = t.id
SET
    t.verified_fee0010 = IFNULL(x.v_fee0010, 0), t.pending_fee0010 = IFNULL(x.p_fee0010, 0),
    t.verified_fee0011 = IFNULL(x.v_fee0011, 0), t.pending_fee0011 = IFNULL(x.p_fee0011, 0),
    t.verified_fee0013 = IFNULL(x.v_fee0013, 0), t.pending_fee0013 = IFNULL(x.p_fee0013, 0);

-- ==================== 全量回填：子车次（source_type = 3） ====================

UPDATE biz_trip_dest d
LEFT JOIN (
    SELECT
        i.source_id,
        SUM(CASE WHEN i.fee_code = 'FEE0012' AND b.audit_status = 1 AND b.settle_status = 1 THEN i.actual_amount ELSE 0 END) AS v_fee0012,
        SUM(CASE WHEN i.fee_code = 'FEE0012' AND b.audit_status IN (0,1) AND b.settle_status = 0 THEN i.actual_amount ELSE 0 END) AS p_fee0012,
        SUM(CASE WHEN i.fee_code = 'FEE0019' AND b.audit_status = 1 AND b.settle_status = 1 THEN i.actual_amount ELSE 0 END) AS v_fee0019,
        SUM(CASE WHEN i.fee_code = 'FEE0019' AND b.audit_status IN (0,1) AND b.settle_status = 0 THEN i.actual_amount ELSE 0 END) AS p_fee0019,
        SUM(CASE WHEN i.fee_code = 'FEE0020' AND b.audit_status = 1 AND b.settle_status = 1 THEN i.actual_amount ELSE 0 END) AS v_fee0020,
        SUM(CASE WHEN i.fee_code = 'FEE0020' AND b.audit_status IN (0,1) AND b.settle_status = 0 THEN i.actual_amount ELSE 0 END) AS p_fee0020
    FROM biz_verification_item i
    JOIN biz_verification_bill b ON b.id = i.bill_id AND b.deleted = 0
    WHERE i.deleted = 0 AND i.source_type = 3
    GROUP BY i.source_id
) y ON y.source_id = d.id
SET
    d.verified_fee0012 = IFNULL(y.v_fee0012, 0), d.pending_fee0012 = IFNULL(y.p_fee0012, 0),
    d.verified_fee0019 = IFNULL(y.v_fee0019, 0), d.pending_fee0019 = IFNULL(y.p_fee0019, 0),
    d.verified_fee0020 = IFNULL(y.v_fee0020, 0), d.pending_fee0020 = IFNULL(y.p_fee0020, 0);
