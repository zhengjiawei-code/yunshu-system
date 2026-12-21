-- ============================================================================
-- V65 · 网点对账公式表（结算公式 + 落货分成公式）+ 变更历史
-- 对应方案：2026-12-21/branch-reconciliation-design/README.md §4.1 / §5
-- 影响面：
--   1) 新增 2 张表，0 张存量表变更；
--   2) 种子 1 条系统内置结算公式（formula_type=1，只读）；
--   3) 新表为总部全局配置，需登记数据权限豁免（DataScopeTables）。
-- 回滚：
--   DROP TABLE IF EXISTS sys_recon_formula_history, sys_recon_formula;
-- ============================================================================
SET NAMES utf8mb4;

CREATE TABLE `sys_recon_formula` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID，自增',
  `formula_type` TINYINT UNSIGNED NOT NULL COMMENT '公式类型：1=结算公式（对账金额口径，系统内置只读）；2=落货分成公式（可按网点配置）',
  `settle_mode` TINYINT UNSIGNED NOT NULL DEFAULT 2 COMMENT '适用结算方式：1=一票一议 2=按比例；结算公式恒为2（两种方式共用一套），落货分成公式恒为2',
  `formula_name` VARCHAR(64) NOT NULL COMMENT '公式名称，同类型内唯一；内置结算公式名为「结算公式（系统内置）」',
  `expression` VARCHAR(1000) NOT NULL COMMENT '表达式：变量名 + 四则运算 + 括号 + ROUND/MAX/MIN/ABS；仅允许白名单 token',
  `base_var` VARCHAR(32) NOT NULL COMMENT '分摊/计算基数变量（家伟 2026-12-21 定：落货分成公式必须显式指定基数，不做默认带出）；用于明细 calc_base 与「基数×比例」展示',
  `description` VARCHAR(500) NULL DEFAULT NULL COMMENT '业务说明：口径来源、生效范围、调整原因',
  `is_builtin` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否系统内置：1=内置（结算公式），禁止编辑/停用/删除',
  `is_default` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否默认：同一 formula_type 内唯一（应用层事务 + 分组锁保证，不建唯一索引）',
  `status` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '状态：1=启用 0=停用；停用后被引用机构发起时阻断并提示重配',
  `version` INT UNSIGNED NOT NULL DEFAULT 1 COMMENT '公式版本号：每次保存自增，账单快照记录使用版本',
  `dept_id` BIGINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '归属机构ID：固定总部ID=1；本表登记数据权限豁免（总部全局配置）',
  `create_by` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '创建人用户ID',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '最后修改人用户ID',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
  `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0=正常 1=已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_recon_formula_name` (`formula_type`, `formula_name`),
  KEY `idx_recon_formula_default` (`formula_type`, `is_default`),
  KEY `idx_recon_formula_status` (`formula_type`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='对账公式表：结算公式（内置只读）+ 落货分成公式（可配置，全公司唯一默认）';

CREATE TABLE `sys_recon_formula_history` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID，自增',
  `formula_id` BIGINT UNSIGNED NOT NULL COMMENT '所属公式ID',
  `version` INT UNSIGNED NOT NULL COMMENT '该次变更生成的版本号',
  `formula_name` VARCHAR(64) NOT NULL COMMENT '变更后的公式名称快照',
  `expression` VARCHAR(1000) NOT NULL COMMENT '变更后的表达式快照',
  `base_var` VARCHAR(32) NOT NULL COMMENT '变更后的基数变量快照',
  `description` VARCHAR(500) NULL DEFAULT NULL COMMENT '变更后的说明快照',
  `is_default` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '变更后是否默认',
  `status` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '变更后状态：1=启用 0=停用',
  `change_type` TINYINT UNSIGNED NOT NULL COMMENT '变更类型：1=新增 2=编辑 3=设为默认 4=停用 5=启用 6=回滚 7=删除',
  `change_by` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '操作人用户ID',
  `change_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
  `change_remark` VARCHAR(200) NULL DEFAULT NULL COMMENT '变更备注（如回滚来源版本）',
  PRIMARY KEY (`id`),
  KEY `idx_recon_formula_history` (`formula_id`, `version`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='对账公式变更历史：每次保存/启停/设默认/回滚均留痕，用于审计与回滚';

-- 系统内置结算公式（只读）：对账净额 = 到付 + 代收款 - 落货分成 - 到站三项 - 派送两项 - 外转两项
INSERT INTO `sys_recon_formula`
(`formula_type`,`settle_mode`,`formula_name`,`expression`,`base_var`,`description`,
 `is_builtin`,`is_default`,`status`,`version`,`dept_id`) VALUES
(1,2,'结算公式（系统内置）',
 'COLLECT + COD - LANDING_SHARE - ARRIVE_TRANSPORT - ARRIVE_UNLOAD - ARRIVE_OTHER - DISPATCH - DISPATCH_OTHER - TRANSFER - TRANSFER_DELIVERY',
 'COLLECT',
 '系统固定口径：应收(到付+代收款) − 应付(落货分成+到站付运输费+到站卸车费+到站其他费+派送费+派送其他费+外转费+外转送货费)；一票一议与按比例共用',
 1,1,1,1,1);
