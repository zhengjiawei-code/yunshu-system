package com.yunshu.common.deptscope;

/**
 * 全项目统一的「使用范围 / 适用范围 / 可见范围」四档枚举。
 *
 * <p>所有带范围配置的模块必须复用本枚举与 {@link DeptScopeResolver} 的判定逻辑，
 * 不允许各模块自定义范围类型或编码。</p>
 */
public enum DeptScopeType {

    /** 全部机构：不受机构树限制 */
    ALL(1, "全部机构"),

    /** 本机构：仅配置人或当前登录人所属机构 */
    SELF(2, "本机构"),

    /** 本机构及下级：按机构树递归包含所有后代 */
    SELF_AND_CHILDREN(3, "本机构及下级"),

    /** 指定机构：由范围明细表配置的机构集合 */
    SPECIFIED(4, "指定机构");

    private final int code;
    private final String label;

    DeptScopeType(int code, String label) {
        this.code = code;
        this.label = label;
    }

    public int getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    /**
     * 存量数据没有范围配置时按「全部机构」处理，保证历史行为不变坏；
     * 新记录由业务层显式写入默认值 {@link #SELF_AND_CHILDREN}。
     */
    public static DeptScopeType fromCode(Integer code) {
        if (code == null) {
            return ALL;
        }
        for (DeptScopeType type : values()) {
            if (type.code == code) {
                return type;
            }
        }
        return ALL;
    }
}
