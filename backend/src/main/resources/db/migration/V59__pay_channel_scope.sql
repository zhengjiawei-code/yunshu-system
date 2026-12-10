-- 收支方式「使用范围」：补齐主表范围字段与指定机构明细表
-- 背景：该能力代码已于 2026-12-08 接入，但当时仅在本地开发库手工执行 DDL，未落成迁移，导致新环境缺列缺表。
-- 口径：四档编码 1全部机构 2本机构 3本机构及下级 4指定机构；存量数据迁移为「全部机构」保持原有可见性。

ALTER TABLE `sys_pay_channel`
  ADD COLUMN `scope_type` TINYINT UNSIGNED NOT NULL DEFAULT 3
    COMMENT '使用范围：1全部机构 2本机构 3本机构及下级 4指定机构' AFTER `dept_id`,
  ADD KEY `idx_scope_type` (`scope_type`);

CREATE TABLE `sys_pay_channel_scope` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `channel_id` BIGINT UNSIGNED NOT NULL COMMENT '收支方式ID',
  `dept_id` BIGINT UNSIGNED NOT NULL COMMENT '适用机构ID',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_channel_dept` (`channel_id`, `dept_id`),
  KEY `idx_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='收支方式指定机构范围（scope_type=4 时生效）';

UPDATE `sys_pay_channel` SET `scope_type` = 1 WHERE `deleted` = 0;
