-- ============================================================================
-- V61 · 收支交易明细（资金流水台账）+ 资金账户
-- 对应设计：2026-12-15/payment-transaction-design/README.md v1.1（Q1–Q12 已拍板）
-- 状态：**草案，待家伟确认，未执行**；确认后才复制到 backend/src/main/resources/db/migration/
--
-- 影响面：
--   1) 新增 2 张表，0 张存量表变更、0 条存量数据回填；
--   2) 单号复用既有 biz_verification_no_seq（新增前缀 RE / PY），本脚本不建序列表、不改序列结构；
--   3) biz_finance_trade 自带 dept_id / create_by，默认纳入数据权限（不登记豁免）；
--      biz_finance_account 为全局基础数据，建议登记 DataScopeTables 豁免（见文件末尾说明）；
--   4) 迁移仅插入 1 条虚拟归集户（家伟 2026-12-16 定稿：开户行/账号留空，期初取上线时点实际余额）；
--      历史账单不补流水（Q13），对账净额为 0 不生成流水（Q15）。
-- 回滚：
--   DROP TABLE IF EXISTS biz_finance_trade, biz_finance_account;
--   回滚前确认无业务流水；已产生流水需先导出，因流水与账户余额不可逆。
-- 执行前备份建议：
--   mysqldump --single-transaction yunshu biz_verification_no_seq > backup_before_v61.sql
--   （本脚本不改该表，仅备份以便核对 RE/PY 取号未污染既有 SOA/RAB 序列）
-- ============================================================================
SET NAMES utf8mb4;

