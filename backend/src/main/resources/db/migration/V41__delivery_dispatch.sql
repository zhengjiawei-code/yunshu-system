-- ============================================================================
-- 送货管理·货物派送（家伟已批准执行；执行前贴最终列清单 + 备份）
-- 参考：luohuo-system backend/database（biz_dispatch / biz_dispatch_item）
-- 变更内容：
--   1) 运单表 biz_waybill 新增派送状态/送货登记列（不含派送费金额列）
--   2) 新建派送任务主表 biz_dispatch
--   3) 新建派送任务明细表 biz_dispatch_item（含派送费/派送其他费快照）
--   4) 新增 4 条按钮权限（父级 1601 货物派送）
-- 说明：
--   - 不生成送货任务号：无 dispatch_no 列、无取号逻辑
--   - 派送费/派送其他费不落运单金额列，唯一落点 biz_dispatch_item.dispatch_fee / dispatch_other_fee（单一口径，不双写）
--   - 字符集与全库一致：utf8mb4 / utf8mb4_0900_ai_ci
--   - 执行方式：停服 → 备份 → 移入 db/migration → 重新打包 → 新 jar 启动（Flyway 自动执行）
--   - 回滚脚本：V41__delivery_dispatch_rollback.sql
-- 风险：
--   - biz_waybill 仅新增可空/带默认值列，不改既有列；MySQL 8 加列一般走 INSTANT
--   - 新建两张业务表，不影响既有表；按钮权限仅新增 4 行
--   - FEE0022/FEE0026 启用及 source_field 调整属 DML，见 DML 待审稿，需单独确认
-- ============================================================================
SET NAMES utf8mb4;

-- ----------------------------------------------------------------------------
-- 1) 运单表新增派送状态/送货登记列（不新增派送费金额列）
-- ----------------------------------------------------------------------------
-- 幂等加列：本地曾回滚 V41，可能残留 dispatch_status，避免重复列导致启动失败
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_waybill'
                 AND COLUMN_NAME = 'dispatch_status') = 0,
  'ALTER TABLE `biz_waybill` ADD COLUMN `dispatch_status` TINYINT NOT NULL DEFAULT 0 COMMENT ''派送状态：0=待派送 2=派送中 3=派送完成''',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_waybill'
                 AND COLUMN_NAME = 'delivery_type') = 0,
  'ALTER TABLE `biz_waybill` ADD COLUMN `delivery_type` TINYINT NULL DEFAULT NULL COMMENT ''送货类型：1=专车配送 2=拼车配送（派送任务登记）''',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_waybill'
                 AND COLUMN_NAME = 'delivery_vehicle_type') = 0,
  'ALTER TABLE `biz_waybill` ADD COLUMN `delivery_vehicle_type` VARCHAR(64) NULL DEFAULT NULL COMMENT ''送货车型（派送任务登记）''',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_waybill'
                 AND COLUMN_NAME = 'delivery_remark') = 0,
  'ALTER TABLE `biz_waybill` ADD COLUMN `delivery_remark` VARCHAR(200) NULL DEFAULT NULL COMMENT ''送货备注（派送任务登记，运单级）''',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ----------------------------------------------------------------------------
