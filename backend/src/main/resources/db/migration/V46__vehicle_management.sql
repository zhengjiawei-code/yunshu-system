-- V46: 运力管理（车型 / 车辆 / 使用范围 / 证件）
-- 1) 车型主数据；2) 使用范围自定义机构清单；3) 车辆证件文件；4) 车辆扩字段；5) 派送记录车辆档案ID；6) 按钮权限

CREATE TABLE `sys_vehicle_model` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `model_name` VARCHAR(20) NOT NULL COMMENT '车型名称',
  `length_m` DECIMAL(4,1) NOT NULL COMMENT '车长(米)',
  `dept_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '归属部门；NULL=全局车型',
  `usage_scope` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '使用范围：1全部/2本机构/3本机构及下级/4自定义',
  `sort_order` INT NOT NULL DEFAULT 0 COMMENT '排序',
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '状态：1启用/0停用',
  `remark` VARCHAR(500) DEFAULT NULL COMMENT '备注',
  `create_by` BIGINT UNSIGNED DEFAULT NULL COMMENT '创建人',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by` BIGINT UNSIGNED DEFAULT NULL COMMENT '最后修改人',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
  `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0正常/1删除',
  PRIMARY KEY (`id`),
  KEY `idx_dept_status` (`dept_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='车型主数据表';

CREATE TABLE `sys_vehicle_scope_dept` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `biz_type` VARCHAR(16) NOT NULL COMMENT '业务类型：VEHICLE/MODEL',
  `biz_id` BIGINT UNSIGNED NOT NULL COMMENT '车辆/车型ID',
  `dept_id` BIGINT UNSIGNED NOT NULL COMMENT '可用部门ID',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_biz_dept` (`biz_type`, `biz_id`, `dept_id`),
  KEY `idx_biz` (`biz_id`, `biz_type`),
  KEY `idx_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='车辆/车型使用范围自定义机构清单';

CREATE TABLE `sys_vehicle_file` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `doc_type` VARCHAR(32) NOT NULL COMMENT 'DRIVER_LICENSE/VEHICLE_LICENSE/TRANSPORT_PERMIT',
  `side` VARCHAR(8) DEFAULT NULL COMMENT 'FRONT/BACK；营运许可证为空',
  `original_name` VARCHAR(255) NOT NULL COMMENT '原始文件名',
  `relative_path` VARCHAR(500) NOT NULL COMMENT '相对存储路径',
  `content_type` VARCHAR(100) DEFAULT NULL COMMENT 'MIME',
  `file_size` BIGINT UNSIGNED NOT NULL COMMENT '文件字节数',
  `ocr_status` TINYINT UNSIGNED NOT NULL DEFAULT 3 COMMENT 'OCR状态：3=未配置',
  `ocr_number` VARCHAR(50) DEFAULT NULL COMMENT 'OCR预留：编号',
  `ocr_raw` TEXT NULL COMMENT 'OCR预留：原始结果',
  `ocr_time` DATETIME DEFAULT NULL COMMENT 'OCR预留：识别时间',
  `dept_id` BIGINT UNSIGNED NOT NULL COMMENT '上传人归属部门',
  `create_by` BIGINT UNSIGNED NOT NULL COMMENT '上传人',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上传时间',
  `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0正常/1删除',
  PRIMARY KEY (`id`),
  KEY `idx_doc_type` (`doc_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='车辆证件文件表';

ALTER TABLE `sys_vehicle`
  ADD COLUMN `vehicle_category` TINYINT UNSIGNED NOT NULL DEFAULT 2 COMMENT '车辆类型：1提货车/2干线车/3送货车' AFTER `vehicle_volume`,
  ADD COLUMN `model_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '车型ID；历史车可空' AFTER `vehicle_category`,
  ADD COLUMN `energy_type` TINYINT UNSIGNED DEFAULT NULL COMMENT '能源类型：1燃油/2新能源；历史可空' AFTER `model_id`,
  ADD COLUMN `fleet_ownership` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '车队归属：1自有车/2外调车' AFTER `energy_type`,
  ADD COLUMN `usage_scope` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '使用范围：1全部/2本机构/3本机构及下级/4自定义' AFTER `fleet_ownership`,
  ADD COLUMN `remark` VARCHAR(500) DEFAULT NULL COMMENT '备注' AFTER `usage_scope`,
  ADD COLUMN `driver_license_front_file_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '驾驶证正面文件ID' AFTER `remark`,
  ADD COLUMN `driver_license_back_file_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '驾驶证反面文件ID' AFTER `driver_license_front_file_id`,
  ADD COLUMN `driver_license_no` VARCHAR(30) DEFAULT NULL COMMENT '驾驶证号（手填）' AFTER `driver_license_back_file_id`,
  ADD COLUMN `driver_license_ocr_status` TINYINT UNSIGNED NOT NULL DEFAULT 3 COMMENT '驾驶证OCR状态：3未配置' AFTER `driver_license_no`,
  ADD COLUMN `vehicle_license_front_file_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '行驶证正面文件ID' AFTER `driver_license_ocr_status`,
  ADD COLUMN `vehicle_license_back_file_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '行驶证反面文件ID' AFTER `vehicle_license_front_file_id`,
  ADD COLUMN `vehicle_license_no` VARCHAR(30) DEFAULT NULL COMMENT 'VIN（手填）' AFTER `vehicle_license_back_file_id`,
  ADD COLUMN `vehicle_license_ocr_status` TINYINT UNSIGNED NOT NULL DEFAULT 3 COMMENT '行驶证OCR状态：3未配置' AFTER `vehicle_license_no`,
  ADD COLUMN `transport_permit_file_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '营运许可证文件ID' AFTER `vehicle_license_ocr_status`,
  ADD COLUMN `transport_permit_no` VARCHAR(50) DEFAULT NULL COMMENT '营运许可证号（手填）' AFTER `transport_permit_file_id`,
  ADD COLUMN `transport_permit_ocr_status` TINYINT UNSIGNED NOT NULL DEFAULT 3 COMMENT '营运许可证OCR状态：3未配置' AFTER `transport_permit_no`,
  ADD KEY `idx_model_id` (`model_id`);

