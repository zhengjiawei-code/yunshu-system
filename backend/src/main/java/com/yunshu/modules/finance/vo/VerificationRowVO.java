package com.yunshu.modules.finance.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 核销列表行（一行 = 一张来源单据） */
@Data
public class VerificationRowVO {

    private Long id;

    /** 1运单 2车次 3子车次 */
    private Integer sourceType;

    private String sourceNo;

    /** 落货费返回车次号 */
    private String relatedNo;

    /** 客户 / 车次名称 / 目的网点 */
    private String sourceName;

    /** 发货人：仅运单来源有值，车次/子车次为 null */
    private String senderName;

    private Integer statusCode;

    /** 来源单据归属机构：运单=开单网点，车次=车次机构，子车次=子车次机构（与账单机构一致） */
    private Long deptId;

    private String deptName;

    /** 运达网点：仅运单来源有值 */
    private String destHubName;

    /** 始发网点：仅车次来源有值 */
    private String originDeptName;

    /** 目的网点：仅车次来源有值，多个子车次用「、」拼接 */
    private String destNames;

    private LocalDateTime createTime;

    private List<FeeAmountVO> fees;

    private BigDecimal amount;

    private BigDecimal verified;

    private BigDecimal pending;

    private BigDecimal remaining;

    private BigDecimal rawAmount;

    /** 费用级核销状态：1无需核销 2未核销 3核销中 4部分核销 5已核销 */
    private Integer verifyStatus;

    private Boolean selectable;

    @Data
    public static class FeeAmountVO {
        private String code;
        private String name;
        private BigDecimal amount;

        public FeeAmountVO() {
        }

        public FeeAmountVO(String code, String name, BigDecimal amount) {
            this.code = code;
            this.name = name;
            this.amount = amount;
        }
    }
}
