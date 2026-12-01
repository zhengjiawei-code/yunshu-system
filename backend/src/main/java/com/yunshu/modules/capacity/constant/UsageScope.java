package com.yunshu.modules.capacity.constant;

/**
 * 使用范围：1 全部 / 2 本机构 / 3 本机构及下级 / 4 自定义机构。
 */
public final class UsageScope {

    public static final int ALL = 1;

    public static final int OWN = 2;

    public static final int SUBTREE = 3;

    public static final int CUSTOM = 4;

    private UsageScope() {
    }

    public static boolean isValid(Integer value) {
        return value != null && value >= ALL && value <= CUSTOM;
    }

    public static String labelOf(Integer value) {
        if (value == null) {
            return null;
        }
        return switch (value) {
            case ALL -> "全部";
            case OWN -> "本机构";
            case SUBTREE -> "本机构及下级";
            case CUSTOM -> "自定义机构";
            default -> null;
        };
    }
}
