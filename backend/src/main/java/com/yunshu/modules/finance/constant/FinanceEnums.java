package com.yunshu.modules.finance.constant;

import java.util.List;
import java.util.Set;

/**
 * 核销 / 账单 / 收支方式枚举与取数口径。
 * 口径来源：2026-12-02/verification-bill-paychannel/verification-design-v1.3.md §3.2、§4。
 */
public final class FinanceEnums {

    private FinanceEnums() {
    }

    /** 收付方向 */
    public static final int DIRECTION_RECEIVE = 1;
    public static final int DIRECTION_PAY = 2;
    public static final int DIRECTION_NONE = 3;

    /** 账单类型 */
    public static final int BILL_TYPE_WAYBILL = 1;
    public static final int BILL_TYPE_TRIP = 2;
    public static final int BILL_TYPE_MANUAL = 3;

    /** 审核状态 */
    public static final int AUDIT_PENDING = 0;
    public static final int AUDIT_PASSED = 1;
    public static final int AUDIT_REJECTED = 2;

    /** 结算状态 */
    public static final int SETTLE_NONE = 0;
    public static final int SETTLE_DONE = 1;

    /** 核销方式：1 人工核销 2 自动核销（在线支付回写） */
    public static final int VERIFY_MODE_MANUAL = 1;
    public static final int VERIFY_MODE_AUTO = 2;

    /** 账单明细来源类型 */
    public static final int SOURCE_WAYBILL = 1;
    public static final int SOURCE_TRIP = 2;
    public static final int SOURCE_TRIP_DEST = 3;

    /** 操作日志动作 */
    public static final int OP_START = 1;
    public static final int OP_AUDIT_PASS = 2;
    public static final int OP_REJECT = 3;
    public static final int OP_CANCEL_AUDIT = 4;
    public static final int OP_SETTLE = 5;
    public static final int OP_CANCEL_SETTLE = 6;
    public static final int OP_REVOKE = 7;

    /** 费用级核销状态 */
    public static final int VERIFY_NONE = 1;
    public static final int VERIFY_UNVERIFIED = 2;
    public static final int VERIFY_PENDING = 3;
    public static final int VERIFY_PARTIAL = 4;
    public static final int VERIFY_DONE = 5;

    /** 单批核销上限（单据数） */
    public static final int MAX_BATCH = 100;

    /**
     * 核销 Tab。codes 顺序即前端费用列顺序；negativeCodes 为减项（仅“全部”Tab 的返款）。
     */
    public enum VerifyTab {
        ALL("全部", "income", "waybill", BILL_TYPE_WAYBILL, 1, DIRECTION_RECEIVE,
                List.of("INC01", "INC02", "INC03", "INC04", "FEE0024", "FEE0025"),
                Set.of("FEE0024", "FEE0025")),
        PREPAID("现付", "income", "waybill", BILL_TYPE_WAYBILL, 1, DIRECTION_RECEIVE,
                List.of("INC01"), Set.of()),
        COLLECT("到付", "income", "waybill", BILL_TYPE_WAYBILL, 1, DIRECTION_RECEIVE,
                List.of("INC02"), Set.of()),
        RETURN("回付", "income", "waybill", BILL_TYPE_WAYBILL, 1, DIRECTION_RECEIVE,
                List.of("INC03"), Set.of()),
        MONTHLY("月结", "income", "waybill", BILL_TYPE_WAYBILL, 1, DIRECTION_RECEIVE,
                List.of("INC04"), Set.of()),
        REBATE("返款", "expense", "waybill", BILL_TYPE_WAYBILL, 2, DIRECTION_PAY,
                List.of("FEE0024", "FEE0025"), Set.of()),
        TRANSPORT("运输费", "expense", "trip", BILL_TYPE_TRIP, 3, DIRECTION_PAY,
                List.of("FEE0010", "FEE0011", "FEE0013"), Set.of()),
        LANDING("落货费", "expense", "dest", BILL_TYPE_TRIP, 4, DIRECTION_PAY,
                List.of("FEE0012", "FEE0019", "FEE0020"), Set.of()),
        TRANSFER("外转费", "expense", "waybill", BILL_TYPE_WAYBILL, 5, DIRECTION_PAY,
                List.of("FEE0023", "FEE0027"), Set.of()),
        DISPATCH("派送费", "expense", "waybill", BILL_TYPE_WAYBILL, 6, DIRECTION_PAY,
                List.of("FEE0022", "FEE0026"), Set.of()),
        COD("代收款", "cod", "waybill", BILL_TYPE_WAYBILL, 7, DIRECTION_RECEIVE,
                List.of("FEE0029"), Set.of());

        private final String label;
        private final String group;
        private final String entity;
        private final int billType;
        private final int businessType;
        private final int direction;
        private final List<String> codes;
        private final Set<String> negativeCodes;

        VerifyTab(String label, String group, String entity, int billType,
                  int businessType, int direction, List<String> codes, Set<String> negativeCodes) {
            this.label = label;
            this.group = group;
            this.entity = entity;
            this.billType = billType;
            this.businessType = businessType;
            this.direction = direction;
            this.codes = codes;
            this.negativeCodes = negativeCodes;
        }

        public String getLabel() {
            return label;
        }

        public String getGroup() {
            return group;
        }

        public String getEntity() {
            return entity;
        }

        public int getBillType() {
            return billType;
        }

        public int getBusinessType() {
            return businessType;
        }

        public int getDirection() {
            return direction;
        }

        public List<String> getCodes() {
            return codes;
        }

        public Set<String> getNegativeCodes() {
            return negativeCodes;
        }

        public int signOf(String feeCode) {
            return negativeCodes.contains(feeCode) ? 2 : 1;
        }

        public static VerifyTab of(String key) {
            for (VerifyTab tab : values()) {
                if (tab.name().equalsIgnoreCase(key)) {
                    return tab;
                }
            }
            return ALL;
        }
    }

    /** 核销方式 → 展示名 */
    public static String verifyModeName(Integer mode) {
        if (mode == null) {
            return "";
        }
        return switch (mode) {
            case VERIFY_MODE_MANUAL -> "人工核销";
            case VERIFY_MODE_AUTO -> "自动核销";
            default -> "";
        };
    }

    /** 费用编码 → 展示名 */
    public static String feeName(String code) {
        return switch (code) {
            case "INC01" -> "现付运费";
            case "INC02" -> "到付运费";
            case "INC03" -> "回付运费";
            case "INC04" -> "月结运费";
            case "FEE0010" -> "现付运输费";
            case "FEE0011" -> "回付运输费";
            case "FEE0012" -> "到站运输费";
            case "FEE0013" -> "现付油卡费";
            case "FEE0019" -> "到站卸车费";
            case "FEE0020" -> "到站其他费";
            case "FEE0022" -> "派送费";
            case "FEE0023" -> "外转费";
            case "FEE0024" -> "现返";
            case "FEE0025" -> "欠返";
            case "FEE0026" -> "派送其他费";
            case "FEE0027" -> "外转送货费";
            case "FEE0029" -> "代收货款";
            default -> code;
        };
    }

    /** 费用编码 → 明细分类：1收入 2成本 3代收 4代付 */
    public static int feeCategory(String code) {
        if (code.startsWith("INC")) {
            return 1;
        }
        return switch (code) {
            case "FEE0029" -> 3;
            case "FEE0024", "FEE0025" -> 4;
            default -> 2;
        };
    }
}
