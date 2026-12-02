SET NAMES utf8mb4;

-- 签收管理 V55：运单签收冗余字段 + 取消签收申请 + 按钮权限
-- 参考 luohuo：backend/app/models/signature.py、backend/app/crud/signature.py
-- 结构差异：luohuo 用 org_id，yunshu 统一用 dept_id；逻辑删除列统一为 deleted。

-- ============================================================================
-- 1. 运单签收冗余字段（三套签收路径统一回写，列表免三表 join）
-- ============================================================================
ALTER TABLE `biz_waybill`
  ADD COLUMN `sign_name` VARCHAR(32) NULL COMMENT '签收人（提货/派送/外转签收统一回写）' AFTER `wait_notice`,
  ADD COLUMN `sign_time` DATETIME NULL COMMENT '签收时间（提货/派送/外转签收统一回写）' AFTER `sign_name`,
  ADD COLUMN `sign_before_status` SMALLINT NULL COMMENT '签收前状态：100到站待提 / 110到站待送 / 120到站待转' AFTER `sign_time`;

-- ============================================================================
-- 2. 取消签收申请
-- ============================================================================
CREATE TABLE IF NOT EXISTS `biz_sign_cancel_apply` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `apply_no` VARCHAR(32) NOT NULL COMMENT '申请单号：SQ + yyyyMMdd + 3位流水',
  `waybill_id` BIGINT UNSIGNED NOT NULL COMMENT '运单ID（biz_waybill.id）',
  `waybill_no` VARCHAR(32) NOT NULL COMMENT '运单号快照',
  `before_status` SMALLINT NULL COMMENT '签收前状态：100/110/120；异常历史数据可为空',
  `apply_reason` VARCHAR(500) NOT NULL COMMENT '取消签收原因',
  `apply_user_id` BIGINT UNSIGNED NULL COMMENT '申请人用户ID',
  `apply_user_name` VARCHAR(64) NULL COMMENT '申请人姓名快照',
  `apply_time` DATETIME NOT NULL COMMENT '申请时间',
  `approve_status` TINYINT NOT NULL DEFAULT 0 COMMENT '审批状态：0取消审批中 1已通过 2已驳回 3已撤销',
  `approve_user_id` BIGINT UNSIGNED NULL COMMENT '审批人用户ID',
  `approve_user_name` VARCHAR(64) NULL COMMENT '审批人姓名快照',
  `approve_time` DATETIME NULL COMMENT '审批/撤销时间',
  `approve_remark` VARCHAR(500) NULL COMMENT '审批意见',
  `approve_tip` VARCHAR(255) NULL COMMENT '系统提示：回滚异常时提示人工核实',
  `dept_id` BIGINT UNSIGNED NOT NULL COMMENT '归属机构（数据权限列）',
  `create_by` BIGINT UNSIGNED NULL COMMENT '创建人',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by` BIGINT UNSIGNED NULL COMMENT '最后修改人',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
  `deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0否 1是',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_apply_no` (`apply_no`),
  KEY `idx_waybill` (`waybill_id`,`deleted`,`approve_status`),
  KEY `idx_approve_status` (`approve_status`,`deleted`),
  KEY `idx_apply_time` (`apply_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='取消签收申请：已签收运单申请回滚到签收前状态，审批通过后回滚';

-- ============================================================================
-- 3. 取消申请取号表（避免并发重号；不参与数据权限）
-- ============================================================================
CREATE TABLE IF NOT EXISTS `biz_sign_apply_no_seq` (
  `seq_date` VARCHAR(8) NOT NULL COMMENT '日期 yyyyMMdd',
  `current_val` INT NOT NULL DEFAULT 0 COMMENT '当天已用最大流水号',
  PRIMARY KEY (`seq_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='取消签收申请单号序列（按天）';

-- ============================================================================
-- 4. 按钮权限（只插 sys_menu，不自动写 sys_role_menu，由管理员授权）
-- ============================================================================
INSERT INTO `sys_menu`
  (`id`,`parent_id`,`menu_name`,`menu_type`,`route_path`,`component`,`redirect`,`perms`,`icon`,
   `terminal_type`,`sort_order`,`visible`,`status`,`keep_alive`,`affix`,`remark`)
VALUES
  (3620,1801,'签收运单',3,NULL,NULL,NULL,'sign:waybill:sign',NULL,'PC,APP',10,1,1,0,0,'按钮权限：运单签收-确认签收'),
  (3621,1801,'申请取消签收',3,NULL,NULL,NULL,'sign:waybill:cancel-apply',NULL,'PC,APP',20,1,1,0,0,'按钮权限：运单签收-申请取消签收'),
  (3622,1801,'导出运单签收',3,NULL,NULL,NULL,'sign:waybill:export',NULL,'PC,APP',30,1,1,0,0,'按钮权限：运单签收-导出'),
  (3623,2403,'审批取消签收',3,NULL,NULL,NULL,'audit:cancel-sign:approve',NULL,'PC',10,1,1,0,0,'按钮权限：取消签收审批-通过/驳回'),
  (3624,2403,'撤销取消申请',3,NULL,NULL,NULL,'audit:cancel-sign:revoke',NULL,'PC',20,1,1,0,0,'按钮权限：取消签收审批-撤销待审批申请'),
  (3625,2403,'导出取消签收审批',3,NULL,NULL,NULL,'audit:cancel-sign:export',NULL,'PC',30,1,1,0,0,'按钮权限：取消签收审批-导出')
ON DUPLICATE KEY UPDATE
  `parent_id`=VALUES(`parent_id`),`menu_name`=VALUES(`menu_name`),`menu_type`=VALUES(`menu_type`),
  `perms`=VALUES(`perms`),`sort_order`=VALUES(`sort_order`),`status`=VALUES(`status`),
  `remark`=VALUES(`remark`),`deleted`=0;