-- ----------------------------------------------------------------------------
-- 1. 收支交易明细（只增台账；冲销走反向交易，不物理/逻辑删除）
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `biz_finance_trade` (
  `id`                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `trade_no`          VARCHAR(24) NOT NULL COMMENT '交易流水号：RE/PY+yyyyMMdd+6位日流水，全局唯一',
  `trade_type`        TINYINT NOT NULL COMMENT '收支类型：1收入 2支出',
  `trade_mode`        TINYINT NOT NULL DEFAULT 1 COMMENT '交易模式：1正常 2退款（反向）',
  `trade_status`      TINYINT NOT NULL DEFAULT 2 COMMENT '状态：1待确认 2已确认 3已冲销',
  `trade_time`        DATETIME NOT NULL COMMENT '交易时间：结算完成/支付成功时间',
  `amount`            DECIMAL(14,2) NOT NULL COMMENT '带符号金额：收入正、支出负',
  `currency`          CHAR(3) NOT NULL DEFAULT 'CNY' COMMENT '币种',
  `bill_id`           BIGINT UNSIGNED NOT NULL COMMENT '账单ID',
  `bill_no`           VARCHAR(20) NOT NULL COMMENT '账单号快照',
  `bill_type`         TINYINT NOT NULL COMMENT '交易类型（沿用账单）：1运单收付款 2车次收付款 3手工单据 4承运商对账 5网点对账',
  `business_type`     TINYINT NOT NULL COMMENT '业务类型（沿用账单）：1运费 2返款 3运输费 4落货费 5外转费 6派送费 7代收款 8承运商往来 9网点往来',
  `bill_item_id`      BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '账单明细ID；核销账单=明细行ID，对账账单净额流水=0',
  `settle_id`         BIGINT UNSIGNED NOT NULL COMMENT '结算记录ID',
  `settle_no`         VARCHAR(20) NOT NULL COMMENT '结算编号快照',
  `source_type`       TINYINT NOT NULL COMMENT '来源单据类型：1运单 2车次 3子车次 4手工单据 5对账账单',
  `source_id`         BIGINT UNSIGNED NOT NULL COMMENT '来源单据ID；对账净额流水=账单ID',
  `source_no`         VARCHAR(64) NOT NULL COMMENT '交易单号：运单号/车次号/手工单号；对账净额流水=账单号',
  `fee_id`            BIGINT UNSIGNED NULL COMMENT '费用行ID（biz_waybill_fee.id 等，可空）',
  `fee_code`          VARCHAR(16) NULL COMMENT '费用编码（统计口径）；对账净额流水为空',
  `fee_name`          VARCHAR(64) NULL COMMENT '费用名称快照；对账净额流水固定为「往来对账净额」',
  `fee_category`      TINYINT NULL COMMENT '费用分类快照：1收入 2成本 3代收 4代付',
  `counterparty_type` TINYINT NULL COMMENT '往来单位类型：1客户 2网点 3承运商 4司机 5其他',
  `counterparty_id`   BIGINT UNSIGNED NULL COMMENT '往来单位ID',
  `counterparty_name` VARCHAR(128) NULL COMMENT '往来单位名称快照',
  `counterparty_role` TINYINT NULL COMMENT '收付角色：1付款人 2收款人',
  `channel_scene`     TINYINT NOT NULL DEFAULT 1 COMMENT '交易渠道：1平台线下 2平台线上 3平台账户',
  `third_trade_no`    VARCHAR(64) NULL COMMENT '三方交易编号（银联/微信/支付宝）',
  `third_pay_time`    DATETIME NULL COMMENT '三方支付/退款成功时间',
  `pay_channel_id`    BIGINT UNSIGNED NULL COMMENT '收支方式ID',
  `pay_channel_type`  TINYINT NULL COMMENT '收支方式类型快照：1微信 2支付宝 3银行卡 4其他 5现金',
  `pay_channel_name`  VARCHAR(64) NULL COMMENT '收支方式名称快照',
  `account_id`        BIGINT UNSIGNED NOT NULL COMMENT '资金账户ID（首期固定为公司归集户）',
  `account_name`      VARCHAR(128) NOT NULL COMMENT '账户户名快照',
  `account_bank`      VARCHAR(64) NULL COMMENT '开户银行快照',
  `account_no`        VARCHAR(64) NULL COMMENT '账号/收款码快照',
  `balance_before`    DECIMAL(16,2) NOT NULL COMMENT '记账前账户余额',
  `balance_after`     DECIMAL(16,2) NOT NULL COMMENT '记账后账户余额',
  `dept_id`           BIGINT UNSIGNED NOT NULL COMMENT '结算发起机构（数据权限口径，取账单 dept_id；框架按此列过滤）',
  `biz_dept_id`       BIGINT UNSIGNED NOT NULL COMMENT '费用归属机构（统计口径，取账单明细 dept_id 快照）',
  `customer_id`       BIGINT UNSIGNED NULL COMMENT '客户ID快照',
  `customer_name`     VARCHAR(128) NULL COMMENT '客户名称快照',
  `business_date`     DATE NOT NULL COMMENT '业务日期：来源单据业务发生日',
  `accounting_date`   DATE NOT NULL COMMENT '记账日期：结算/支付成功日',
  `period`            CHAR(7) NOT NULL COMMENT '会计期间 yyyy-MM',
  `reverse_of_id`     BIGINT UNSIGNED NULL COMMENT '被冲销的原交易ID（退款交易填写）',
  `reversed_by_id`    BIGINT UNSIGNED NULL COMMENT '冲销它的退款交易ID（原交易填写）',
  `settle_by`         BIGINT UNSIGNED NULL COMMENT '结算人ID',
  `settle_by_name`    VARCHAR(50) NULL COMMENT '结算人姓名快照',
  `remark`            VARCHAR(500) NULL COMMENT '摘要/冲销原因',
  `idem_key`          VARCHAR(96) NOT NULL COMMENT '幂等键：settleId:billItemId:mode（对账净额 billItemId=0）',
  `create_by`         BIGINT UNSIGNED NULL COMMENT '创建人',
  `create_time`       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by`         BIGINT UNSIGNED NULL COMMENT '修改人',
  `update_time`       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  `deleted`           TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：台账禁止置1，保留字段兼容框架',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_trade_no` (`trade_no`),
  UNIQUE KEY `uk_trade_idem` (`idem_key`),
  UNIQUE KEY `uk_trade_settle_item` (`settle_id`,`bill_item_id`,`trade_mode`),
  KEY `idx_trade_time` (`trade_time`),
  KEY `idx_trade_dept_time` (`dept_id`,`trade_time`),
  KEY `idx_trade_bizdept_time` (`biz_dept_id`,`accounting_date`),
  KEY `idx_trade_bill` (`bill_id`),
  KEY `idx_trade_settle` (`settle_id`),
  KEY `idx_trade_source` (`source_type`,`source_id`),
  KEY `idx_trade_counterparty` (`counterparty_type`,`counterparty_id`),
  KEY `idx_trade_account_time` (`account_id`,`trade_time`),
  KEY `idx_trade_fee` (`fee_code`,`trade_time`),
  KEY `idx_trade_status` (`trade_status`,`trade_mode`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='收支交易明细（资金流水台账，只增；冲销走反向交易）';

-- ----------------------------------------------------------------------------
-- 2. 资金账户（首期只启用 1 条公司归集户，多账户二期；表结构按多账户预留）
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `biz_finance_account` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `account_code`    VARCHAR(32) NOT NULL COMMENT '账户编码：AC+6位，全局唯一',
  `account_name`    VARCHAR(128) NOT NULL COMMENT '账户名称/户名',
  `account_type`    TINYINT NOT NULL COMMENT '1公司归集户 2支付通道户 3网点预存户 4其他',
  `dept_id`         BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '归属机构：0=总部全局，>0=网点预存户',
  `pay_channel_id`  BIGINT UNSIGNED NULL COMMENT '关联收支方式（通道户填写）',
  `bank_name`       VARCHAR(64) NULL COMMENT '开户银行',
  `account_no`      VARCHAR(64) NULL COMMENT '银行账号/收款码',
  `currency`        CHAR(3) NOT NULL DEFAULT 'CNY' COMMENT '币种',
  `opening_date`    DATE NULL COMMENT '期初日期',
  `opening_balance` DECIMAL(16,2) NOT NULL DEFAULT 0 COMMENT '期初余额',
  `current_balance` DECIMAL(16,2) NOT NULL DEFAULT 0 COMMENT '当前余额（随流水原子累加）',
  `status`          TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  `remark`          VARCHAR(500) NULL COMMENT '备注',
  `create_by`       BIGINT UNSIGNED NULL COMMENT '创建人',
  `create_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by`       BIGINT UNSIGNED NULL COMMENT '修改人',
  `update_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  `deleted`         TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0正常 1删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_account_code` (`account_code`),
  KEY `idx_account_type` (`account_type`,`status`),
  KEY `idx_account_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='资金账户（归集户/通道户/网点预存户）';

-- ----------------------------------------------------------------------------
-- 3. 单号复用说明（不执行 DDL）
-- ----------------------------------------------------------------------------
-- 收入流水前缀 RE、支出流水前缀 PY，复用 biz_verification_no_seq(seq_date, prefix)。
-- 该表 prefix 为 VARCHAR(8)、current_val 为 INT UNSIGNED，无需扩容；
-- 取号沿用 FinanceNoGenerator.next(prefix)，在结算事务内调用，回滚不留号。
-- 该表已在 DataScopeTables.EXEMPT_TABLES 中登记豁免，无需改动。

-- ----------------------------------------------------------------------------
-- 4. 初始化虚拟归集户（家伟 2026-12-16 定稿：初始只有一条，不关联银行卡）
-- ----------------------------------------------------------------------------
-- 口径：开户行/账号留空（字段保留可空）；期初余额取上线时点实际余额，本地与测试环境为 0；
--       历史账单不补流水，流水从 V61 执行日起记账。
-- 幂等：使用 INSERT ... SELECT ... WHERE NOT EXISTS，重复执行不会产生第二条。
INSERT INTO `biz_finance_account`
  (`account_code`,`account_name`,`account_type`,`dept_id`,`pay_channel_id`,
   `bank_name`,`account_no`,`currency`,`opening_date`,`opening_balance`,`current_balance`,
   `status`,`remark`,`create_by`,`create_time`)
SELECT 'AC000001','公司归集户（虚拟）',1,0,NULL,
       NULL,NULL,'CNY',CURDATE(),0.00,0.00,
       1,'上线初始化：虚拟归集户，期初余额取上线时点实际余额',
       1,NOW()
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM `biz_finance_account`
  WHERE `account_code` = 'AC000001' AND `deleted` = 0
);

-- ----------------------------------------------------------------------------
-- 5. 执行后验证
-- ----------------------------------------------------------------------------
-- SHOW CREATE TABLE biz_finance_trade;
-- SHOW CREATE TABLE biz_finance_account;
-- SELECT COUNT(*) FROM biz_finance_trade;            -- 预期 0
-- SELECT account_code,account_name,bank_name,account_no,current_balance
--   FROM biz_finance_account;                        -- 预期 1 条虚拟归集户，余额 0
-- EXPLAIN SELECT * FROM biz_finance_trade
--   WHERE dept_id = 1 AND trade_time BETWEEN '2026-12-01' AND '2026-12-31'
--   ORDER BY trade_time DESC, id DESC LIMIT 20;      -- 预期命中 idx_trade_dept_time
-- EXPLAIN SELECT * FROM biz_finance_trade
--   WHERE settle_no = 'RAB202612160001';             -- 预期命中 idx_trade_settle
