package com.yunshu.modules.finance.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 账单/结算单号日流水（V49；数据权限豁免，取号专用） */
@Data
@TableName("biz_verification_no_seq")
public class BizVerificationNoSeq {

    private LocalDate seqDate;

    private String prefix;

    private Integer currentVal;

    private LocalDateTime updateTime;
}
