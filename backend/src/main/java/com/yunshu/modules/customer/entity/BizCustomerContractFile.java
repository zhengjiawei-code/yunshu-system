package com.yunshu.modules.customer.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 客户月结合同附件，对应 biz_customer_contract_file；DB 只存相对路径 */
@Data
@TableName("biz_customer_contract_file")
public class BizCustomerContractFile {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long customerId;

    private String originalName;

    private String relativePath;

    private String contentType;

    private Long fileSize;

    private Long uploadBy;

    private Long deptId;

    private LocalDateTime createTime;

    @TableLogic
    private Integer deleted;
}
