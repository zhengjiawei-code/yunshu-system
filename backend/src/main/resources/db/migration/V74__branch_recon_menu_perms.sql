-- 网点对账 P1：按钮权限点（2302 网点对账 已有；1108 系统配置 补对账公式查看/编辑）
-- 依据：README §4.5；家伟 2026-12-22 确认方案 A——只插权限点并授给 admin(id=1)，不新建财务/网点角色。
-- 取值：当前 sys_menu max(id)=3633，本批用 3640-3645 避免主键冲突。

INSERT INTO `sys_menu`
  (id, parent_id, menu_name, menu_type, route_path, component, redirect, perms, icon, terminal_type, sort_order, visible, status, keep_alive, affix, remark)
VALUES
  (3640, 2302, '网点对账列表',      3, NULL, NULL, NULL, 'finance:branch_recon:list',   NULL, 'PC', 10, 1, 1, 0, 0, '按钮权限：网点对账-列表/详情'),
  (3641, 2302, '发起网点对账',      3, NULL, NULL, NULL, 'finance:branch_recon:create', NULL, 'PC', 20, 1, 1, 0, 0, '按钮权限：网点对账-发起'),
  (3642, 2302, '网点对账导出',      3, NULL, NULL, NULL, 'finance:branch_recon:export', NULL, 'PC', 30, 1, 1, 0, 0, '按钮权限：网点对账-导出CSV'),
  (3643, 2302, '网点对账查看(只读)', 3, NULL, NULL, NULL, 'finance:branch_recon:view',   NULL, 'PC', 40, 1, 1, 0, 0, '按钮权限：末端网点查看自己的对账单，只读无操作'),
  (3644, 1108, '对账公式查看',      3, NULL, NULL, NULL, 'system:config:recon-formula:list', NULL, 'PC', 50, 1, 1, 0, 0, '按钮权限：结算公式只读 + 落货分成公式列表/详情'),
  (3645, 1108, '对账公式编辑',      3, NULL, NULL, NULL, 'system:config:recon-formula:edit', NULL, 'PC', 51, 1, 1, 0, 0, '按钮权限：落货分成公式新增/编辑/删除/启停/回滚')
ON DUPLICATE KEY UPDATE
  parent_id = VALUES(parent_id), menu_name = VALUES(menu_name), menu_type = VALUES(menu_type),
  perms = VALUES(perms), sort_order = VALUES(sort_order), status = VALUES(status),
  remark = VALUES(remark), deleted = 0;

-- 授权：超级管理员(id=1) 全量；财务/网点角色待建立后再手工授权
INSERT INTO `sys_role_menu` (role_id, menu_id)
VALUES
  (1, 3640), (1, 3641), (1, 3642), (1, 3643), (1, 3644), (1, 3645)
ON DUPLICATE KEY UPDATE role_id = VALUES(role_id);