-- 2) 派送任务主表
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `biz_dispatch` (
  `id`                        BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `delivery_type`             TINYINT         NOT NULL                COMMENT '送货类型：1=专车配送 2=拼车配送',
  `delivery_vehicle_type`     VARCHAR(64)     NOT NULL                COMMENT '送货车型',
  `vehicle_no`                VARCHAR(32)     DEFAULT NULL            COMMENT '配送车辆（车牌）',
  `driver_name`               VARCHAR(32)     DEFAULT NULL            COMMENT '配送司机',
  `driver_phone`              VARCHAR(20)     DEFAULT NULL            COMMENT '司机电话',
  `task_status`               TINYINT         NOT NULL DEFAULT 2      COMMENT '任务状态：2=派送中 3=派送完成 9=已取消',
  `waybill_count`             INT             NOT NULL DEFAULT 0      COMMENT '运单数（冗余）',
  `total_dispatch_fee`        DECIMAL(12,2)   NOT NULL DEFAULT 0.00   COMMENT '派送费合计（冗余，与费用明细同口径）',
  `total_dispatch_other_fee`  DECIMAL(12,2)   NOT NULL DEFAULT 0.00   COMMENT '派送其他费合计（冗余，与费用明细同口径）',
  `dispatch_time`             DATETIME        DEFAULT NULL            COMMENT '派送时间',
  `finish_time`               DATETIME        DEFAULT NULL            COMMENT '完成时间（全部签收）',
  `remark`                    VARCHAR(500)    DEFAULT NULL            COMMENT '任务备注',
  `dept_id`                   BIGINT          NOT NULL                COMMENT '归属机构（数据权限过滤字段）',
  `create_by`                 BIGINT          DEFAULT NULL            COMMENT '创建人ID',
  `update_by`                 BIGINT          DEFAULT NULL            COMMENT '更新人ID',
  `deleted`                   TINYINT         NOT NULL DEFAULT 0      COMMENT '是否删除：0=否 1=是',
  `create_time`               DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`               DATETIME        DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_dept_status_time` (`dept_id`, `task_status`, `dispatch_time`),
  KEY `idx_dispatch_time` (`dispatch_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='派送任务主表（货物派送）';

-- ----------------------------------------------------------------------------
-- 3) 派送任务明细表
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `biz_dispatch_item` (
  `id`                    BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `dispatch_id`           BIGINT          NOT NULL                COMMENT '派送任务ID',
  `waybill_id`            BIGINT          NOT NULL                COMMENT '运单ID',
  `waybill_no`            VARCHAR(32)     DEFAULT NULL            COMMENT '运单号快照',
  `dispatch_fee`          DECIMAL(12,2)   NOT NULL DEFAULT 0.00   COMMENT '派送费：唯一落点，FEE0022 取数来源',
  `dispatch_other_fee`    DECIMAL(12,2)   NOT NULL DEFAULT 0.00   COMMENT '派送其他费：唯一落点，FEE0026 取数来源',
  `delivery_remark`       VARCHAR(200)    DEFAULT NULL            COMMENT '送货备注',
  `receiver_name`         VARCHAR(32)     DEFAULT NULL            COMMENT '收货人快照',
  `receiver_phone`        VARCHAR(20)     DEFAULT NULL            COMMENT '收货人电话快照',
  `receiver_address`      VARCHAR(256)    DEFAULT NULL            COMMENT '收货地址快照',
  `quantity`              INT             DEFAULT NULL            COMMENT '数量快照',
  `weight`                DECIMAL(12,2)   DEFAULT NULL            COMMENT '重量快照(kg)',
  `volume`                DECIMAL(12,4)   DEFAULT NULL            COMMENT '体积快照(m³)',
  `item_status`           TINYINT         NOT NULL DEFAULT 0      COMMENT '明细状态：0=派送中 1=已签收 9=已取消',
  `sign_time`             DATETIME        DEFAULT NULL            COMMENT '签收时间',
  `sign_name`             VARCHAR(32)     DEFAULT NULL            COMMENT '签收人姓名',
  `sign_id_card`          VARCHAR(32)     DEFAULT NULL            COMMENT '签收人身份证号（选填）',
  `sign_remark`           VARCHAR(500)    DEFAULT NULL            COMMENT '签收备注（选填）',
  `dept_id`               BIGINT          NOT NULL                COMMENT '归属机构（数据权限过滤字段）',
  `create_by`             BIGINT          DEFAULT NULL            COMMENT '创建人ID',
  `update_by`             BIGINT          DEFAULT NULL            COMMENT '更新人ID',
  `deleted`               TINYINT         NOT NULL DEFAULT 0      COMMENT '是否删除：0=否 1=是',
  `create_time`           DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`           DATETIME        DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_dispatch_id` (`dispatch_id`, `item_status`),
  KEY `idx_waybill_id` (`waybill_id`, `item_status`),
  KEY `idx_dept_time` (`dept_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='派送任务明细（货物派送）';

-- ----------------------------------------------------------------------------
-- 5) 按钮权限（父级 1601 货物派送）
--    按 perms 判重插入，不写死 ID；已存在则跳过
-- ----------------------------------------------------------------------------
SET @dispatch_add_exists = (
  SELECT COUNT(*) FROM `sys_menu` WHERE `perms` = 'delivery:dispatch:add' AND `deleted` = 0
);
INSERT INTO `sys_menu`
  (`parent_id`, `menu_name`, `menu_type`, `route_path`, `component`, `redirect`,
   `perms`, `icon`, `terminal_type`, `sort_order`, `visible`, `status`, `keep_alive`, `affix`, `remark`)
SELECT 1601, '新建派送', 3, NULL, NULL, NULL, 'delivery:dispatch:add', NULL, 'PC', 10, 1, 1, 0, 0,
       '按钮权限：货物派送-新建派送'
FROM DUAL WHERE @dispatch_add_exists = 0;

SET @dispatch_edit_exists = (
  SELECT COUNT(*) FROM `sys_menu` WHERE `perms` = 'delivery:dispatch:edit' AND `deleted` = 0
);
INSERT INTO `sys_menu`
  (`parent_id`, `menu_name`, `menu_type`, `route_path`, `component`, `redirect`,
   `perms`, `icon`, `terminal_type`, `sort_order`, `visible`, `status`, `keep_alive`, `affix`, `remark`)
SELECT 1601, '修改派送', 3, NULL, NULL, NULL, 'delivery:dispatch:edit', NULL, 'PC', 20, 1, 1, 0, 0,
       '按钮权限：货物派送-修改派送'
FROM DUAL WHERE @dispatch_edit_exists = 0;

SET @dispatch_cancel_exists = (
  SELECT COUNT(*) FROM `sys_menu` WHERE `perms` = 'delivery:dispatch:cancel' AND `deleted` = 0
);
INSERT INTO `sys_menu`
  (`parent_id`, `menu_name`, `menu_type`, `route_path`, `component`, `redirect`,
   `perms`, `icon`, `terminal_type`, `sort_order`, `visible`, `status`, `keep_alive`, `affix`, `remark`)
SELECT 1601, '取消派送', 3, NULL, NULL, NULL, 'delivery:dispatch:cancel', NULL, 'PC', 30, 1, 1, 0, 0,
       '按钮权限：货物派送-取消派送'
FROM DUAL WHERE @dispatch_cancel_exists = 0;

SET @dispatch_sign_exists = (
  SELECT COUNT(*) FROM `sys_menu` WHERE `perms` = 'delivery:dispatch:sign' AND `deleted` = 0
);
INSERT INTO `sys_menu`
  (`parent_id`, `menu_name`, `menu_type`, `route_path`, `component`, `redirect`,
   `perms`, `icon`, `terminal_type`, `sort_order`, `visible`, `status`, `keep_alive`, `affix`, `remark`)
SELECT 1601, '签收', 3, NULL, NULL, NULL, 'delivery:dispatch:sign', NULL, 'PC', 40, 1, 1, 0, 0,
       '按钮权限：货物派送-派送签收'
FROM DUAL WHERE @dispatch_sign_exists = 0;
