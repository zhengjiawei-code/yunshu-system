package com.yunshu.modules.transfer.constant;

import java.util.Arrays;

/**
 * 外转管理枚举：记录状态、运单外转子状态。
 * 码值与前端 types/transferOut.ts 同口径，禁止在页面内另写文案。
 */
public final class TransferEnums {

    private TransferEnums() {
    }

    /** 外转记录状态（biz_transfer_record.record_status） */
    public enum RecordStatus {
        TRANSFERRED(0, "已转出"),
        SIGNED(1, "已签收"),
        CANCELLED(9, "已取消");

        private final int code;
        private final String label;

        RecordStatus(int code, String label) {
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
                    .map(RecordStatus::getLabel)
                    .findFirst()
                    .orElse(null);
        }
    }

    /** 运单外转状态（biz_waybill.transfer_status） */
    public enum TransferStatus {
        WAITING(0, "待转出"),
        TRANSFERRED(2, "已转出"),
        SIGNED(3, "已签收");

        private final int code;
        private final String label;

        TransferStatus(int code, String label) {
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
                    .map(TransferStatus::getLabel)
                    .findFirst()
                    .orElse(null);
        }
    }
}
