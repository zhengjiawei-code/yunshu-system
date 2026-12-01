package com.yunshu.modules.transfer.vo;

import lombok.Data;

import java.util.List;

/** 批量转出结果：成功票数 + 跳过清单 + 失败清单 */
@Data
public class TransferOutResultVO {

    private int successCount;

    private List<TransferOutSkippedVO> skipped;

    private List<TransferOutSkippedVO> failed;
}
