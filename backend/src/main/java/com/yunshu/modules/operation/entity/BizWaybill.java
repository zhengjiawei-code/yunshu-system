package com.yunshu.modules.operation.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 运单主表，对应 biz_waybill（母单与子单同表）。
 * 派生金额一律由服务端 WaybillAmountCalculator 计算后写入，客户端传值不落库。
 */
@Data
@TableName("biz_waybill")
public class BizWaybill {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String waybillNo;

    private String relatedNo;

    private String preOrderNo;

    private Long parentId;

    private String parentNo;

    /** 0=母单 1=子单 */
    private Integer isChild;

    private Integer childSeq;

    /** 10待揽收 20已揽收 25已拆单 30已装车 40运输中 50已到达 55部分到达 60已签收 70异常 90已作废 */
    private Integer status;

    @TableField(fill = FieldFill.INSERT)
    private Long deptId;

    private String deptName;

    /** 所属分公司ID：开单时取始发网点(dept_id)上溯最近的 sys_dept.dept_type=2；上溯到总部为1；解析失败为NULL */
    private Long companyDeptId;

    /** 所属分公司名称快照：开单时写入，公司改名不回溯 */
    private String companyName;

    private Long salesId;

    private String salesName;

    /** 业务员主数据ID：biz_salesperson.id；客户+线路命中绑定时写入，手填业务员为空 */
    private Long salespersonId;

    /** 1=整车 2=零担 */
    private Integer bizType;

    private String destProvinceCode;

    private String destProvinceName;

    private String destCityCode;

    private String destCityName;

    private String destDistrictCode;

    private String destDistrictName;

    private String destName;

    private Long originHubId;

    private String originHubName;

    private Long destHubId;

    private String destHubName;

    /** 当前库存网点ID（v1.3 配载定位） */
    private Long currentHubId;

    /** 当前库存网点名称快照 */
    private String currentHubName;

    /** 已完成路由节点段序号，0=仍在始发网点 */
    private Integer currentNodeSeq;

    /** 库存落入当前网点时间 */
    private LocalDateTime inventoryTime;

    /** 0待配载 1已配载 2已发车 3已到站 4已卸车 */
    private Integer loadStatus;

    private String routeName;

    private Integer routeNodeCount;

    /** 1=直达 2=外转 */
    private Integer routeEndType;

    private Long customerId;

    private String customerName;

    private String customerPhone;

    private String senderName;

    private String senderPhone;

    private String senderCompany;

    private String senderAddress;

    private String receiverName;

    private String receiverPhone;

    private String receiverCompany;

    private String receiverProvinceCode;

    private String receiverProvinceName;

    private String receiverCityCode;

    private String receiverCityName;

    private String receiverDistrictCode;

    private String receiverDistrictName;

    private String receiverTownCode;

    private String receiverTownName;

    private String receiverAddress;

    private String goodsName;

    private String goodsType;

    private String packageType;

    private Integer quantity;

    private BigDecimal weight;

    private BigDecimal volume;

    private String goodsRemark;

    /** 1现付 2到付 3月结 4回付 5多笔付 */
    private Integer payMethod;

    private BigDecimal freightFee;

    private BigDecimal deliveryFee;

    private BigDecimal pickupFee;

    private BigDecimal otherFee;

    private BigDecimal receiptFee;

    private BigDecimal makeBillFee;

    private BigDecimal insuranceFee;

    private BigDecimal declaredValue;

    private BigDecimal totalFee;

    private BigDecimal prepaidFee;

    private BigDecimal collectFee;

    private BigDecimal monthlyFee;

    private BigDecimal returnFee;

    private BigDecimal cashBack;

    private BigDecimal oweBack;

    private BigDecimal rebateTotal;

    private BigDecimal validFreight;

    /** 落货分成合计（元）：各车次该票分成之和，V72 建列；仅列表展示与回退取数用 */
    private BigDecimal landingShareTotal;

    /** 已计算落货分成的车次数：0=未计算，>1=一票多车 */
    private Integer landingShareCalcCnt;

    /** 1=送货，2=自提，3=大车直送（不受线路服务能力限制） */
    private Integer deliveryMethod;

    private BigDecimal codAmount;

    private String payeeName;

    private String bankName;

    private String bankCardNo;

    private Integer needReceipt;

    private Integer receiptCount;

    private Integer waitNotice;

    /** 签收人：提货/派送/外转签收统一回写到运单，列表免三表 join */
    private String signName;

    /** 签收时间：提货/派送/外转签收统一回写 */
    private LocalDateTime signTime;

    /** 签收前状态：100到站待提 / 110到站待送 / 120到站待转 */
    private Integer signBeforeStatus;

    private String remark;

    /** 派送状态：0=待派送 2=派送中 3=派送完成 */
    private Integer dispatchStatus;

