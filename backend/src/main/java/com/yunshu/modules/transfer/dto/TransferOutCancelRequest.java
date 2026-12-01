package com.yunshu.modules.transfer.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** 取消外转（批量，整批原子） */
@Data
public class TransferOutCancelRequest {

    @NotEmpty(message = "请至少选择一条运单")
    private List<Long> waybillIds;

    @Size(max = 200, message = "取消原因不能超过200个字符")
    private String reason;
}
