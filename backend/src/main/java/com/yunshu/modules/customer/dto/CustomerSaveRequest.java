package com.yunshu.modules.customer.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** 客户新增/编辑请求：客户编码由服务端生成，客户端传值忽略 */
@Data
public class CustomerSaveRequest {

    @NotBlank(message = "请输入客户名称")
    @Size(max = 100, message = "客户名称不能超过 100 个字符")
    private String customerName;

    @NotNull(message = "请选择客户性质")
    private Integer customerNature;

    @NotNull(message = "请选择客户类型")
    private Integer customerType;

    @NotNull(message = "请选择会员等级")
    private Integer memberLevel;

    @Size(max = 128, message = "公司名称不能超过 128 个字符")
    private String companyName;

    private Long deptId;

    @NotNull(message = "请选择使用范围")
    private Integer useScope;

    private List<Long> useDeptIds;

    private BigDecimal creditLimit;

    @Size(max = 100, message = "客户邮箱不能超过 100 个字符")
    private String email;

    @Size(max = 50, message = "客户联系人不能超过 50 个字符")
    private String contactName;

    @NotBlank(message = "请输入客户电话")
    @Size(max = 20, message = "客户电话不能超过 20 个字符")
    private String contactPhone;

    @Size(max = 200, message = "客户地址不能超过 200 个字符")
    private String address;

    @Valid
    @NotNull(message = "请至少维护一个发货人")
    private List<SenderItem> senders;

    private Integer monthlyAllowed;

    private Integer monthlyPeriod;

    private Integer signed;

    private LocalDate signTime;

    private LocalDate contractValidFrom;

    private LocalDate contractValidTo;

    @Valid
    private List<SalespersonItem> salespersons;

    private Integer status;

    @Size(max = 500, message = "备注不能超过 500 个字符")
    private String remark;

    @Data
    public static class SenderItem {

        private Long id;

        @NotBlank(message = "发货人姓名不能为空")
        @Size(max = 50, message = "发货人姓名不能超过 50 个字符")
        private String senderName;

        @NotBlank(message = "发货人电话不能为空")
        @Size(max = 20, message = "发货人电话不能超过 20 个字符")
        private String senderPhone;

        private Integer isDefault;

        private Integer sortOrder;
    }

    @Data
    public static class SalespersonItem {

        @NotNull(message = "请选择业务员")
        private Long salespersonId;

        /** 1=短驳/干线 2=外转/直达；与 routeId 同时为空表示不限线路 */
        private Integer routeScope;

        private Long routeId;

        private Integer sortOrder;
    }
}