    /** 送货类型：1=专车配送 2=拼车配送（派送任务登记） */
    private Integer deliveryType;

    /** 送货车型（派送任务登记） */
    private String deliveryVehicleType;

    /** 送货备注（派送任务登记，运单级） */
    private String deliveryRemark;

    /** 外转状态：0=待转出 2=已转出 3=已签收 */
    private Integer transferStatus;

    @TableField(fill = FieldFill.INSERT)
    private Long createBy;

    private String createByName;

    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updateBy;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;

    /** 客户提货列表派生字段：应收合计 = 到付运费 + 代收货款，非库表列 */
    @TableField(exist = false)
    private BigDecimal totalReceivable;

    /** 客户提货列表派生字段：到站时间，取运单最近一段车次目的网点的实际到站时间，非库表列 */
    @TableField(exist = false)
    private LocalDateTime arriveTime;

    /** 派送列表派生字段：派送费（取自 biz_waybill_fee FEE0022），非库表列 */
    @TableField(exist = false)
    private BigDecimal dispatchFee;

    /** 派送列表派生字段：派送其他费（取自 biz_waybill_fee FEE0026），非库表列 */
    @TableField(exist = false)
    private BigDecimal dispatchOtherFee;

    /** 运单列表派生字段：外转费（取自 biz_waybill_fee FEE0023），非库表列 */
    @TableField(exist = false)
    private BigDecimal transferFee;

    /** 运单列表派生字段：外转送货费（取自 biz_waybill_fee FEE0027），非库表列 */
    @TableField(exist = false)
    private BigDecimal transferDeliveryFee;

    /** 外转列表派生字段：承运商名称快照（取自 biz_transfer_record），非库表列 */
    @TableField(exist = false)
    private String carrierName;

    /** 外转列表派生字段：承运商联系人快照，非库表列 */
    @TableField(exist = false)
    private String carrierContact;

    /** 外转列表派生字段：承运商电话快照，非库表列 */
    @TableField(exist = false)
    private String carrierPhone;

    /** 外转列表派生字段：外转单号，非库表列 */
    @TableField(exist = false)
    private String transferNo;

    /** 外转列表派生字段：转出时间，非库表列 */
    @TableField(exist = false)
    private LocalDateTime transferTime;

    /** 外转列表派生字段：外转备注，非库表列 */
    @TableField(exist = false)
    private String transferRemark;

    /** 外转列表派生字段：外转记录状态 0=已转出 1=已签收，非库表列 */
    @TableField(exist = false)
    private Integer recordStatus;

    /** 派送列表派生字段：所属派送任务，非库表列 */
    @TableField(exist = false)
    private Long dispatchId;

    /** 派送列表派生字段：派送任务状态，非库表列 */
    @TableField(exist = false)
    private Integer taskStatus;

    /** 派送列表派生字段：配送车辆，非库表列 */
    @TableField(exist = false)
    private String vehicleNo;

    /** 派送列表派生字段：配送司机，非库表列 */
    @TableField(exist = false)
    private String driverName;

    /** 派送列表派生字段：司机电话，非库表列 */
    @TableField(exist = false)
    private String driverPhone;

    /** 派送列表派生字段：派送明细状态，非库表列 */
    @TableField(exist = false)
    private Integer itemStatus;

    /** 列表派生字段：有效子单数，非库表列 */
    @TableField(exist = false)
    private Integer childCount;

    /** 列表派生字段：是否存在子单，非库表列 */
    @TableField(exist = false)
    private Boolean hasChildren;

    /**
     * 列表/详情派生字段：已拆母单按全部有效子单最落后进度显示的聚合状态，
     * 读取时计算、不回写库；前端展示与导出使用，业务判断仍用 status
     */
    @TableField(exist = false)
    private Integer displayStatus;

    /* 列表派生字段：车次费用分摊（母单含未作废子单汇总，非库表列） */

    @TableField(exist = false)
    private BigDecimal tripPrepaidTransportFee;

    @TableField(exist = false)
    private BigDecimal tripReturnTransportFee;

    @TableField(exist = false)
    private BigDecimal tripArrivalTransportFee;

    @TableField(exist = false)
    private BigDecimal tripPrepaidOilCardFee;

    @TableField(exist = false)
    private BigDecimal tripWholeInsuranceFee;

    @TableField(exist = false)
    private BigDecimal tripWholeWeighingFee;

    @TableField(exist = false)
    private BigDecimal tripBulkLoadFee;

    @TableField(exist = false)
    private BigDecimal tripBulkUnloadFee;

    @TableField(exist = false)
    private BigDecimal tripArrivalUnloadFee;

    @TableField(exist = false)
    private BigDecimal tripArrivalOtherFee;
}
