-- ============================================================================
-- 客户管理模块 · DDL 设计稿 v1.0（2026-12-02 家伟已拍板）
-- ----------------------------------------------------------------------------
-- 【重要】本文件只作评审，不执行、不放入 Flyway 扫描目录。
--   正式落地时才复制为：
--     backend/src/main/resources/db/migration/V52__customer_management.sql
--     backend/src/main/resources/db/migration/V53__customer_menu_perms.sql
--   执行前必须：备份 biz_customer / biz_waybill / biz_verification_item /
--              biz_verification_bill / sys_menu，并完成第 0 节重复数据预检。
-- ----------------------------------------------------------------------------
-- 设计依据：customer-management-design-v1.2（同目录）
-- 最终口径（V54）：客户名称允许重复，删除 uk_customer_active_name / active_name_key；
--                 仅保留客户电话全系统唯一与客户编码唯一。
-- 已拍板口径：
--   1) “所属公司”改名“公司名称”，自由文本；企业必填、个人为空；
--   2) 客户电话全系统唯一、客户名称同一组织内唯一、自动建档按电话判重；
--   3) 业务员-线路绑定放客户维度；
--   4) 授信计入本单金额，核销中金额计入占用。
-- 版本：V52（表结构） / V53（菜单按钮权限）
-- ============================================================================

SET NAMES utf8mb4;

-- ============================================================================
-- 0. 执行前只读预检（不改数据，先跑，有结果必须先人工处理）
-- ============================================================================

-- 0.1 客户名称同组织重复（仅统计，不拦截；同名不同电话是不同客户）
SELECT dept_id, customer_name, COUNT(*) AS cnt
FROM biz_customer
WHERE deleted = 0
GROUP BY dept_id, customer_name
HAVING COUNT(*) > 1;

-- 0.2 客户电话全系统重复（非空）
SELECT contact_phone, COUNT(*) AS cnt
FROM biz_customer
WHERE deleted = 0 AND contact_phone IS NOT NULL AND contact_phone <> ''
GROUP BY contact_phone
HAVING COUNT(*) > 1;

-- 0.3 客户名称为空、归属机构为空（历史脏数据）
SELECT id, customer_name, contact_phone, dept_id
FROM biz_customer
WHERE deleted = 0
  AND (customer_name IS NULL OR customer_name = '' OR dept_id IS NULL);

-- 0.4 现有客户量、有电话的客户量（评估迁移行数）
SELECT COUNT(*) AS total,
       SUM(CASE WHEN contact_phone IS NOT NULL AND contact_phone <> '' THEN 1 ELSE 0 END) AS has_phone
FROM biz_customer
WHERE deleted = 0;

-- ============================================================================
-- 1. biz_customer 扩展（V52）
-- ============================================================================

