package com.yunshu.modules.signature.constant;

import java.util.Arrays;
import java.util.List;

/** 签收管理枚举：可签收状态、取消申请审批状态。 */
public final class SignatureEnums {

    private SignatureEnums() {
    }

    /** 待签收三类状态：到站待提 / 到站待送 / 到站待转（与 luohuo 4/7/8 同口径） */
    public static final List<Integer> SIGNABLE_STATUS = List.of(100, 110, 120);

    public static final int ARRIVED_WAIT_PICKUP = 100;
    public static final int ARRIVED_WAIT_DELIVERY = 110;
    public static final int ARRIVED_WAIT_TRANSFER = 120;
    public static final int SIGNED = 130;

    /** 取消申请审批状态 */
    public enum ApproveStatus {
        PENDING(0, "取消审批中"),
        APPROVED(1, "已通过"),
        REJECTED(2, "已驳回"),
        REVOKED(3, "已撤销");

        private final int code;
        private final String label;

        ApproveStatus(int code, String label) {
            this.code = code;
            this.label = label;
        }

        public int getCode() {
            return code;
        }

        public String getLabel() {
            return label;
        }

        public static String labelOf(Integer code) {
            return Arrays.stream(values())
                    .filter(item -> item.code == (code == null ? -1 : code))
                    .map(ApproveStatus::getLabel)
                    .findFirst()
                    .orElse(null);
        }
    }
}
