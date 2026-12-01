-- ============================================================================
-- V45 外转管理·货物转出（方案 D v2.1：一票一条记录 + 运单子状态 + 费用台账）
-- 前置：V44 已启用 FEE0023 外转费 / FEE0027 外转送货费并修正取数来源，本脚本不重复 DML。
-- 变更内容：
--   1) biz_waybill 新增外转子状态列 transfer_status（0 待转出 / 2 已转出 / 3 已签收）
--   2) 新建逐票外转记录表 biz_transfer_record，waybill_id 唯一（一票一条）
--   3) 菜单 1701「货物转出」下新增 4 条按钮权限（按 perms 判重）
-- 口径：
--   - 不建任务主表、不生成任务号；批次只是页面多选。
--   - 承运商/外转单号/转出时间/签收/收货人/货物快照落记录表；金额只落 biz_waybill_fee。
--   - 取消后重转覆盖同一行（record_status 9→0），历史靠 biz_waybill_log。
-- 执行前：备份 biz_waybill / biz_waybill_fee / sys_menu；由 Flyway 启动执行，禁止手工连库。
-- 回滚：DROP TABLE biz_transfer_record；删除 4 条按钮权限；删除 idx_transfer_status 与 transfer_status 列。
-- ============================================================================
SET NAMES utf8mb4;

-- ----------------------------------------------------------------------------
-- 1) 运单外转子状态列（幂等）
-- ----------------------------------------------------------------------------
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_waybill'
                 AND COLUMN_NAME = 'transfer_status') = 0,
  'ALTER TABLE `biz_waybill` ADD COLUMN `transfer_status` TINYINT NOT NULL DEFAULT 0 COMMENT ''外转状态：0=待转出 2=已转出 3=已签收''',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.STATISTICS
               WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_waybill'
                 AND INDEX_NAME = 'idx_transfer_status') = 0,
  'ALTER TABLE `biz_waybill` ADD KEY `idx_transfer_status` (`transfer_status`)',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ----------------------------------------------------------------------------