-- 1.1 新增字段（先不加名称/电话唯一索引，等 1.3 回填并清理重复后再加）
-- 说明：不写 AFTER 链式定位，避免同一 ALTER 内引用刚新增列带来的兼容性风险；
--       字段物理顺序不影响业务。
ALTER TABLE `biz_customer`
  ADD COLUMN `customer_code`       VARCHAR(32)     NULL COMMENT '客户编码：KH+yyyyMMdd+4位日内流水；全局唯一，创建后不可改',
  ADD COLUMN `customer_nature`     TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '客户性质：1个人 2企业',
  ADD COLUMN `customer_type`       TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '客户类型：1散户 2三方 3厂家 4项目客户',
  ADD COLUMN `member_level`        TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '会员等级：0非会员 1普通会员 2VIP会员 3SVIP会员',
  ADD COLUMN `company_name`        VARCHAR(128)    NULL COMMENT '公司名称：客户自己的公司名（自由文本）；企业客户必填，个人客户为空',
  ADD COLUMN `use_scope`           TINYINT UNSIGNED NOT NULL DEFAULT 2 COMMENT '使用范围：1全部 2本机构 3本机构及下级 4指定机构',
  ADD COLUMN `credit_limit`        DECIMAL(14,2)   NULL COMMENT '授信金额(元)；NULL或0=不受限',
  ADD COLUMN `email`               VARCHAR(100)    NULL COMMENT '客户邮箱',
  ADD COLUMN `contact_name`        VARCHAR(50)     NULL COMMENT '客户联系人；个人客户默认=客户名称',
  ADD COLUMN `monthly_allowed`     TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '月结授权：1允许 0不允许',
  ADD COLUMN `monthly_period`      TINYINT UNSIGNED NULL COMMENT '月结账期：1一月一结 2一月两结 3二月一结 4三月一结 5四月一结',
  ADD COLUMN `signed`              TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '是否已签约：1是 0否',
  ADD COLUMN `sign_time`           DATE            NULL COMMENT '签约时间',
  ADD COLUMN `contract_valid_from` DATE            NULL COMMENT '合同有效期起',
  ADD COLUMN `contract_valid_to`   DATE            NULL COMMENT '合同有效期止',
  ADD COLUMN `active_phone_key`    VARCHAR(20)
      GENERATED ALWAYS AS (IF(`deleted` = 0 AND `contact_phone` IS NOT NULL AND `contact_phone` <> '', `contact_phone`, NULL)) STORED
      COMMENT '活跃行电话键：仅 deleted=0 时非空，用于全局唯一索引';

-- 1.2 历史客户编码回填（按创建日期分组、4 位日内序号；客户量小，允许一次性回填）
UPDATE `biz_customer` c
JOIN (
  SELECT `id`,
         CONCAT('KH', DATE_FORMAT(`create_time`, '%Y%m%d'),
                LPAD(ROW_NUMBER() OVER (PARTITION BY DATE(`create_time`) ORDER BY `id`), 4, '0')) AS `new_code`
  FROM `biz_customer`
  WHERE `customer_code` IS NULL OR `customer_code` = ''
) t ON t.`id` = c.`id`
SET c.`customer_code` = t.`new_code`;

-- 1.3 编码列收紧 + 唯一索引（名称/电话唯一索引必须在第 0 节预检清理后执行）
ALTER TABLE `biz_customer`
  MODIFY COLUMN `customer_code` VARCHAR(32) NOT NULL COMMENT '客户编码：KH+yyyyMMdd+4位日内流水；全局唯一，创建后不可改';

ALTER TABLE `biz_customer`
  ADD UNIQUE KEY `uk_customer_code` (`customer_code`),
  ADD UNIQUE KEY `uk_customer_active_phone` (`active_phone_key`),
  ADD KEY `idx_customer_company_name` (`company_name`),
  ADD KEY `idx_customer_use_scope` (`use_scope`, `status`);

-- 注：`idx_name(customer_name)`、`idx_phone(contact_phone)` 在 V13 已存在，这里不重复建。
-- 注：客户编码日流水初始化在 §7；历史客户补发货人在 §2.1（必须先建表再插数据）。

-- ============================================================================
-- 2. biz_customer_sender 客户发货人
-- ============================================================================
CREATE TABLE `biz_customer_sender` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `customer_id`  BIGINT UNSIGNED NOT NULL COMMENT '客户ID：biz_customer.id',
  `sender_name`  VARCHAR(50)     NOT NULL COMMENT '发货人姓名',
  `sender_phone` VARCHAR(20)     NOT NULL COMMENT '发货人电话',
  `is_default`   TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '是否默认发货人：1是 0否',
  `sort_order`   INT             NOT NULL DEFAULT 0 COMMENT '排序号',
  `status`       TINYINT(1)      NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
  `dept_id`      BIGINT UNSIGNED NOT NULL COMMENT '客户所属组织快照：审计/权限锚点',
  `create_by`    BIGINT UNSIGNED NULL COMMENT '创建人',
  `create_time`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by`    BIGINT UNSIGNED NULL COMMENT '修改人',
  `update_time`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  `deleted`      TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0正常 1删除',
  PRIMARY KEY (`id`),
  KEY `idx_sender_customer` (`customer_id`, `deleted`),
  KEY `idx_sender_name` (`sender_name`),
  KEY `idx_sender_phone` (`sender_phone`),
  KEY `idx_sender_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='客户发货人：一个客户多行；发货人+电话允许重复；每个新客户至少一行';

