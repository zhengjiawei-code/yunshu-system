package com.yunshu.modules.transfer.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** 新建/修改外转请求（批次级承运商 + 逐票费用） */
@Data
public class TransferOutSaveRequest {

    /** 选中的全部运单；用于识别已有有效记录而跳过的票，可省略（默认取 items 中的运单） */
    private List<Long> waybillIds;

    @NotNull(message = "请选择承运商")
    private Long carrierId;

    @Size(max = 32, message = "承运商联系人不能超过32个字符")
    private String carrierContact;

    @Size(max = 20, message = "承运商电话不能超过20个字符")
    private String carrierPhone;

    /** 转出时间，yyyy-MM-dd HH:mm:ss；为空取当前时间 */
    private String transferTime;

    @Valid
    private List<TransferOutItemRequest> items;
}
