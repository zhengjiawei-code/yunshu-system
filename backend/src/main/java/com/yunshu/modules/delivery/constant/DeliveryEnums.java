package com.yunshu.modules.delivery.constant;

import java.util.Arrays;

/**
 * 货物派送枚举：送货类型、任务状态、明细状态、运单派送状态。
 * 码值固定，前端 types/delivery.ts 与之同口径，禁止在页面内另写文案。
 */
public final class DeliveryEnums {

    private DeliveryEnums() {
    }

    /** 送货类型（派送任务登记，必填） */
    public enum DeliveryType {
        SPECIAL(1, "专车配送"),
        SHARED(2, "拼车配送");

        private final int code;
        private final String label;

        DeliveryType(int code, String label) {
            this.code = code;
            this.label = label;
        }

        public int getCode() {
            return code;
        }

        public String getLabel() {
            return label;
        }

        public static boolean isValid(Integer code) {
            return code != null && Arrays.stream(values()).anyMatch(item -> item.code == code);
        }

        public static String labelOf(Integer code) {
            return Arrays.stream(values())
                    .filter(item -> item.code == (code == null ? -1 : code))
                    .map(DeliveryType::getLabel)
                    .findFirst()
                    .orElse(null);
        }
    }

    /** 派送任务状态：无指派环节，仅派送中/派送完成/已取消 */
    public enum TaskStatus {
        SHIPPING(2, "派送中"),
        FINISHED(3, "派送完成"),
        CANCELLED(9, "已取消");

        private final int code;
        private final String label;

        TaskStatus(int code, String label) {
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
                    .map(TaskStatus::getLabel)
                    .findFirst()
                    .orElse(null);
        }
    }

    /** 派送明细状态 */
    public enum ItemStatus {
        SHIPPING(0, "派送中"),
        SIGNED(1, "已签收"),
        CANCELLED(9, "已取消");

        private final int code;
        private final String label;

        ItemStatus(int code, String label) {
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
                    .map(ItemStatus::getLabel)
                    .findFirst()
                    .orElse(null);
        }
    }

    /** 运单派送状态（biz_waybill.dispatch_status） */
    public enum DispatchStatus {
        WAITING(0, "待派送"),
        SHIPPING(2, "派送中"),
        FINISHED(3, "派送完成");

        private final int code;
        private final String label;

        DispatchStatus(int code, String label) {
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
                    .map(DispatchStatus::getLabel)
                    .findFirst()
                    .orElse(null);
        }
    }
}
