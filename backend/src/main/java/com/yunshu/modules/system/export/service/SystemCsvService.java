package com.yunshu.modules.system.export.service;

import com.yunshu.modules.system.carrier.dto.CarrierQuery;
import com.yunshu.modules.system.carrier.service.SysCarrierService;
import com.yunshu.modules.system.carrier.vo.CarrierVO;
import com.yunshu.modules.system.role.dto.RoleQuery;
import com.yunshu.modules.system.role.service.SysRoleService;
import com.yunshu.modules.system.role.vo.RoleVO;
import com.yunshu.modules.system.route.dto.RouteQuery;
import com.yunshu.modules.system.route.dto.TransferQuery;
import com.yunshu.modules.system.route.service.SysRouteService;
import com.yunshu.modules.system.route.vo.RouteTransferVO;
import com.yunshu.modules.system.route.vo.RouteVO;
import com.yunshu.modules.system.user.dto.UserQuery;
import com.yunshu.modules.system.user.service.SysUserService;
import com.yunshu.modules.system.user.vo.UserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 系统管理各列表的 CSV 导出：同步返回，UTF-8 BOM 保证 Excel 中文不乱码。
 * 导出走服务层 listAll（当前筛选全量）；query.ids 非空时仅导出勾选记录。
 */
@Service
@RequiredArgsConstructor
public class SystemCsvService {

    private final SysRoleService roleService;
    private final SysUserService userService;
    private final SysCarrierService carrierService;
    private final SysRouteService routeService;

    public byte[] exportRoles(RoleQuery query) {
        List<RoleVO> rows = roleService.listAll(query);
        StringBuilder csv = new StringBuilder();
        appendLine(csv, List.of("角色名称", "角色编码", "角色描述", "状态",
                "最后修改人", "最后修改时间", "备注"));
        for (RoleVO row : rows) {
            appendLine(csv, List.of(
                    nullSafe(row.getRoleName()),
                    nullSafe(row.getRoleCode()),
                    nullSafe(row.getRoleDesc()),
                    statusName(row.getStatus()),
                    nullSafe(row.getUpdateByName()),
                    time(row.getUpdateTime()),
                    nullSafe(row.getRemark())
            ));
        }
        return withBom(csv.toString());
    }

    public byte[] exportUsers(UserQuery query) {
        List<UserVO> rows = userService.listAll(query);
        StringBuilder csv = new StringBuilder();
        appendLine(csv, List.of("用户名", "真实姓名", "手机号", "邮箱", "所属机构", "可登录机构",
                "角色", "直接授权", "状态", "最后修改人", "最后修改时间", "备注"));
        for (UserVO row : rows) {
            appendLine(csv, List.of(
                    nullSafe(row.getUsername()),
                    nullSafe(row.getRealName()),
                    nullSafe(row.getPhone()),
                    nullSafe(row.getEmail()),
                    nullSafe(row.getDeptName()),
                    join(row.getAuthOrgNames()),
                    join(row.getRoleNames()),
                    directPermName(row),
                    statusName(row.getStatus()),
                    nullSafe(row.getUpdateByName()),
                    time(row.getUpdateTime()),
                    nullSafe(row.getRemark())
            ));
        }
        return withBom(csv.toString());
    }

    public byte[] exportCarriers(CarrierQuery query) {
        List<CarrierVO> rows = carrierService.listAll(query);
        StringBuilder csv = new StringBuilder();
        appendLine(csv, List.of("承运商编码", "承运商名称", "联系人", "联系电话", "归属机构",
                "状态", "排序号", "修改人", "修改时间", "备注"));
        for (CarrierVO row : rows) {
            appendLine(csv, List.of(
                    nullSafe(row.getCarrierCode()),
                    nullSafe(row.getCarrierName()),
                    nullSafe(row.getContact()),
                    nullSafe(row.getPhone()),
                    nullSafe(row.getDeptName()),
                    statusName(row.getStatus()),
                    row.getSortOrder() == null ? "" : String.valueOf(row.getSortOrder()),
                    nullSafe(row.getUpdateByName()),
                    time(row.getUpdateTime()),
                    nullSafe(row.getRemark())
            ));
        }
        return withBom(csv.toString());
    }

    public byte[] exportRoutes(RouteQuery query) {
        List<RouteVO> rows = routeService.listAll(query);
        StringBuilder csv = new StringBuilder();
        appendLine(csv, List.of("路由编码", "类型", "始发网点", "运达网点", "线路名称", "库区",
                "里程", "时效", "重泡比", "线路联系人", "联系电话", "线路客服", "客服电话",
                "创建公司", "状态", "排序号", "更新时间"));
        for (RouteVO row : rows) {
            appendLine(csv, List.of(
                    nullSafe(row.getRouteCode()),
                    routeCategoryName(row.getRouteCategory()),
                    nullSafe(row.getOriginDeptName()),
                    nullSafe(row.getDestDeptName()),
                    nullSafe(row.getRouteName()),
                    nullSafe(row.getWarehouseArea()),
                    number(row.getMileage()),
                    number(row.getTransitHours()),
                    number(row.getVolumeWeightRatio()),
                    nullSafe(row.getContactName()),
                    nullSafe(row.getContactPhone()),
                    nullSafe(row.getServiceName()),
                    nullSafe(row.getServicePhone()),
                    nullSafe(row.getOwnerCompanyName()),
                    statusName(row.getStatus()),
                    row.getSortOrder() == null ? "" : String.valueOf(row.getSortOrder()),
                    time(row.getUpdateTime())
            ));
        }
        return withBom(csv.toString());
    }

