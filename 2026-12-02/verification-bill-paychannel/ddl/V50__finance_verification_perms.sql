-- ============================================================================
-- V50 · 核销管理 / 账单中心 / 收支方式 按钮权限种子
-- 对应设计：verification-design-v1.3.md §10.2
-- 状态：**待确认，未执行**；确认后复制到 backend/src/main/resources/db/migration/
--
-- 影响面：
--   1) 仅向 sys_menu 插入 14 条 menu_type=3 按钮记录（ID 3501–3514），
--      ON DUPLICATE KEY UPDATE，可重复执行；
--   2) 不修改菜单 2301/2305/2306 本身，不改角色-菜单授权（由管理员按职责矩阵分配）；
--   3) 影响行数：新增 14 行（重复执行 0 行新增，仅刷新描述字段）。
-- 回滚：
--   DELETE FROM sys_menu WHERE id BETWEEN 3501 AND 3514 AND menu_type = 3;
--   DELETE FROM sys_role_menu WHERE menu_id BETWEEN 3501 AND 3514;
-- ============================================================================
SET NAMES utf8mb4;

-- 核销管理（父级 2301）
INSERT INTO sys_menu (id,parent_id,menu_name,menu_type,route_path,component,redirect,perms,icon,terminal_type,sort_order,visible,status,keep_alive,affix,remark) VALUES
(3501,2301,'核销列表',3,NULL,NULL,NULL,'finance:verification:list',NULL,'PC',10,1,1,0,0,'按钮权限：核销管理-列表'),
(3502,2301,'发起核销',3,NULL,NULL,NULL,'finance:verification:start',NULL,'PC',20,1,1,0,0,'按钮权限：核销管理-发起/批量发起核销'),
(3503,2301,'核销导出',3,NULL,NULL,NULL,'finance:verification:export',NULL,'PC',30,1,1,0,0,'按钮权限：核销管理-导出CSV')
ON DUPLICATE KEY UPDATE
  parent_id=VALUES(parent_id),menu_name=VALUES(menu_name),menu_type=VALUES(menu_type),
  perms=VALUES(perms),sort_order=VALUES(sort_order),status=VALUES(status),remark=VALUES(remark),deleted=0;

-- 账单中心（父级 2305）
INSERT INTO sys_menu (id,parent_id,menu_name,menu_type,route_path,component,redirect,perms,icon,terminal_type,sort_order,visible,status,keep_alive,affix,remark) VALUES
(3504,2305,'账单列表',3,NULL,NULL,NULL,'finance:bill:list',NULL,'PC',10,1,1,0,0,'按钮权限：账单中心-列表/详情'),
(3505,2305,'账单审核',3,NULL,NULL,NULL,'finance:bill:audit',NULL,'PC',20,1,1,0,0,'按钮权限：账单中心-审核通过/驳回'),
(3506,2305,'取消审核',3,NULL,NULL,NULL,'finance:bill:unaudit',NULL,'PC',30,1,1,0,0,'按钮权限：账单中心-取消审核'),
(3507,2305,'账单结算',3,NULL,NULL,NULL,'finance:bill:settle',NULL,'PC',40,1,1,0,0,'按钮权限：账单中心-结算'),
(3508,2305,'取消结算',3,NULL,NULL,NULL,'finance:bill:unsettle',NULL,'PC',50,1,1,0,0,'按钮权限：账单中心-取消结算'),
(3509,2305,'账单撤销',3,NULL,NULL,NULL,'finance:bill:revoke',NULL,'PC',60,1,1,0,0,'按钮权限：账单中心-撤销'),
(3510,2305,'账单导出',3,NULL,NULL,NULL,'finance:bill:export',NULL,'PC',70,1,1,0,0,'按钮权限：账单中心-导出CSV')
ON DUPLICATE KEY UPDATE
  parent_id=VALUES(parent_id),menu_name=VALUES(menu_name),menu_type=VALUES(menu_type),
  perms=VALUES(perms),sort_order=VALUES(sort_order),status=VALUES(status),remark=VALUES(remark),deleted=0;

-- 收支方式（父级 2306）
INSERT INTO sys_menu (id,parent_id,menu_name,menu_type,route_path,component,redirect,perms,icon,terminal_type,sort_order,visible,status,keep_alive,affix,remark) VALUES
(3511,2306,'收支方式列表',3,NULL,NULL,NULL,'finance:pay_channel:list',NULL,'PC',10,1,1,0,0,'按钮权限：收支方式-列表'),
(3512,2306,'新增收支方式',3,NULL,NULL,NULL,'finance:pay_channel:add',NULL,'PC',20,1,1,0,0,'按钮权限：收支方式-新增'),
(3513,2306,'编辑收支方式',3,NULL,NULL,NULL,'finance:pay_channel:edit',NULL,'PC',30,1,1,0,0,'按钮权限：收支方式-编辑'),
(3514,2306,'启停收支方式',3,NULL,NULL,NULL,'finance:pay_channel:toggle',NULL,'PC',40,1,1,0,0,'按钮权限：收支方式-启用/停用')
ON DUPLICATE KEY UPDATE
  parent_id=VALUES(parent_id),menu_name=VALUES(menu_name),menu_type=VALUES(menu_type),
  perms=VALUES(perms),sort_order=VALUES(sort_order),status=VALUES(status),remark=VALUES(remark),deleted=0;
