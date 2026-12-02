-- ============================================================================
-- V48 · 开单打印（C-Lodop）待审稿，未执行
-- 设计：2026-12-02/waybill-print/outputs/waybill-print-design-v1.4.md
-- 内容：
--   1) 全局打印配置 sys_print_config（单行）
--   2) 打印模版 sys_print_template（GLOBAL / PERSONAL）
--   3) 按电脑保存的打印机绑定 sys_print_machine_config
--   4) 补打留痕 sys_print_reprint_log
--   5) 菜单/按钮权限种子 + 角色授权回填
-- 说明：
--   - 只新增表与种子，不 ALTER 任何存量业务表
--   - 执行方式：经家伟确认并备份后，由后端启动触发 Flyway
--   - 回滚脚本见 design 同目录 waybill-print-ddl-checklist-v1.0.md
-- ============================================================================
SET NAMES utf8mb4;

-- ----------------------------------------------------------------------------
-- 1) 全局打印配置（单行，id=1）
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_print_config` (
  `id`                 BIGINT UNSIGNED NOT NULL COMMENT '固定 1',
  `label_width_mm`     INT             NOT NULL DEFAULT 70  COMMENT '标签宽 mm',
  `label_height_mm`    INT             NOT NULL DEFAULT 90  COMMENT '标签高 mm',
  `label_orientation`  VARCHAR(16)     NOT NULL DEFAULT 'PORTRAIT' COMMENT 'PORTRAIT/LANDSCAPE',
  `label_max_copies`   INT             NOT NULL DEFAULT 50  COMMENT '单票标签最大张数',
  `company_name`       VARCHAR(128)    DEFAULT NULL         COMMENT '标签公司名',
  `hotline`            VARCHAR(64)     DEFAULT NULL         COMMENT '服务热线',
  `logo_url`           VARCHAR(512)    DEFAULT NULL         COMMENT 'Logo 地址',
  `manifest_paper`     VARCHAR(32)     NOT NULL DEFAULT 'A4' COMMENT '清单纸张',
  `manifest_orientation` VARCHAR(16)   NOT NULL DEFAULT 'PORTRAIT' COMMENT '清单方向',
  `update_by`          BIGINT          DEFAULT NULL,
  `create_time`        DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`        DATETIME        DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='开单打印全局配置';

INSERT INTO `sys_print_config`
  (`id`, `label_width_mm`, `label_height_mm`, `label_orientation`, `label_max_copies`,
   `company_name`, `hotline`, `manifest_paper`, `manifest_orientation`)
VALUES (1, 70, 90, 'PORTRAIT', 50, '君达集配', '4006065656', 'A4', 'PORTRAIT')
ON DUPLICATE KEY UPDATE `id` = VALUES(`id`);