    public byte[] exportTransfers(TransferQuery query) {
        List<RouteTransferVO> rows = routeService.transferListAll(query);
        StringBuilder csv = new StringBuilder();
        appendLine(csv, List.of("状态", "授权范围", "路由编码", "路由名称", "目的地", "别名",
                "时效", "里程", "目的地省", "目的地市", "目的地区县", "目的地乡镇", "级别",
                "类型", "承运商", "提供服务", "排序号", "修改人", "修改时间", "创建公司"));
        for (RouteTransferVO row : rows) {
            appendLine(csv, List.of(
                    statusName(row.getStatus()),
                    grantScopeName(row.getGrantScope(), row.getGrantCount()),
                    nullSafe(row.getRouteCode()),
                    nullSafe(row.getRouteName()),
                    destName(row),
                    nullSafe(row.getAlias()),
                    number(row.getTransitHours()),
                    number(row.getMileage()),
                    nullSafe(row.getDestProvinceName()),
                    nullSafe(row.getDestCityName()),
                    nullSafe(row.getDestDistrictName()),
                    nullSafe(row.getDestTownName()),
                    regionLevelName(row.getRegionLevel()),
                    transferTypeName(row.getTransferType()),
                    carrierName(row),
                    serviceName(row),
                    row.getSortOrder() == null ? "" : String.valueOf(row.getSortOrder()),
                    nullSafe(row.getUpdateByName()),
                    time(row.getUpdateTime()),
                    nullSafe(row.getOwnerCompanyName())
            ));
        }
        return withBom(csv.toString());
    }

    /* ---------------- 内部实现 ---------------- */

    private void appendLine(StringBuilder csv, List<String> values) {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                csv.append(',');
            }
            csv.append(escape(values.get(i)));
        }
        csv.append("\r\n");
    }

    private String escape(String value) {
        String text = value == null ? "" : value;
        if (text.contains("\"") || text.contains(",") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    private byte[] withBom(String text) {
        byte[] body = text.getBytes(StandardCharsets.UTF_8);
        byte[] result = new byte[body.length + 3];
        result[0] = (byte) 0xEF;
        result[1] = (byte) 0xBB;
        result[2] = (byte) 0xBF;
        System.arraycopy(body, 0, result, 3, body.length);
        return result;
    }

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }

    private String join(List<String> values) {
        return values == null || values.isEmpty() ? "" : String.join("、", values);
    }

    private String time(LocalDateTime value) {
        return value == null ? "" : value.toString().replace('T', ' ');
    }

    private String number(BigDecimal value) {
        return value == null ? "" : value.stripTrailingZeros().toPlainString();
    }

    private String statusName(Boolean status) {
        return Boolean.TRUE.equals(status) ? "启用" : "停用";
    }

    private String routeCategoryName(Integer code) {
        if (code == null) {
            return "";
        }
        return code == 1 ? "短驳" : "干线";
    }

    /** 目的地列与列表同口径：取最末级区划名，缺失时回落区划全名 */
    private String destName(RouteTransferVO row) {
        return StringUtils.hasText(row.getDestLeafName()) ? row.getDestLeafName()
                : nullSafe(row.getRegionFullName());
    }

    /** 授权范围与列表同口径：全部 / N 家（非总部导出无该字段时留空） */
    private String grantScopeName(String scope, Integer grantCount) {
        if ("ALL".equals(scope)) {
            return "全部";
        }
        if ("COUNT".equals(scope)) {
            return (grantCount == null ? 0 : grantCount) + " 家";
        }
        return "";
    }

    private String regionLevelName(Integer level) {
        if (level == null) {
            return "";
        }
        return switch (level) {
            case 2 -> "市";
            case 3 -> "区县";
            case 4 -> "乡级";
            default -> "";
        };
    }

    private String transferTypeName(Integer type) {
        if (type == null) {
            return "";
        }
        return type == 2 ? "外转" : "直达";
    }

    private String carrierName(RouteTransferVO row) {
        if (StringUtils.hasText(row.getCarrierName())) {
            return row.getCarrierName();
        }
        return Objects.equals(row.getTransferType(), 2) ? "未配置" : "";
    }

    private String serviceName(RouteTransferVO row) {
        boolean pickup = Boolean.TRUE.equals(row.getPickupEnabled());
        boolean delivery = Boolean.TRUE.equals(row.getDeliveryEnabled());
        if (pickup && delivery) {
            return "自提+送货";
        }
        if (pickup) {
            return "自提";
        }
        return delivery ? "送货" : "";
    }

    /** 直接授权列：有直授 / 无直授（与列表口径一致） */
    private String directPermName(UserVO row) {
        int granted = row.getGrantedCount() == null ? 0 : row.getGrantedCount();
        int denied = row.getDeniedCount() == null ? 0 : row.getDeniedCount();
        return granted + denied > 0 ? "有直授" : "无直授";
    }
}
