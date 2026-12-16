-- ============================================================================
-- V62 · 收支交易明细 菜单与按钮权限
-- 对应设计：2026-12-15/payment-transaction-design/README.md §4.1
--
-- 说明：设计稿原定菜单 ID 2307，但 V2 初始化已把 2307（科目管理）、2308（账户管理）
--       作为财务占位菜单占用，故本迁移改用空闲 ID 2310；排序 65 紧跟收支方式（60）之后，
--       避免与 2307 的排序 70 冲突。科目管理占位菜单保持不动。
--
-- 影响面：
--   1) sys_menu 新增 1 条菜单 + 2 条按钮，ON DUPLICATE KEY UPDATE，可重复执行；
--   2) 不改角色-菜单授权（由管理员按职责分配）。
-- 回滚：
--   DELETE FROM sys_role_menu WHERE menu_id IN (2310,3515,3516);
--   DELETE FROM sys_menu WHERE id IN (2310,3515,3516);
-- ============================================================================
SET NAMES utf8mb4;

INSERT INTO sys_menu (id,parent_id,menu_name,menu_type,route_path,component,redirect,perms,icon,terminal_type,sort_order,visible,status,keep_alive,affix,remark) VALUES
(2310,1013,'收支交易明细',2,'/finance/trade','finance/tradeDetail/index',NULL,NULL,NULL,'PC',65,1,1,1,0,'资金流水台账：由账单中心结算生成，只读')
ON DUPLICATE KEY UPDATE
  parent_id=VALUES(parent_id),menu_name=VALUES(menu_name),menu_type=VALUES(menu_type),
  route_path=VALUES(route_path),component=VALUES(component),sort_order=VALUES(sort_order),
  visible=VALUES(visible),status=VALUES(status),keep_alive=VALUES(keep_alive),remark=VALUES(remark),deleted=0;

INSERT INTO sys_menu (id,parent_id,menu_name,menu_type,route_path,component,redirect,perms,icon,terminal_type,sort_order,visible,status,keep_alive,affix,remark) VALUES
(3515,2310,'交易列表',3,NULL,NULL,NULL,'finance:trade:list',NULL,'PC',10,1,1,0,0,'按钮权限：收支交易明细-列表/详情'),
(3516,2310,'交易导出',3,NULL,NULL,NULL,'finance:trade:export',NULL,'PC',20,1,1,0,0,'按钮权限：收支交易明细-导出CSV')
ON DUPLICATE KEY UPDATE
  parent_id=VALUES(parent_id),menu_name=VALUES(menu_name),menu_type=VALUES(menu_type),
  perms=VALUES(perms),sort_order=VALUES(sort_order),status=VALUES(status),remark=VALUES(remark),deleted=0;
