-- ============================================================================
-- V37 · 财务管理 → 财务配置菜单
-- 说明：财务配置独立菜单，集中维护费用类型与运单毛利公式；
--       系统配置页仅保留基础配置。显式 ID + ON DUPLICATE KEY UPDATE，可重复执行。
-- 执行前已备份 sys_menu：2026-12-01/config-pages/backup/sys_menu_before_finance_config_20261201.sql
-- ============================================================================
SET NAMES utf8mb4;

INSERT INTO sys_menu (id,parent_id,menu_name,menu_type,route_path,component,redirect,perms,icon,terminal_type,sort_order,visible,status,keep_alive,affix,remark) VALUES
(2309,1013,'财务配置',2,'/finance/config','finance/config/index',NULL,NULL,'Setting','PC',90,1,1,1,0,'财务管理-财务配置（费用类型 / 运单毛利公式）')
ON DUPLICATE KEY UPDATE
  parent_id=VALUES(parent_id),menu_name=VALUES(menu_name),menu_type=VALUES(menu_type),
  route_path=VALUES(route_path),component=VALUES(component),sort_order=VALUES(sort_order),
  visible=VALUES(visible),status=VALUES(status),keep_alive=VALUES(keep_alive),
  remark=VALUES(remark),deleted=0;
