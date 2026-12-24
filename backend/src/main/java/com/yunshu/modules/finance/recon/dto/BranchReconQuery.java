package com.yunshu.modules.finance.recon.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * 网点对账首页筛选（README §6.1）。
 * 对手方范围固定：dept_type=5 且 settle_mode≠0 的末端网点，由 SQL 内连接保证。
 */
@Data
public class BranchReconQuery {

    /** 运达网点（多选） */
    private List<Long> destDeptIds;

    private String tripNo;

    private String waybillNo;

    /** 到车时间区间 */
    private LocalDateTime arriveFrom;

    private LocalDateTime arriveTo;

    /** 对账状态：1未对账 2对账中 3已对账 4部分对账；空=全部 */
    private Integer reconStatus;

    private int page = 1;

    private int pageSize = 20;

    /** 网点只读视角：强制只看本网点（服务层按登录人机构写入，前端不可传） */
    private Long onlyDestDeptId;

    /** 分公司管理范围（服务层写入，前端不可传） */
    private Set<Long> scopeDeptIds;
}
