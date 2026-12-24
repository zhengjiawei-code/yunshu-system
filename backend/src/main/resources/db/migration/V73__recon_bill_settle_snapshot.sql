-- 网点对账 P1：账单/明细口径快照列
-- 依据：2026-12-21/branch-reconciliation-design/README.md §4.3 / §4.4
-- 说明：全部为可空快照列（除 included 默认 1），仅 bill_type=5 网点对账账单使用；
--       现有 bill_type=5 账单为 0 行，加列不影响存量核销/对账数据。

-- ----------------------------------------------------------------------------
-- 1. 账单主表：结算方式 / 公式 / 分成 / 分摊 / 勾选 / 归属快照
-- ----------------------------------------------------------------------------
ALTER TABLE `biz_verification_bill`
  -- ① 结算方式与比例
  ADD COLUMN `settle_mode`              TINYINT UNSIGNED NULL COMMENT '对账时结算方式快照：1一票一议 2按比例',
  ADD COLUMN `settle_ratio`             DECIMAL(7,4) NULL     COMMENT '对账时结算比例快照(%)；参与落货分成计算',
  -- ② 结算公式快照（固定口径，仍留快照以复算）
  ADD COLUMN `settle_formula_id`        BIGINT UNSIGNED NULL  COMMENT '结算公式ID（formula_type=1，当前恒为内置那条）',
  ADD COLUMN `settle_formula_name`      VARCHAR(64) NULL      COMMENT '结算公式名称快照',
  ADD COLUMN `settle_formula_ver`       INT NULL              COMMENT '结算公式版本快照',
  ADD COLUMN `settle_expression`        VARCHAR(1000) NULL    COMMENT '结算表达式快照（固定式）',
  -- ③ 落货分成快照（四件套 + 合计）
  ADD COLUMN `landing_share_formula_id`   BIGINT UNSIGNED NULL COMMENT '落货分成公式ID（formula_type=2）',
  ADD COLUMN `landing_share_formula_name` VARCHAR(64) NULL     COMMENT '落货分成公式名称快照',
  ADD COLUMN `landing_share_formula_ver`  INT NULL             COMMENT '落货分成公式版本快照',
  ADD COLUMN `landing_share_expression`   VARCHAR(1000) NULL   COMMENT '落货分成表达式快照',
  ADD COLUMN `landing_share_total`        DECIMAL(14,2) NULL   COMMENT '落货分成合计（=Σ各票分成，逐票取整后相加）',
  -- ④ 分摊与勾选快照
  ADD COLUMN `alloc_rule`         TINYINT UNSIGNED NULL COMMENT '到站费用分摊规则快照：1按重量 2按体积 3按重泡比计费重量',
  ADD COLUMN `alloc_rule_name`    VARCHAR(32) NULL      COMMENT '分摊规则可读快照，如「按重泡比（计费重量）」',
  ADD COLUMN `alloc_source_total` DECIMAL(14,2) NULL    COMMENT '本次到站费用原额合计（分摊前）',
  ADD COLUMN `alloc_amount_total` DECIMAL(14,2) NULL    COMMENT '本次分摊回去的金额合计',
  ADD COLUMN `excluded_summary`   VARCHAR(2000) NULL    COMMENT '被取消勾选的明细摘要 JSON',
  ADD COLUMN `excluded_count`     INT UNSIGNED NULL     COMMENT '被取消勾选的明细条数',
  -- ⑤ 对账归属
  ADD COLUMN `trip_dest_id`   BIGINT UNSIGNED NULL COMMENT '网点对账对应子车次ID（bill_type=5 必填）',
  ADD COLUMN `dest_dept_id`   BIGINT UNSIGNED NULL COMMENT '运达网点ID快照（=counterparty_id，冗余便于筛选与索引）',
  ADD COLUMN `recon_group_no` VARCHAR(32) NULL     COMMENT '对账分组号：同一运达网点多子车次合批时使用',
  ADD KEY `idx_bill_recon_dest` (`bill_type`,`dest_dept_id`,`audit_status`),
  ADD KEY `idx_bill_recon_dest_row` (`trip_dest_id`,`deleted`);

-- ----------------------------------------------------------------------------
-- 2. 账单明细：计算项（RCP01 比例）/ 分摊项 / 勾选
--    注：trip_dest_id、dest_dept_id 已存在于 V49，不重复新增
-- ----------------------------------------------------------------------------
ALTER TABLE `biz_verification_item`
  ADD COLUMN `calc_ratio`         DECIMAL(7,4) NULL    COMMENT '计算项比例快照(%)：落货分成(RCP01)存该票适用比例，其它费用项为 NULL',
  ADD COLUMN `alloc_rule`         TINYINT UNSIGNED NULL COMMENT '分摊规则快照：1按重量 2按体积 3按重泡比计费重量；仅分摊项有值',
  ADD COLUMN `alloc_source_id`    BIGINT UNSIGNED NULL COMMENT '分摊来源：承载原费用的子车次 biz_trip_dest.id',
  ADD COLUMN `alloc_source_total` DECIMAL(14,2) NULL   COMMENT '分摊组原额（该子车次该费用项的原额）',
  ADD COLUMN `alloc_base`         DECIMAL(14,2) NULL   COMMENT '本票分摊基数：按 alloc_rule 取重量/体积/计费重量',
  ADD COLUMN `alloc_base_total`   DECIMAL(14,2) NULL   COMMENT '分摊组基数合计',
  ADD COLUMN `alloc_ratio`        DECIMAL(9,6) NULL    COMMENT '本票分摊占比 = alloc_base / alloc_base_total',
  ADD COLUMN `included`           TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否参与本次对账：1参与 0未参与（当前策略未勾选不生成明细，故恒为1）',
  ADD KEY `idx_item_calc` (`fee_code`,`bill_id`),
  ADD KEY `idx_item_alloc` (`alloc_source_id`,`fee_code`);