ALTER TABLE `biz_dispatch`
  ADD COLUMN `vehicle_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '车辆档案ID；手填车牌时为空' AFTER `vehicle_no`;

-- 按钮权限：按 perms 幂等插入，不改角色授权
INSERT INTO `sys_menu` (`parent_id`, `menu_name`, `menu_type`, `perms`, `terminal_type`, `sort_order`, `visible`, `status`, `keep_alive`, `affix`, `deleted`)
SELECT 1902, '新增车辆', 3, 'capacity:vehicle:add', 'PC', 1, 1, 1, 1, 0, 0
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `perms` = 'capacity:vehicle:add' AND `deleted` = 0)
  AND EXISTS (SELECT 1 FROM `sys_menu` WHERE `id` = 1902 AND `deleted` = 0);

INSERT INTO `sys_menu` (`parent_id`, `menu_name`, `menu_type`, `perms`, `terminal_type`, `sort_order`, `visible`, `status`, `keep_alive`, `affix`, `deleted`)
SELECT 1902, '编辑车辆', 3, 'capacity:vehicle:edit', 'PC', 2, 1, 1, 1, 0, 0
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `perms` = 'capacity:vehicle:edit' AND `deleted` = 0)
  AND EXISTS (SELECT 1 FROM `sys_menu` WHERE `id` = 1902 AND `deleted` = 0);

INSERT INTO `sys_menu` (`parent_id`, `menu_name`, `menu_type`, `perms`, `terminal_type`, `sort_order`, `visible`, `status`, `keep_alive`, `affix`, `deleted`)
SELECT 1902, '删除车辆', 3, 'capacity:vehicle:remove', 'PC', 3, 1, 1, 1, 0, 0
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `perms` = 'capacity:vehicle:remove' AND `deleted` = 0)
  AND EXISTS (SELECT 1 FROM `sys_menu` WHERE `id` = 1902 AND `deleted` = 0);

INSERT INTO `sys_menu` (`parent_id`, `menu_name`, `menu_type`, `perms`, `terminal_type`, `sort_order`, `visible`, `status`, `keep_alive`, `affix`, `deleted`)
SELECT 1903, '新增车型', 3, 'capacity:vehicle_model:add', 'PC', 1, 1, 1, 1, 0, 0
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `perms` = 'capacity:vehicle_model:add' AND `deleted` = 0)
  AND EXISTS (SELECT 1 FROM `sys_menu` WHERE `id` = 1903 AND `deleted` = 0);

INSERT INTO `sys_menu` (`parent_id`, `menu_name`, `menu_type`, `perms`, `terminal_type`, `sort_order`, `visible`, `status`, `keep_alive`, `affix`, `deleted`)
SELECT 1903, '编辑车型', 3, 'capacity:vehicle_model:edit', 'PC', 2, 1, 1, 1, 0, 0
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `perms` = 'capacity:vehicle_model:edit' AND `deleted` = 0)
  AND EXISTS (SELECT 1 FROM `sys_menu` WHERE `id` = 1903 AND `deleted` = 0);

INSERT INTO `sys_menu` (`parent_id`, `menu_name`, `menu_type`, `perms`, `terminal_type`, `sort_order`, `visible`, `status`, `keep_alive`, `affix`, `deleted`)
SELECT 1903, '删除车型', 3, 'capacity:vehicle_model:remove', 'PC', 3, 1, 1, 1, 0, 0
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `perms` = 'capacity:vehicle_model:remove' AND `deleted` = 0)
  AND EXISTS (SELECT 1 FROM `sys_menu` WHERE `id` = 1903 AND `deleted` = 0);