-- ----------------------------------------------------------------------------
-- 2) 打印模版（全局 / 个人）
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_print_template` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `scope`          VARCHAR(16)     NOT NULL COMMENT 'GLOBAL/PERSONAL',
  `owner_user_id`  BIGINT          DEFAULT NULL COMMENT 'PERSONAL 时为用户ID；GLOBAL 为 NULL',
  `name`           VARCHAR(64)     NOT NULL COMMENT '模版名称',
  `paper_width_mm` INT             NOT NULL DEFAULT 80 COMMENT '小票纸宽 mm',
  `title`          VARCHAR(128)    DEFAULT NULL COMMENT '小票标题',
  `show_json`      TEXT            DEFAULT NULL COMMENT '字段显隐 JSON',
  `footer_show`    TINYINT         NOT NULL DEFAULT 1 COMMENT '底部说明是否显示',
  `footer_text`    VARCHAR(1000)   DEFAULT NULL COMMENT '底部说明多行文案',
  `is_default`     TINYINT         NOT NULL DEFAULT 0 COMMENT '是否当前范围默认',
  `status`         TINYINT         NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  `remark`         VARCHAR(500)    DEFAULT NULL,
  `create_by`      BIGINT          DEFAULT NULL,
  `create_time`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_by`      BIGINT          DEFAULT NULL,
  `update_time`    DATETIME        DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
  `deleted`        TINYINT         NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_scope_owner` (`scope`, `owner_user_id`, `deleted`),
  KEY `idx_default` (`scope`, `owner_user_id`, `is_default`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='开单打印小票模版';

INSERT INTO `sys_print_template`
  (`id`, `scope`, `owner_user_id`, `name`, `paper_width_mm`, `title`, `show_json`,
   `footer_show`, `footer_text`, `is_default`, `status`, `remark`)
VALUES
  (1, 'GLOBAL', NULL, '默认客户联', 80, '君达集配客户联',
   '{"relatedNo":true,"dest":true,"sender":true,"receiver":true,"goods":true,"quantity":true,"weight":true,"volume":true,"freightFee":true,"deliveryFee":true,"totalFee":true,"payMethod":true,"codAmount":true,"collectTotal":true,"waitNotice":true,"receiptCount":true,"remark":true,"qrCode":true,"signature":true,"showTitle":true,"showHotline":true,"showLogo":false,"showFooter":true}',
   1, '感谢您对君达集配的认可。\n无包装货物，保丢不保损。本次托运未声明货物价值货物毁损灭失，双方约定按本次运费的3倍赔偿，最高不超过3000元',
   1, 1, 'V48 全局默认模版'),
  (2, 'GLOBAL', NULL, '简约客户联', 80, '君达集配客户联',
   '{"relatedNo":true,"dest":true,"sender":true,"receiver":true,"goods":true,"quantity":true,"weight":true,"volume":true,"freightFee":false,"deliveryFee":false,"totalFee":false,"payMethod":false,"codAmount":false,"collectTotal":false,"waitNotice":true,"receiptCount":true,"remark":true,"qrCode":true,"signature":true,"showTitle":true,"showHotline":true,"showLogo":false,"showFooter":true}',
   1, '感谢您对君达集配的认可。\n无包装货物，保丢不保损。',
   0, 1, 'V48 全局简约模版')
ON DUPLICATE KEY UPDATE `id` = VALUES(`id`);

-- ----------------------------------------------------------------------------
-- 3) 按电脑保存的打印机绑定（机器识别后端自动）
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_print_machine_config` (
  `id`                  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `machine_key`         CHAR(36)        NOT NULL COMMENT '机器唯一标识 UUID，HttpOnly cookie 保存',
  `machine_fingerprint` CHAR(64)        DEFAULT NULL COMMENT '软指纹 SHA-256',
  `machine_code`        VARCHAR(64)     DEFAULT NULL COMMENT 'IT 编号，选填，全局唯一',
  `machine_name`        VARCHAR(64)     DEFAULT NULL COMMENT '运维可读名，不展示',
  `label_printer`       VARCHAR(128)    DEFAULT NULL,
  `receipt_printer`     VARCHAR(128)    DEFAULT NULL,
  `manifest_printer`    VARCHAR(128)    DEFAULT NULL,
  `lodop_version`       VARCHAR(32)     DEFAULT NULL,
  `first_seen_time`     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `last_seen_time`      DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_by`           BIGINT          DEFAULT NULL,
  `create_time`         DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`         DATETIME        DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
  `deleted`             TINYINT         NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_machine_key` (`machine_key`),
  UNIQUE KEY `uk_machine_code` (`machine_code`),
  KEY `idx_fingerprint` (`machine_fingerprint`),
  KEY `idx_last_seen` (`last_seen_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='按电脑保存的打印机绑定';

-- ----------------------------------------------------------------------------
-- 4) 补打留痕
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_print_reprint_log` (
  `id`               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `batch_no`         VARCHAR(32)     NOT NULL,
  `waybill_id`       BIGINT          NOT NULL,
  `waybill_no`       VARCHAR(32)     NOT NULL,
  `type`             VARCHAR(16)     NOT NULL COMMENT 'LABEL/RECEIPT',
  `template_id`      BIGINT          DEFAULT NULL,
  `template_name`    VARCHAR(64)     DEFAULT NULL,
  `printer`          VARCHAR(128)    DEFAULT NULL,
  `copies`           INT             NOT NULL DEFAULT 1,
  `status`           VARCHAR(16)     NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/SUCCESS/FAIL',
  `fail_reason`      VARCHAR(255)    DEFAULT NULL,
  `operator_id`      BIGINT          DEFAULT NULL,
  `operator_name`    VARCHAR(32)     DEFAULT NULL,
  `machine_key`      CHAR(36)        DEFAULT NULL,
  `retry_from_batch` VARCHAR(32)     DEFAULT NULL,
  `create_time`      DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`      DATETIME        DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_batch` (`batch_no`),
  KEY `idx_waybill` (`waybill_id`),
  KEY `idx_operator_time` (`operator_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='补打留痕，一票一类型一行';

