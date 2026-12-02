package com.yunshu.modules.customer.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class CustomerContractVO {

    private Long id;

    private String originalName;

    private String contentType;

    private Long fileSize;

    private LocalDateTime createTime;
}
