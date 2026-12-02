SET NAMES utf8mb4;

-- 客户管理 V53：业务员管理菜单 + 客户档案/业务员按钮权限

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
