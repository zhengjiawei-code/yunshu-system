-- ============================================================================
-- V43 · 运单所属分公司字段 + 公司级重泡比
-- 对应方案：2026-12-01/volume-ratio-maintenance/outputs/volume-ratio-maintenance-design-v3.0.md
-- 内容：① biz_waybill 加 company_dept_id / company_name 与索引 ② 回填历史运单分公司
--       ③ 新建 sys_company_volume_ratio ④ 公司值初始化继承原平台值 ⑤ 按钮权限 3415/3416
-- 说明：显式 ID + ON DUPLICATE KEY UPDATE，可重复执行；回填只更新 company_dept_id 为空的行
-- 回滚：见文件末尾注释
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1) 运单表新增所属分公司字段（id + 名称快照）
-- ---------------------------------------------------------------------------
ALTER TABLE `biz_waybill`
  ADD COLUMN `company_dept_id` BIGINT UNSIGNED NULL DEFAULT NULL
    COMMENT '所属分公司ID：开单时取始发网点(dept_id)上溯最近的 sys_dept.dept_type=2；上溯到总部为1；解析失败为NULL'
    AFTER `dept_name`,
  ADD COLUMN `company_name` VARCHAR(50) NOT NULL DEFAULT ''
    COMMENT '所属分公司名称快照：开单时写入，公司改名不回溯'
    AFTER `company_dept_id`,
  ALGORITHM=INSTANT;

ALTER TABLE `biz_waybill`
  ADD KEY `idx_company_dept` (`company_dept_id`),
  ALGORITHM=INPLACE, LOCK=NONE;

-- ---------------------------------------------------------------------------
-- 2) 回填历史运单分公司：沿 sys_dept 上溯最近 dept_type in (1,2)
--    用临时表规避 MySQL 同表更新限制；口径与 UserOrgService.companyOfDept 一致
-- ---------------------------------------------------------------------------
DROP TEMPORARY TABLE IF EXISTS `tmp_wb_company`;
CREATE TEMPORARY TABLE `tmp_wb_company` (
  `waybill_id` BIGINT UNSIGNED NOT NULL,
  `company_dept_id` BIGINT UNSIGNED NOT NULL,
  PRIMARY KEY (`waybill_id`)
) ENGINE=InnoDB;

INSERT INTO `tmp_wb_company` (`waybill_id`, `company_dept_id`)
WITH RECURSIVE `up` AS (
  SELECT w.id AS waybill_id, d.id AS dept_id, d.parent_id, d.dept_type, 0 AS lvl
  FROM `biz_waybill` w
  JOIN `sys_dept` d ON d.id = w.dept_id
  WHERE w.deleted = 0
  UNION ALL
  SELECT up.waybill_id, p.id, p.parent_id, p.dept_type, up.lvl + 1
  FROM `up`
  JOIN `sys_dept` p ON p.id = up.parent_id
  WHERE up.dept_type NOT IN (1, 2) AND up.parent_id <> 0 AND up.lvl < 20
)
SELECT waybill_id, dept_id FROM `up` WHERE dept_type IN (1, 2);

UPDATE `biz_waybill` w
JOIN `tmp_wb_company` t ON t.waybill_id = w.id
JOIN `sys_dept` c ON c.id = t.company_dept_id
SET w.company_dept_id = t.company_dept_id,
    w.company_name = c.dept_name
WHERE w.company_dept_id IS NULL;

DROP TEMPORARY TABLE IF EXISTS `tmp_wb_company`;

-- ---------------------------------------------------------------------------
-- 3) 公司级默认重泡比表
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_company_volume_ratio` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `company_dept_id` BIGINT UNSIGNED NOT NULL COMMENT '公司机构ID：sys_dept.id，dept_type=2 分公司；总部(dept_type=1)也可配置',
  `company_name` VARCHAR(50) NOT NULL COMMENT '公司名称快照',
  `volume_weight_ratio` DECIMAL(10,2) NOT NULL COMMENT '公司默认重泡比(kg/m³)：>0；线路为空/0 时回落到本公司值',
  `remark` VARCHAR(500) NULL DEFAULT NULL COMMENT '说明：变更原因等',
  `create_by` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '创建人',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '最后修改人',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
  `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0=正常，1=已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_company_dept` (`company_dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='公司级默认重泡比：线路未配置时按运单所属分公司取值';

-- ---------------------------------------------------------------------------
-- 4) 初始化：所有启用公司（总部+分公司）继承当前平台值，保证上线前后取值不变
-- ---------------------------------------------------------------------------
INSERT INTO `sys_company_volume_ratio` (`company_dept_id`, `company_name`, `volume_weight_ratio`, `remark`)
SELECT d.id, d.dept_name,
       COALESCE((SELECT CAST(config_value AS DECIMAL(10,2)) FROM `sys_config`
                 WHERE config_key = 'fee.volume_weight_ratio' AND deleted = 0 LIMIT 1), 333),
       'V43 初始化：继承原平台重泡比'
FROM `sys_dept` d
WHERE d.dept_type IN (1, 2) AND d.deleted = 0 AND d.status = 1
ON DUPLICATE KEY UPDATE
  company_name = VALUES(company_name),
  deleted = 0;

-- ---------------------------------------------------------------------------
-- 5) 按钮权限：系统配置-基础配置-公司重泡比
-- ---------------------------------------------------------------------------
INSERT INTO `sys_menu` (id, parent_id, menu_name, menu_type, route_path, component, redirect, perms,
                        icon, terminal_type, sort_order, visible, status, keep_alive, affix, remark) VALUES
(3415, 1108, '重泡比配置查看', 3, NULL, NULL, NULL, 'system:config:ratio:view', NULL, 'PC', 50, 1, 1, 0, 0,
 '按钮权限：系统配置-基础配置-公司重泡比查看'),
(3416, 1108, '重泡比配置编辑', 3, NULL, NULL, NULL, 'system:config:ratio:edit', NULL, 'PC', 60, 1, 1, 0, 0,
 '按钮权限：系统配置-基础配置-公司重泡比保存')
ON DUPLICATE KEY UPDATE
  parent_id = VALUES(parent_id), menu_name = VALUES(menu_name), menu_type = VALUES(menu_type),
  perms = VALUES(perms), sort_order = VALUES(sort_order), status = VALUES(status),
  remark = VALUES(remark), deleted = 0;

-- ============================================================================
-- 回滚（手工执行，Flyway 不自动回滚）：
--   ALTER TABLE `biz_waybill` DROP KEY `idx_company_dept`;
--   ALTER TABLE `biz_waybill` DROP COLUMN `company_name`, DROP COLUMN `company_dept_id`;
--   DROP TABLE IF EXISTS `sys_company_volume_ratio`;
--   DELETE FROM `sys_menu` WHERE id IN (3415, 3416);
-- 平台值 sys_config.fee.volume_weight_ratio 全程未改，无需还原。
-- ============================================================================
