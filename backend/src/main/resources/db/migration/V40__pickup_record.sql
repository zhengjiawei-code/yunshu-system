-- ============================================================================
-- 提货管理·客户提货（待审稿，未执行）
-- 参考：luohuo-system backend/database/migrate_pickup_module.sql
-- 变更内容：
--   1) 新建提货操作追溯表 biz_pickup_record
--   2) 新增按钮权限：确认提货、自提改送货（父级 1501 客户提货）
-- 说明：
--   - 归属机构统一使用 dept_id，参与数据权限过滤；create_by/update_by 自动填充
--   - 字符集与全库一致：utf8mb4 / utf8mb4_0900_ai_ci
--   - 执行方式：经家伟确认后，由后端启动触发 Flyway 执行，禁止手工连库
--   - 回滚脚本：V40__pickup_record_rollback.sql
-- 风险：
--   - 仅新增表与 2 条按钮菜单，不修改既有业务表结构，不改动既有菜单数据
-- ============================================================================
SET NAMES utf8mb4;

-- ----------------------------------------------------------------------------
-- 1) 提货操作追溯表
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `biz_pickup_record` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `waybill_ids`     TEXT            NOT NULL                COMMENT '关联运单ID列表（逗号分隔）',
  `receiver_name`   VARCHAR(32)     NOT NULL                COMMENT '收货人姓名（冗余快照）',
  `receiver_phone`  VARCHAR(20)     DEFAULT NULL            COMMENT '收货人电话（冗余快照）',
  `pickup_name`     VARCHAR(32)     NOT NULL                COMMENT '提货人姓名',
  `pickup_id_card`  VARCHAR(32)     DEFAULT NULL            COMMENT '提货人身份证号',
  `pickup_remark`   VARCHAR(500)    DEFAULT NULL            COMMENT '提货备注',
  `pickup_time`     DATETIME        NOT NULL                COMMENT '提货时间',
  `operator_id`     BIGINT          DEFAULT NULL            COMMENT '操作人ID',
  `operator_name`   VARCHAR(32)     DEFAULT NULL            COMMENT '操作人姓名快照',
  `dept_id`         BIGINT          NOT NULL                COMMENT '归属机构（数据权限过滤字段）',
  `create_by`       BIGINT          DEFAULT NULL            COMMENT '创建人ID',
  `update_by`       BIGINT          DEFAULT NULL            COMMENT '更新人ID',
  `deleted`         TINYINT         NOT NULL DEFAULT 0      COMMENT '是否删除：0=否 1=是',
  `create_time`     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`     DATETIME        DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_receiver` (`receiver_name`, `receiver_phone`),
  KEY `idx_dept_time` (`dept_id`, `pickup_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='提货操作追溯表（客户提货）';

-- ----------------------------------------------------------------------------
-- 2) 按钮权限（父级 1501 客户提货）
--    按 perms 判重插入，不写死 ID；已存在则跳过
-- ----------------------------------------------------------------------------
SET @pickup_confirm_exists = (
  SELECT COUNT(*) FROM `sys_menu`
  WHERE `perms` = 'pickup:customer:confirm' AND `deleted` = 0
);
INSERT INTO `sys_menu`
  (`parent_id`, `menu_name`, `menu_type`, `route_path`, `component`, `redirect`,
   `perms`, `icon`, `terminal_type`, `sort_order`, `visible`, `status`, `keep_alive`, `affix`, `remark`)
SELECT 1501, '确认提货', 3, NULL, NULL, NULL, 'pickup:customer:confirm', NULL, 'PC', 10, 1, 1, 0, 0,
       '按钮权限：客户提货-确认提货'
FROM DUAL
WHERE @pickup_confirm_exists = 0;

SET @pickup_to_dispatch_exists = (
  SELECT COUNT(*) FROM `sys_menu`
  WHERE `perms` = 'pickup:customer:to-dispatch' AND `deleted` = 0
);
INSERT INTO `sys_menu`
  (`parent_id`, `menu_name`, `menu_type`, `route_path`, `component`, `redirect`,
   `perms`, `icon`, `terminal_type`, `sort_order`, `visible`, `status`, `keep_alive`, `affix`, `remark`)
SELECT 1501, '自提改送货', 3, NULL, NULL, NULL, 'pickup:customer:to-dispatch', NULL, 'PC', 20, 1, 1, 0, 0,
       '按钮权限：客户提货-自提改送货'
FROM DUAL
WHERE @pickup_to_dispatch_exists = 0;