-- ----------------------------------------------------------------------------
-- 5) 菜单 / 按钮权限
-- ----------------------------------------------------------------------------
INSERT INTO `sys_menu`
  (`id`,`parent_id`,`menu_name`,`menu_type`,`route_path`,`component`,`redirect`,`perms`,`icon`,
   `terminal_type`,`sort_order`,`visible`,`status`,`keep_alive`,`affix`,`remark`)
VALUES
  (1110,1001,'打印机设置',2,'/print/setting','print/setting/index',NULL,NULL,'Printer',
   'PC',85,1,1,1,0,'个人级：打印机选择 + 个人小票模版（不展示机器信息）'),
  (3427,1110,'打印机设置查看',3,NULL,NULL,NULL,'print:setting:view',NULL,
   'PC',10,1,1,0,0,'按钮权限：打印机设置页查看'),
  (3428,1110,'打印机设置编辑',3,NULL,NULL,NULL,'print:setting:edit',NULL,
   'PC',20,1,1,0,0,'按钮权限：保存打印机/个人模版'),
  (3429,1110,'代配他人模版',3,NULL,NULL,NULL,'print:setting:manage-others',NULL,
   'PC',30,1,1,0,0,'按钮权限：管理员按用户查看/代配个人模版'),
  (3430,1108,'打印配置查看',3,NULL,NULL,NULL,'system:config:print:view',NULL,
   'PC',50,1,1,0,0,'按钮权限：系统配置-打印配置查看'),
  (3431,1108,'打印配置编辑',3,NULL,NULL,NULL,'system:config:print:edit',NULL,
   'PC',60,1,1,0,0,'按钮权限：系统配置-打印配置保存'),
  (3432,1204,'补打标签',3,NULL,NULL,NULL,'operation:waybill:reprint-label',NULL,
   'PC',90,1,1,0,0,'按钮权限：运单管理-补打标签'),
  (3433,1204,'补打小票',3,NULL,NULL,NULL,'operation:waybill:reprint-receipt',NULL,
   'PC',100,1,1,0,0,'按钮权限：运单管理-补打小票')
ON DUPLICATE KEY UPDATE
  `parent_id`=VALUES(`parent_id`),`menu_name`=VALUES(`menu_name`),`menu_type`=VALUES(`menu_type`),
  `route_path`=VALUES(`route_path`),`component`=VALUES(`component`),`perms`=VALUES(`perms`),
  `icon`=VALUES(`icon`),`sort_order`=VALUES(`sort_order`),`visible`=VALUES(`visible`),
  `status`=VALUES(`status`),`remark`=VALUES(`remark`),`deleted`=0;

-- 已拥有「开单揽收(1202)」的角色，默认授予打印机设置查看/编辑 + 补打按钮
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT rm.`role_id`, x.`menu_id`
FROM `sys_role_menu` rm
CROSS JOIN (
  SELECT 1110 AS `menu_id` UNION ALL SELECT 3427 UNION ALL SELECT 3428
  UNION ALL SELECT 3432 UNION ALL SELECT 3433
) x
WHERE rm.`menu_id` = 1202;

-- 已拥有「系统配置(1108)」的角色，授予打印配置查看/编辑
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT rm.`role_id`, x.`menu_id`
FROM `sys_role_menu` rm
CROSS JOIN (
  SELECT 3430 AS `menu_id` UNION ALL SELECT 3431
) x
WHERE rm.`menu_id` = 1108;
