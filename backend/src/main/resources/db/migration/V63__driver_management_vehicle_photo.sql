SET NAMES utf8mb4;

-- V63：司机管理模块 + 车辆三图（车头/车尾/整车）
-- 约定：
--   1) 司机复用 V32 已建的 sys_driver（运输管理车次选择在用），只做扩字段，不新建司机表；
--   2) 司机「指定机构」使用范围复用 sys_vehicle_scope_dept（biz_type 新增取值 DRIVER），不新建范围表；
--   3) 证件/照片文件继续复用 sys_vehicle_file + /api/v1/capacity/vehicle-files，
--      doc_type 新增 DRIVER_ID_CARD（身份证）、VEHICLE_PHOTO（车头/车尾/整车）；
--   4) 车辆驾驶证相关列按假删规范处理：不物理删列、不改历史数据，仅停止读写（见脚本末尾说明）。

-- ============================================================================
-- 1. 司机档案扩字段
-- ============================================================================
ALTER TABLE `sys_driver`
  ADD COLUMN `usage_scope` TINYINT UNSIGNED NOT NULL DEFAULT 3
    COMMENT '使用范围：1全部机构/2本机构/3本机构及下级/4指定机构' AFTER `license_no`,
  ADD COLUMN `id_card_no` VARCHAR(18) NULL DEFAULT NULL COMMENT '身份证号（非必填）' AFTER `usage_scope`,
  ADD COLUMN `license_expiry_date` DATE NULL DEFAULT NULL COMMENT '驾驶证有效期至' AFTER `id_card_no`,
  ADD COLUMN `vehicle_class` VARCHAR(8) NULL DEFAULT NULL
    COMMENT '准驾车型：A1/A2/B1/B2/C1' AFTER `license_expiry_date`,
  ADD COLUMN `id_card_front_file_id` BIGINT UNSIGNED NULL DEFAULT NULL
    COMMENT '身份证正面文件ID（sys_vehicle_file.id）' AFTER `vehicle_class`,
  ADD COLUMN `id_card_back_file_id` BIGINT UNSIGNED NULL DEFAULT NULL
    COMMENT '身份证反面文件ID（sys_vehicle_file.id）' AFTER `id_card_front_file_id`,
  ADD COLUMN `license_front_file_id` BIGINT UNSIGNED NULL DEFAULT NULL
    COMMENT '驾驶证正面文件ID（sys_vehicle_file.id）' AFTER `id_card_back_file_id`,
  ADD COLUMN `license_back_file_id` BIGINT UNSIGNED NULL DEFAULT NULL
    COMMENT '驾驶证反面文件ID（sys_vehicle_file.id）' AFTER `license_front_file_id`,
  ADD KEY `idx_vehicle_class` (`vehicle_class`);

-- ============================================================================
-- 2. 车辆三图（车头 / 车尾 / 整车），图片文件登记在 sys_vehicle_file
-- ============================================================================
ALTER TABLE `sys_vehicle`
  ADD COLUMN `front_photo_file_id` BIGINT UNSIGNED NULL DEFAULT NULL
    COMMENT '车头照片文件ID（sys_vehicle_file.id，doc_type=VEHICLE_PHOTO/side=FRONT）' AFTER `transport_permit_ocr_status`,
  ADD COLUMN `rear_photo_file_id` BIGINT UNSIGNED NULL DEFAULT NULL
    COMMENT '车尾照片文件ID（doc_type=VEHICLE_PHOTO/side=BACK）' AFTER `front_photo_file_id`,
  ADD COLUMN `whole_photo_file_id` BIGINT UNSIGNED NULL DEFAULT NULL
    COMMENT '整车照片文件ID（doc_type=VEHICLE_PHOTO/side=FULL）' AFTER `rear_photo_file_id`;

-- ============================================================================
-- 3. 司机管理按钮权限（父级 1901 司机管理；页面菜单 1901 已在 V2 种子中存在）
--    只插 sys_menu，不自动写 sys_role_menu，由管理员按职责授权。
-- ============================================================================
INSERT INTO `sys_menu`
  (`id`,`parent_id`,`menu_name`,`menu_type`,`route_path`,`component`,`redirect`,`perms`,`icon`,
   `terminal_type`,`sort_order`,`visible`,`status`,`keep_alive`,`affix`,`remark`)
VALUES
  (3630,1901,'新增司机',3,NULL,NULL,NULL,'capacity:driver:add',NULL,'PC',10,1,1,0,0,'按钮权限：司机管理-新增'),
  (3631,1901,'编辑司机',3,NULL,NULL,NULL,'capacity:driver:edit',NULL,'PC',20,1,1,0,0,'按钮权限：司机管理-编辑'),
  (3632,1901,'启停司机',3,NULL,NULL,NULL,'capacity:driver:toggle',NULL,'PC',30,1,1,0,0,'按钮权限：司机管理-启用/停用'),
  (3633,1901,'删除司机',3,NULL,NULL,NULL,'capacity:driver:remove',NULL,'PC',40,1,1,0,0,'按钮权限：司机管理-删除')
ON DUPLICATE KEY UPDATE
  `parent_id`=VALUES(`parent_id`),`menu_name`=VALUES(`menu_name`),`menu_type`=VALUES(`menu_type`),
  `perms`=VALUES(`perms`),`sort_order`=VALUES(`sort_order`),`status`=VALUES(`status`),
  `remark`=VALUES(`remark`),`deleted`=0;

-- ============================================================================
-- 4. 车辆驾驶证相关列（假删，不物理删除）
--    sys_vehicle 的以下列自 V63 起停止读写，仅保留历史数据，便于随时回滚或追溯：
--      driver_license_front_file_id / driver_license_back_file_id /
--      driver_license_no / driver_license_ocr_status
--    sys_vehicle_file 中 doc_type=DRIVER_LICENSE 的历史文件同样保留，不清理。
-- ============================================================================

-- ============================================================================
-- 回滚（手工执行，按需选择）
--   DELETE FROM `sys_menu` WHERE `id` BETWEEN 3630 AND 3633;
--   DELETE FROM `sys_role_menu` WHERE `menu_id` BETWEEN 3630 AND 3633;
--   ALTER TABLE `sys_vehicle`
--     DROP INDEX `idx_vehicle_class`,
--     DROP COLUMN `front_photo_file_id`,
--     DROP COLUMN `rear_photo_file_id`,
--     DROP COLUMN `whole_photo_file_id`;
--   ALTER TABLE `sys_driver`
--     DROP INDEX `idx_vehicle_class`,
--     DROP COLUMN `usage_scope`, DROP COLUMN `id_card_no`,
--     DROP COLUMN `license_expiry_date`, DROP COLUMN `vehicle_class`,
--     DROP COLUMN `id_card_front_file_id`, DROP COLUMN `id_card_back_file_id`,
--     DROP COLUMN `license_front_file_id`, DROP COLUMN `license_back_file_id`;
--   DELETE FROM `sys_vehicle_scope_dept` WHERE `biz_type` = 'DRIVER';
-- ============================================================================