-- 2.1 历史客户补发货人（仅补“有客户电话”的客户；表刚建好，无需判重）
--     无电话客户不造假数据，首次编辑时必须补录至少一个发货人。
INSERT INTO `biz_customer_sender`
  (`customer_id`, `sender_name`, `sender_phone`, `is_default`, `sort_order`, `status`, `dept_id`)
SELECT `id`, `customer_name`, `contact_phone`, 1, 0, 1, `dept_id`
FROM `biz_customer`
WHERE `deleted` = 0
  AND `contact_phone` IS NOT NULL AND `contact_phone` <> '';

-- ============================================================================
-- 3. biz_customer_use_dept 使用范围=指定机构
-- ============================================================================
CREATE TABLE `biz_customer_use_dept` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `customer_id` BIGINT UNSIGNED NOT NULL COMMENT '客户ID',
  `dept_id`     BIGINT UNSIGNED NOT NULL COMMENT '可用机构ID：sys_dept.id',
  `create_by`   BIGINT UNSIGNED NULL COMMENT '创建人',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_customer_use_dept` (`customer_id`, `dept_id`),
  KEY `idx_use_dept` (`dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='客户使用范围=指定机构时的机构清单（照车辆/车型 sys_vehicle_scope_dept 模式）';

-- ============================================================================
-- 4. biz_customer_contract_file 月结合同附件
-- ============================================================================
CREATE TABLE `biz_customer_contract_file` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `customer_id`   BIGINT UNSIGNED NOT NULL COMMENT '客户ID',
  `original_name` VARCHAR(255) NOT NULL COMMENT '原始文件名',
  `relative_path` VARCHAR(500) NOT NULL COMMENT '相对 yunshu.upload.dir 的存储路径',
  `content_type`  VARCHAR(100) NULL COMMENT 'MIME 类型',
  `file_size`     BIGINT UNSIGNED NOT NULL COMMENT '文件字节数',
  `upload_by`     BIGINT UNSIGNED NULL COMMENT '上传人',
  `dept_id`       BIGINT UNSIGNED NOT NULL COMMENT '上传人归属机构',
  `create_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上传时间',
  `deleted`       TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0正常 1删除',
  PRIMARY KEY (`id`),
  KEY `idx_contract_customer` (`customer_id`, `deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='客户月结合同附件：复用车辆证件的落盘与鉴权读取方式，仅存相对路径';