-- 2) 外转逐票记录表（一票一条：UNIQUE(waybill_id)）
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `biz_transfer_record` (
  `id`                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `waybill_id`        BIGINT          NOT NULL                COMMENT '运单ID，一票一条',
  `waybill_no`        VARCHAR(32)     NOT NULL                COMMENT '运单号快照',
  `carrier_id`        BIGINT          DEFAULT NULL            COMMENT '承运商ID',
  `carrier_name`      VARCHAR(64)     DEFAULT NULL            COMMENT '承运商名称快照',
  `carrier_contact`   VARCHAR(32)     DEFAULT NULL            COMMENT '承运商联系人快照',
  `carrier_phone`     VARCHAR(20)     DEFAULT NULL            COMMENT '承运商电话快照',
  `transfer_no`       VARCHAR(32)     DEFAULT NULL            COMMENT '外转单号',
  `transfer_remark`   VARCHAR(200)    DEFAULT NULL            COMMENT '外转备注',
  `transfer_time`     DATETIME        NOT NULL                COMMENT '转出时间',
  `record_status`     TINYINT         NOT NULL DEFAULT 0      COMMENT '记录状态：0=已转出 1=已签收 9=已取消',
  `receiver_name`     VARCHAR(32)     DEFAULT NULL            COMMENT '收货人快照',
  `receiver_phone`    VARCHAR(20)     DEFAULT NULL            COMMENT '收货电话快照',
  `receiver_address`  VARCHAR(256)    DEFAULT NULL            COMMENT '收货地址快照',
  `goods_name`        VARCHAR(128)    DEFAULT NULL            COMMENT '货物名称快照',
  `quantity`          INT             DEFAULT NULL            COMMENT '数量快照',
  `weight`            DECIMAL(12,2)   DEFAULT NULL            COMMENT '重量快照(kg)',
  `volume`            DECIMAL(12,4)   DEFAULT NULL            COMMENT '体积快照(m³)',
  `sign_name`         VARCHAR(32)     DEFAULT NULL            COMMENT '签收人',
  `sign_id_card`      VARCHAR(32)     DEFAULT NULL            COMMENT '签收人身份证号',
  `sign_remark`       VARCHAR(500)    DEFAULT NULL            COMMENT '签收备注',
  `sign_time`         DATETIME        DEFAULT NULL            COMMENT '签收时间',
  `dept_id`           BIGINT          NOT NULL                COMMENT '归属机构（数据权限）',
  `create_by`         BIGINT          DEFAULT NULL            COMMENT '创建人ID',
  `update_by`         BIGINT          DEFAULT NULL            COMMENT '更新人ID',
  `deleted`           TINYINT         NOT NULL DEFAULT 0      COMMENT '是否删除：0=否 1=是',
  `create_time`       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`       DATETIME        DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_waybill` (`waybill_id`),
  KEY `idx_status_time` (`record_status`, `transfer_time`),
  KEY `idx_carrier` (`carrier_id`),
  KEY `idx_dept_time` (`dept_id`, `transfer_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='外转逐票记录（无任务头、无任务号）';

-- ----------------------------------------------------------------------------
-- 3) 按钮权限（父级 1701 货物转出）
-- ----------------------------------------------------------------------------
SET @exists = (SELECT COUNT(*) FROM `sys_menu` WHERE `perms` = 'transfer:out:add' AND `deleted` = 0);
INSERT INTO `sys_menu`
  (`parent_id`, `menu_name`, `menu_type`, `route_path`, `component`, `redirect`,
   `perms`, `icon`, `terminal_type`, `sort_order`, `visible`, `status`, `keep_alive`, `affix`, `remark`)
SELECT 1701, '新建转出', 3, NULL, NULL, NULL, 'transfer:out:add', NULL, 'PC', 10, 1, 1, 0, 0,
       '按钮权限：货物转出-新建转出'
FROM DUAL WHERE @exists = 0;

SET @exists = (SELECT COUNT(*) FROM `sys_menu` WHERE `perms` = 'transfer:out:edit' AND `deleted` = 0);
INSERT INTO `sys_menu`
  (`parent_id`, `menu_name`, `menu_type`, `route_path`, `component`, `redirect`,
   `perms`, `icon`, `terminal_type`, `sort_order`, `visible`, `status`, `keep_alive`, `affix`, `remark`)
SELECT 1701, '修改转出', 3, NULL, NULL, NULL, 'transfer:out:edit', NULL, 'PC', 20, 1, 1, 0, 0,
       '按钮权限：货物转出-修改转出'
FROM DUAL WHERE @exists = 0;

SET @exists = (SELECT COUNT(*) FROM `sys_menu` WHERE `perms` = 'transfer:out:cancel' AND `deleted` = 0);
INSERT INTO `sys_menu`
  (`parent_id`, `menu_name`, `menu_type`, `route_path`, `component`, `redirect`,
   `perms`, `icon`, `terminal_type`, `sort_order`, `visible`, `status`, `keep_alive`, `affix`, `remark`)
SELECT 1701, '取消转出', 3, NULL, NULL, NULL, 'transfer:out:cancel', NULL, 'PC', 30, 1, 1, 0, 0,
       '按钮权限：货物转出-取消转出'
FROM DUAL WHERE @exists = 0;

SET @exists = (SELECT COUNT(*) FROM `sys_menu` WHERE `perms` = 'transfer:out:sign' AND `deleted` = 0);
INSERT INTO `sys_menu`
  (`parent_id`, `menu_name`, `menu_type`, `route_path`, `component`, `redirect`,
   `perms`, `icon`, `terminal_type`, `sort_order`, `visible`, `status`, `keep_alive`, `affix`, `remark`)
SELECT 1701, '签收', 3, NULL, NULL, NULL, 'transfer:out:sign', NULL, 'PC', 40, 1, 1, 0, 0,
       '按钮权限：货物转出-外转签收'
FROM DUAL WHERE @exists = 0;
