-- ============================================================================
-- V49 · 核销管理 / 账单中心 / 收支方式 建表
-- 对应设计：2026-12-02/verification-bill-paychannel/verification-design-v1.3.md §7
-- 状态：**待确认，未执行**；确认后复制到 backend/src/main/resources/db/migration/
--
-- 影响面：
--   1) 新增 6 张表，0 张存量表变更、0 条存量数据回填；
--   2) 新表均自带 dept_id / create_by，自动纳入数据权限；
--   3) biz_verification_no_seq 需登记数据权限豁免（代码：DataScopeTables）。
-- 回滚：
--   DROP TABLE IF EXISTS biz_verification_oplog, biz_verification_settle,
--     biz_verification_item, biz_verification_bill, sys_pay_channel,
--     biz_verification_no_seq;
--   回滚前确认无业务数据，或先导出备份。
-- 执行前备份建议：
--   mysqldump --single-transaction yunshu sys_pay_channel biz_verification_bill \
--     biz_verification_item biz_verification_settle biz_verification_oplog \
--     biz_verification_no_seq > backup_before_v49.sql   （表不存在时忽略）
-- ============================================================================
SET NAMES utf8mb4;

-- ----------------------------------------------------------------------------
-- 1. 收支方式（按机构维护）
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_pay_channel` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `channel_type`  TINYINT UNSIGNED NOT NULL COMMENT '收支方式：1微信 2支付宝 3银行卡 4其他 5现金',
  `channel_name`  VARCHAR(64) NOT NULL COMMENT '收支名称，同机构内不可重名',
  `usage_type`    TINYINT UNSIGNED NOT NULL COMMENT '用途：1仅收款 2仅付款 3收付款',
  `account_name`  VARCHAR(128) NULL COMMENT '账户名称/户名',
  `bank_name`     VARCHAR(64) NULL COMMENT '开户银行；channel_type=3 必填',
  `account_no`    VARCHAR(64) NULL COMMENT '银行账号或收款码；channel_type=3 必填',
  `dept_id`       BIGINT UNSIGNED NOT NULL COMMENT '所属机构（数据权限）',
  `status`        TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0停用；停用不可被新账单引用',
  `remark`        VARCHAR(500) NULL COMMENT '配置备注',
  `create_by`     BIGINT UNSIGNED NULL COMMENT '创建人',
  `create_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by`     BIGINT UNSIGNED NULL COMMENT '修改人',
  `update_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  `deleted`       TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0正常 1删除',
  PRIMARY KEY (`id`),
  KEY `idx_pay_channel_dept` (`dept_id`,`status`),
  KEY `idx_pay_channel_name` (`dept_id`,`channel_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='收支方式表（核销/对账收付款账户，按机构维护）';

-- ----------------------------------------------------------------------------
-- 2. 账单主表（核销 + 承运商对账 + 网点对账共用）
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `biz_verification_bill` (
  `id`                    BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `bill_no`               VARCHAR(20) NOT NULL COMMENT '账单号 SOA+yyyyMMdd+4位日流水，逻辑删除后不复用',
  `dept_id`               BIGINT UNSIGNED NOT NULL COMMENT '账单归属机构（发起人当前机构）',
  `bill_type`             TINYINT NOT NULL COMMENT '1运单收付款 2车次收付款 3手工单据 4承运商对账 5网点对账',
  `business_type`         TINYINT NOT NULL COMMENT '1运费 2返款 3运输费 4落货费 5外转费 6派送费 7代收款 8承运商往来 9网点往来',
  `pay_direction`         TINYINT NOT NULL COMMENT '1收款/应收 2付款/应付 3无需收付',
  `total_amount`          DECIMAL(14,2) NOT NULL COMMENT '账单金额：核销=Σ(sign×明细实核)；对账=|net_amount|',
  `net_amount`            DECIMAL(14,2) NOT NULL DEFAULT 0 COMMENT '净额（带符号）：对账=应收−应付；核销账单=total_amount',
  `gross_receivable`      DECIMAL(14,2) NOT NULL DEFAULT 0 COMMENT '应收合计（仅对账账单）',
  `gross_payable`         DECIMAL(14,2) NOT NULL DEFAULT 0 COMMENT '应付合计（仅对账账单）',
  `period_start`          DATE NULL COMMENT '实际对账区间开始（仅对账账单）',
  `period_end`            DATE NULL COMMENT '实际对账区间结束（仅对账账单）',
  `counterparty_id`       BIGINT UNSIGNED NULL COMMENT '对手方ID（对账=网点/承运商ID）',
  `counterparty_type`     TINYINT NULL COMMENT '对手方类型：1客户 2网点 3承运商 4其他',
  `counterparty_name`     VARCHAR(128) NULL COMMENT '对手方名称（核销手工录入；对账快照）',
  `counterparty_phone`    VARCHAR(20) NULL COMMENT '对手方电话',
  `counterparty_role`     TINYINT NULL COMMENT '1付款人 2收款人',
  `agent_name`            VARCHAR(64) NULL COMMENT '经办人',
  `audit_status`          TINYINT NOT NULL DEFAULT 0 COMMENT '0待审核 1已审核 2已驳回',
  `settle_status`         TINYINT NOT NULL DEFAULT 0 COMMENT '0未结算 1已结算',
  `pay_channel_id`        BIGINT UNSIGNED NULL COMMENT '收支方式ID',
  `pay_channel_type`      TINYINT NULL COMMENT '收支方式类型快照',
  `pay_channel_name`      VARCHAR(64) NULL COMMENT '收支名称快照',
  `account_name`          VARCHAR(128) NULL COMMENT '户名快照',
  `bank_name`             VARCHAR(64) NULL COMMENT '开户银行快照',
  `account_no`            VARCHAR(64) NULL COMMENT '账号/收款码快照',
  `summary`               VARCHAR(200) NOT NULL COMMENT '摘要（必填，≤200字）',
  `item_count`            INT NOT NULL DEFAULT 0 COMMENT '明细行数',
  `verify_time`           DATETIME NULL COMMENT '核销/发起时间',
  `verify_by`             BIGINT UNSIGNED NULL COMMENT '发起人ID',
  `verify_by_name`        VARCHAR(50) NULL COMMENT '发起人姓名快照',
  `audit_time`            DATETIME NULL COMMENT '审核时间',
  `audit_by`              BIGINT UNSIGNED NULL COMMENT '审核人ID',
  `audit_by_name`         VARCHAR(50) NULL COMMENT '审核人姓名快照',
  `audit_remark`          VARCHAR(500) NULL COMMENT '审核意见（驳回必填）',
  `cancel_audit_time`     DATETIME NULL COMMENT '取消审核时间',
  `cancel_audit_by`       BIGINT UNSIGNED NULL COMMENT '取消审核人ID',
  `cancel_audit_by_name`  VARCHAR(50) NULL COMMENT '取消审核人姓名快照',
  `cancel_audit_reason`   VARCHAR(500) NULL COMMENT '取消审核原因（必填）',
  `settle_no`             VARCHAR(20) NULL COMMENT '结算单号 RAB+yyyyMMdd+4位日流水',
  `settle_time`           DATETIME NULL COMMENT '结算时间',
  `settle_by`             BIGINT UNSIGNED NULL COMMENT '结算人ID',
  `settle_by_name`        VARCHAR(50) NULL COMMENT '结算人姓名快照',
  `settle_remark`         VARCHAR(500) NULL COMMENT '结算备注',
  `cancel_settle_time`    DATETIME NULL COMMENT '取消结算时间',
  `cancel_settle_by`      BIGINT UNSIGNED NULL COMMENT '取消结算人ID',
  `cancel_settle_by_name` VARCHAR(50) NULL COMMENT '取消结算人姓名快照',
  `cancel_settle_reason`  VARCHAR(500) NULL COMMENT '取消结算原因（必填）',
  `create_by`             BIGINT UNSIGNED NULL COMMENT '创建人',
  `create_time`           DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by`             BIGINT UNSIGNED NULL COMMENT '修改人',
  `update_time`           DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  `deleted`               TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0正常 1撤销/删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_bill_no` (`bill_no`),
  UNIQUE KEY `uk_settle_no` (`settle_no`),
  KEY `idx_bill_dept_time` (`dept_id`,`create_time`),
  KEY `idx_bill_status` (`audit_status`,`settle_status`),
  KEY `idx_bill_type_status` (`bill_type`,`audit_status`,`settle_status`),
  KEY `idx_bill_business` (`business_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='账单主表（核销 + 承运商对账 + 网点对账共用）';

-- ----------------------------------------------------------------------------
-- 3. 账单明细（一行=一个单据的一个费用项）
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `biz_verification_item` (
  `id`                  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `bill_id`             BIGINT UNSIGNED NOT NULL COMMENT '账单ID',
  `fee_id`              BIGINT UNSIGNED NULL COMMENT 'biz_waybill_fee.id；收入支付方式拆分为空；运输费取车次级、落货费取子车次级事实行',
  `source_type`         TINYINT NOT NULL COMMENT '1运单 2车次 3子车次（目的网点）',
  `source_id`           BIGINT UNSIGNED NOT NULL COMMENT '来源单据ID',
  `source_no`           VARCHAR(64) NOT NULL COMMENT '来源单号快照（运单号/车次号/子车次号）',
  `trip_dest_id`        BIGINT UNSIGNED NULL COMMENT '子车次ID快照（落货费/对账明细）',
  `dest_dept_id`        BIGINT UNSIGNED NULL COMMENT '目的网点ID快照（网点对账/子车次费用）',
  `dest_dept_name`      VARCHAR(50) NULL COMMENT '目的网点名称快照',
  `dept_id`             BIGINT UNSIGNED NOT NULL COMMENT '费用归属机构快照',
  `customer_id`         BIGINT UNSIGNED NULL COMMENT '客户ID快照',
  `customer_name`       VARCHAR(128) NULL COMMENT '客户名称快照',
  `source_status`       TINYINT NULL COMMENT '源单据状态快照',
  `source_status_name`  VARCHAR(50) NULL COMMENT '源单据状态名称快照',
  `source_relate_no`    VARCHAR(64) NULL COMMENT '关联单号快照',
  `source_ship_no`      VARCHAR(64) NULL COMMENT '车次号快照',
  `source_dest_name`    VARCHAR(50) NULL COMMENT '目的网点名称快照（兼容字段，等同 dest_dept_name）',
  `source_cargo`        VARCHAR(255) NULL COMMENT '货物名称快照',
  `transfer_id`         BIGINT UNSIGNED NULL COMMENT '外转任务ID（承运商对账明细）',
  `transfer_task_no`    VARCHAR(32) NULL COMMENT '外转任务号快照（承运商对账明细）',
  `transfer_no`         VARCHAR(32) NULL COMMENT '承运商外转单号快照（承运商对账明细）',
  `transfer_time`       DATETIME NULL COMMENT '转出时间快照（承运商对账明细/实际对账区间）',
  `sign_status`         TINYINT NULL COMMENT '签收状态快照：0未签收 1已签收（对账明细）',
  `sign_time`           DATETIME NULL COMMENT '签收时间快照（对账明细）',
  `fee_code`            VARCHAR(16) NOT NULL COMMENT '费用编码：INC01-04 或 FEE00xx',
  `fee_name`            VARCHAR(64) NOT NULL COMMENT '费用名称快照',
  `fee_category`        TINYINT NOT NULL COMMENT '1收入 2成本 3代收 4代付',
  `sign`                TINYINT NOT NULL DEFAULT 1 COMMENT '1加项 2减项；全部Tab返款明细、对账账单减项为2',
  `fee_amount`          DECIMAL(14,2) NOT NULL COMMENT '费用金额快照',
  `verified_before`     DECIMAL(14,2) NOT NULL DEFAULT 0 COMMENT '本次前已核（已结算）快照',
  `pending_before`      DECIMAL(14,2) NOT NULL DEFAULT 0 COMMENT '本次前在途占用快照',
  `actual_amount`       DECIMAL(14,2) NOT NULL COMMENT '本次实际核销/对账金额（>0）',
  `verify_time`         DATETIME NULL COMMENT '核销/发起时间',
  `settle_time`         DATETIME NULL COMMENT '结算时间',
  `verify_by_name`      VARCHAR(50) NULL COMMENT '发起人姓名快照',
  `audit_by_name`       VARCHAR(50) NULL COMMENT '审核人姓名快照',
  `settle_by_name`      VARCHAR(50) NULL COMMENT '结算人姓名快照',
  `create_time`         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  `deleted`             TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0正常 1随账单撤销',
  PRIMARY KEY (`id`),
  KEY `idx_item_bill` (`bill_id`),
  KEY `idx_item_source` (`source_type`,`source_id`,`fee_code`,`trip_dest_id`),
  KEY `idx_item_fee_id` (`fee_id`,`trip_dest_id`),
  KEY `idx_item_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='账单明细（核销/对账共用；一行=一个单据的一个费用项）';

-- ----------------------------------------------------------------------------
-- 4. 结算记录（旧号作废留痕，重结新号）
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `biz_verification_settle` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `bill_id`        BIGINT UNSIGNED NOT NULL COMMENT '账单ID',
  `settle_no`      VARCHAR(20) NOT NULL COMMENT '结算单号 RAB+yyyyMMdd+4位日流水',
  `bill_no`        VARCHAR(20) NOT NULL COMMENT '账单号快照',
  `settle_amount`  DECIMAL(14,2) NOT NULL COMMENT '本次结算金额（整单全额）',
  `status`         TINYINT NOT NULL DEFAULT 1 COMMENT '1有效 2已作废（取消结算）',
  `settle_by`      BIGINT UNSIGNED NULL COMMENT '结算人ID',
  `settle_by_name` VARCHAR(50) NULL COMMENT '结算人姓名快照',
  `settle_time`    DATETIME NOT NULL COMMENT '结算时间',
  `cancel_by`      BIGINT UNSIGNED NULL COMMENT '取消结算人ID',
  `cancel_by_name` VARCHAR(50) NULL COMMENT '取消结算人姓名快照',
  `cancel_time`    DATETIME NULL COMMENT '取消结算时间',
  `cancel_reason`  VARCHAR(500) NULL COMMENT '取消结算原因',
  `dept_id`        BIGINT UNSIGNED NOT NULL COMMENT '归属机构',
  `create_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `deleted`        TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_settle_no` (`settle_no`),
  KEY `idx_settle_bill` (`bill_id`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='结算记录（旧号作废留痕，重结新号）';

-- ----------------------------------------------------------------------------
-- 5. 操作日志（只增不删）
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `biz_verification_oplog` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `bill_no`       VARCHAR(20) NOT NULL COMMENT '账单号（删除后仍可追溯）',
  `bill_id`       BIGINT UNSIGNED NULL COMMENT '账单ID快照',
  `action`        TINYINT NOT NULL COMMENT '1发起 2审核通过 3驳回 4取消审核 5结算 6取消结算 7撤销',
  `operator_id`   BIGINT UNSIGNED NULL COMMENT '操作人ID',
  `operator_name` VARCHAR(50) NOT NULL COMMENT '操作人姓名快照',
  `op_time`       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
  `amount`        DECIMAL(14,2) NOT NULL COMMENT '本次涉及金额',
  `bill_total`    DECIMAL(14,2) NULL COMMENT '动作时账单金额快照',
  `item_snapshot` JSON NULL COMMENT '明细快照 JSON；撤销必须写',
  `remark`        VARCHAR(500) NULL COMMENT '意见/原因/备注',
  `idem_key`      VARCHAR(64) NULL COMMENT '幂等键（发起时写入）',
  `dept_id`       BIGINT UNSIGNED NOT NULL COMMENT '机构ID',
  `create_by`     BIGINT UNSIGNED NULL COMMENT '写入人',
  `create_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '写入时间',
  PRIMARY KEY (`id`),
  KEY `idx_oplog_bill_no` (`bill_no`),
  KEY `idx_oplog_action_time` (`action`,`op_time`),
  UNIQUE KEY `uk_oplog_idem` (`idem_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='账单操作日志（只增不删）';

-- ----------------------------------------------------------------------------
-- 6. 单号日流水（数据权限豁免，代码 DataScopeTables 需登记）
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `biz_verification_no_seq` (
  `seq_date`    DATE NOT NULL COMMENT '流水日期',
  `prefix`      VARCHAR(8) NOT NULL COMMENT '前缀：SOA/RAB',
  `current_val` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '当日已分配最大流水',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`seq_date`,`prefix`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='账单/结算单日流水（数据权限豁免）';
