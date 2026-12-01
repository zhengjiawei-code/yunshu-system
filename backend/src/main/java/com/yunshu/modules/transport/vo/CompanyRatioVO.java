package com.yunshu.modules.transport.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/** 公司级重泡比列表：总部看全部公司，分公司只看本公司；platformRatio 为平台兜底值。 */
@Data
public class CompanyRatioVO {

    /** 平台兜底值：公司缺配置时回落（sys_config.fee.volume_weight_ratio） */
    private BigDecimal platformRatio;

    /** HQ=总部视角（可看可改全部公司）；COMPANY=分公司视角（仅本公司） */
    private String scopeType;

    /** 当前账号所属公司ID */
    private Long companyId;

    private List<CompanyRow> companies;

    @Data
    public static class CompanyRow {
        private Long companyDeptId;
        private String companyName;
        /** 公司配置值；null 表示未配置 */
        private BigDecimal volumeWeightRatio;
        /** 生效值：公司值>0 用公司值，否则平台兜底 */
        private BigDecimal effectiveRatio;
        /** 当前账号是否可改该公司 */
        private Boolean editable;
    }
}