-- ============================================================================
-- 5. biz_salesperson 业务员主数据
-- ============================================================================
CREATE TABLE `biz_salesperson` (
  `id`               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `salesperson_name` VARCHAR(50) NOT NULL COMMENT '业务员姓名',
  `phone`            VARCHAR(20) NULL COMMENT '业务员电话',
  `dept_id`          BIGINT UNSIGNED NOT NULL COMMENT '所属组织ID：sys_dept.id',
  `status`           TINYINT(1) NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
  `remark`           VARCHAR(500) NULL COMMENT '备注',
  `create_by`        BIGINT UNSIGNED NULL COMMENT '创建人',
  `create_time`      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by`        BIGINT UNSIGNED NULL COMMENT '修改人',
  `update_time`      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  `deleted`          TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0正常 1删除',
  PRIMARY KEY (`id`),
  KEY `idx_sales_name` (`salesperson_name`),
  KEY `idx_sales_phone` (`phone`),
  KEY `idx_sales_dept` (`dept_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='业务员主数据：姓名、电话、所属组织';

-- ============================================================================
-- 6. biz_customer_salesperson 客户-业务员-线路绑定（已拍板：客户维度）
-- ============================================================================
CREATE TABLE `biz_customer_salesperson` (
  `id`                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `customer_id`       BIGINT UNSIGNED NOT NULL COMMENT '客户ID',
  `salesperson_id`    BIGINT UNSIGNED NOT NULL COMMENT '业务员ID：biz_salesperson.id',
  `route_scope`       TINYINT UNSIGNED NULL COMMENT '线路域：1短驳/干线(sys_route) 2外转/直达(sys_route_transfer)；NULL=不限线路',
  `route_id`          BIGINT UNSIGNED NULL COMMENT '线路ID：按 route_scope 指向对应路由表；NULL=不限线路',
  `sort_order`        INT NOT NULL DEFAULT 0 COMMENT '优先级排序号，越小越优先',
  `status`            TINYINT(1) NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
  `dept_id`           BIGINT UNSIGNED NOT NULL COMMENT '客户所属组织快照',
  `create_by`         BIGINT UNSIGNED NULL COMMENT '创建人',
  `create_time`       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by`         BIGINT UNSIGNED NULL COMMENT '修改人',
  `update_time`       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  `deleted`           TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0正常 1删除',
  `active_scope_key`  TINYINT UNSIGNED
      GENERATED ALWAYS AS (IF(`deleted` = 0 AND `status` = 1, IFNULL(`route_scope`, 0), NULL)) STORED
      COMMENT '活跃线路域键：仅启用且未删除时非空',
  `active_route_key`  BIGINT UNSIGNED
      GENERATED ALWAYS AS (IF(`deleted` = 0 AND `status` = 1, IFNULL(`route_id`, 0), NULL)) STORED
      COMMENT '活跃线路ID键：仅启用且未删除时非空',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_customer_active_route` (`customer_id`, `active_scope_key`, `active_route_key`),
  KEY `idx_cs_customer` (`customer_id`, `status`, `deleted`),
  KEY `idx_cs_sales` (`salesperson_id`),
  KEY `idx_cs_route` (`route_scope`, `route_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='客户业务员与线路绑定：客户维度；同一客户同一线路只允许一个启用业务员；线路为空=不限线路';

-- ============================================================================
-- 7. biz_customer_no_seq 客户编码日流水（数据权限豁免）
-- ============================================================================
CREATE TABLE `biz_customer_no_seq` (
  `seq_date`    DATE NOT NULL COMMENT '流水日期：按服务器自然日切分',
  `current_val` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '当日已分配最大流水',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后分配时间',
  PRIMARY KEY (`seq_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='客户编码日流水：仅做并发安全编号分配，不含业务数据';

-- 7.1 用历史客户初始化流水，保证明天开始的新编码不与回填值冲突
INSERT INTO `biz_customer_no_seq` (`seq_date`, `current_val`)
SELECT DATE(`create_time`), COUNT(*)
FROM `biz_customer`
GROUP BY DATE(`create_time`)
ON DUPLICATE KEY UPDATE `current_val` = GREATEST(`current_val`, VALUES(`current_val`));

-- ============================================================================
-- 8. biz_waybill 新增业务员主数据引用（已拍板 Q11）
--    保留 sales_id / sales_name 兼容历史，不删不改语义
-- ============================================================================
ALTER TABLE `biz_waybill`
  ADD COLUMN `salesperson_id` BIGINT UNSIGNED NULL DEFAULT NULL
    COMMENT '业务员主数据ID：biz_salesperson.id；无绑定/手填时为空' AFTER `sales_id`,
  ADD KEY `idx_salesperson` (`salesperson_id`);

-- ============================================================================
-- 9. V53 菜单 / 按钮权限（表结构落库后再执行）
--    说明：只插 sys_menu，不自动写 sys_role_menu；由管理员按职责授权。
-- ============================================================================

-- 9.1 业务员管理菜单（父级 1010 客户管理）
INSERT INTO `sys_menu`
  (`id`,`parent_id`,`menu_name`,`menu_type`,`route_path`,`component`,`redirect`,`perms`,`icon`,
   `terminal_type`,`sort_order`,`visible`,`status`,`keep_alive`,`affix`,`remark`)
VALUES
  (2002,1010,'业务员管理',2,'/customer/salesperson','customer/salesperson/index',NULL,NULL,'User',
   'PC',20,1,1,1,0,'客户管理-业务员主数据（姓名/电话/所属组织）')
ON DUPLICATE KEY UPDATE
  `parent_id`=VALUES(`parent_id`),`menu_name`=VALUES(`menu_name`),`menu_type`=VALUES(`menu_type`),
  `route_path`=VALUES(`route_path`),`component`=VALUES(`component`),`perms`=VALUES(`perms`),
  `icon`=VALUES(`icon`),`sort_order`=VALUES(`sort_order`),`visible`=VALUES(`visible`),
  `status`=VALUES(`status`),`remark`=VALUES(`remark`),`deleted`=0;

-- 9.2 客户档案按钮（父级 2001）
INSERT INTO `sys_menu`
  (`id`,`parent_id`,`menu_name`,`menu_type`,`route_path`,`component`,`redirect`,`perms`,`icon`,
   `terminal_type`,`sort_order`,`visible`,`status`,`keep_alive`,`affix`,`remark`)
VALUES
  (3601,2001,'客户列表',3,NULL,NULL,NULL,'customer:archive:list',NULL,'PC',10,1,1,0,0,'按钮权限：客户档案-列表/详情'),
  (3602,2001,'新增客户',3,NULL,NULL,NULL,'customer:archive:add',NULL,'PC',20,1,1,0,0,'按钮权限：客户档案-新增'),
  (3603,2001,'编辑客户',3,NULL,NULL,NULL,'customer:archive:edit',NULL,'PC',30,1,1,0,0,'按钮权限：客户档案-编辑'),
  (3604,2001,'启停客户',3,NULL,NULL,NULL,'customer:archive:toggle',NULL,'PC',40,1,1,0,0,'按钮权限：客户档案-启用/停用'),
  (3605,2001,'删除客户',3,NULL,NULL,NULL,'customer:archive:remove',NULL,'PC',50,1,1,0,0,'按钮权限：客户档案-删除'),
  (3606,2001,'导出客户',3,NULL,NULL,NULL,'customer:archive:export',NULL,'PC',60,1,1,0,0,'按钮权限：客户档案-导出'),
  (3607,2001,'查看授信',3,NULL,NULL,NULL,'customer:archive:credit',NULL,'PC',70,1,1,0,0,'按钮权限：客户档案-查看授信/已用额度'),
  (3608,2001,'合同上传',3,NULL,NULL,NULL,'customer:contract:upload',NULL,'PC',80,1,1,0,0,'按钮权限：客户档案-上传/删除月结合同')
ON DUPLICATE KEY UPDATE
  `parent_id`=VALUES(`parent_id`),`menu_name`=VALUES(`menu_name`),`menu_type`=VALUES(`menu_type`),
  `perms`=VALUES(`perms`),`sort_order`=VALUES(`sort_order`),`status`=VALUES(`status`),
  `remark`=VALUES(`remark`),`deleted`=0;

-- 9.3 业务员管理按钮（父级 2002）
INSERT INTO `sys_menu`
  (`id`,`parent_id`,`menu_name`,`menu_type`,`route_path`,`component`,`redirect`,`perms`,`icon`,
   `terminal_type`,`sort_order`,`visible`,`status`,`keep_alive`,`affix`,`remark`)
VALUES
  (3611,2002,'业务员列表',3,NULL,NULL,NULL,'customer:salesperson:list',NULL,'PC',10,1,1,0,0,'按钮权限：业务员管理-列表'),
  (3612,2002,'新增业务员',3,NULL,NULL,NULL,'customer:salesperson:add',NULL,'PC',20,1,1,0,0,'按钮权限：业务员管理-新增'),
  (3613,2002,'编辑业务员',3,NULL,NULL,NULL,'customer:salesperson:edit',NULL,'PC',30,1,1,0,0,'按钮权限：业务员管理-编辑'),
  (3614,2002,'启停业务员',3,NULL,NULL,NULL,'customer:salesperson:toggle',NULL,'PC',40,1,1,0,0,'按钮权限：业务员管理-启用/停用'),
  (3615,2002,'删除业务员',3,NULL,NULL,NULL,'customer:salesperson:remove',NULL,'PC',50,1,1,0,0,'按钮权限：业务员管理-删除')
ON DUPLICATE KEY UPDATE
  `parent_id`=VALUES(`parent_id`),`menu_name`=VALUES(`menu_name`),`menu_type`=VALUES(`menu_type`),
  `perms`=VALUES(`perms`),`sort_order`=VALUES(`sort_order`),`status`=VALUES(`status`),
  `remark`=VALUES(`remark`),`deleted`=0;

-- ============================================================================
-- 10. 回滚（仅评审用；执行前请再次确认无业务数据依赖）
-- ============================================================================
-- DROP TABLE IF EXISTS biz_customer_salesperson, biz_salesperson,
--   biz_customer_contract_file, biz_customer_use_dept, biz_customer_sender,
--   biz_customer_no_seq;
-- ALTER TABLE biz_waybill DROP KEY idx_salesperson, DROP COLUMN salesperson_id;
-- ALTER TABLE biz_customer
--   DROP KEY uk_customer_code, DROP KEY uk_customer_active_phone,
--   DROP KEY idx_customer_company_name, DROP KEY idx_customer_use_scope,
--   DROP COLUMN active_phone_key,
--   DROP COLUMN contract_valid_to, DROP COLUMN contract_valid_from,
--   DROP COLUMN sign_time, DROP COLUMN signed, DROP COLUMN monthly_period,
--   DROP COLUMN monthly_allowed, DROP COLUMN contact_name, DROP COLUMN email,
--   DROP COLUMN credit_limit, DROP COLUMN use_scope, DROP COLUMN company_name,
--   DROP COLUMN member_level, DROP COLUMN customer_type, DROP COLUMN customer_nature,
--   DROP COLUMN customer_code;
-- DELETE FROM sys_menu WHERE id IN (2002,3601,3602,3603,3604,3605,3606,3607,3608,
--   3611,3612,3613,3614,3615);
-- DELETE FROM sys_role_menu WHERE menu_id IN (2002,3601,3602,3603,3604,3605,3606,3607,3608,
--   3611,3612,3613,3614,3615);

-- ============================================================================
-- 11. 代码侧必须同步（不是 SQL，但不能漏）
-- ============================================================================
-- 11.1 DataScopeTables.EXEMPT_TABLES 增加：
--   biz_customer, biz_customer_sender, biz_customer_use_dept,
--   biz_customer_contract_file, biz_salesperson, biz_customer_salesperson,
--   biz_customer_no_seq
--   原因：客户可见性由 use_scope 显式计算；授信统计必须跨机构全量，
--        不能让拦截器按当前机构裁剪（否则少算欠款导致超授信开单）。
--   参考现成写法：VerificationSourceMapper 的 @InterceptorIgnore(dataPermission = "true")。
-- 11.2 biz_customer_no_seq 必须登记豁免（无 dept_id），否则 SQL 追加 dept_id 报错。
-- 11.3 菜单 2002 / 按钮 3601-3608、3611-3615 不自动授权，需管理员在角色管理分配。
-- ============================================================================
