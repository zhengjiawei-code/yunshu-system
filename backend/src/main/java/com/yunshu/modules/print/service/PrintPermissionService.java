package com.yunshu.modules.print.service;

import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.common.exception.BizException;
import com.yunshu.modules.auth.service.PermissionService;
import com.yunshu.modules.system.menu.service.SysMenuService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 全局打印配置（系统配置 → 打印配置）的按钮权限校验。 */
@Service
@RequiredArgsConstructor
public class PrintPermissionService {

    public static final String CONFIG_VIEW = "system:config:print:view";
    public static final String CONFIG_EDIT = "system:config:print:edit";

    private final PermissionService permissionService;
    private final SysMenuService menuService;

    public void requireConfigEdit() {
        Long userId = currentUserId();
        if (permissionService.isSuperAdmin(userId)) {
            return;
        }
        if (!menuService.buttonPerms(permissionService.menuIds(userId)).contains(CONFIG_EDIT)) {
            throw new BizException(403, "无全局打印配置权限，请联系管理员");
        }
    }

    private Long currentUserId() {
        DataScopeContext context = DataScopeContext.current();
        if (context == null || context.getUserId() == null) {
            throw new BizException(401, "登录已失效，请重新登录");
        }
        return context.getUserId();
    }
}
