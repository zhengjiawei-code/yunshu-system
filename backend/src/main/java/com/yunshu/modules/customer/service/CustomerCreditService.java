package com.yunshu.modules.customer.service;

import com.yunshu.common.exception.BizException;
import com.yunshu.modules.customer.entity.BizCustomer;
import com.yunshu.modules.customer.mapper.CustomerCreditMapper;
import com.yunshu.modules.customer.vo.CustomerCreditVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 授信口径（家伟已拍板）：
 * 未结算现付 + 未结算回付 + 未结算月结，超过授信金额则禁止开单；
 * 本单金额计入；核销中（待审核/已审核未结算）仍计入占用；到付不计入；
 * 授信金额为空或 0 表示不受限。
 */
@Service
@RequiredArgsConstructor
public class CustomerCreditService {

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final CustomerCreditMapper creditMapper;

    public BigDecimal used(Long customerId, Long excludeWaybillId) {
        if (customerId == null) {
            return ZERO;
        }
        BigDecimal value = creditMapper.sumUnsettled(customerId, excludeWaybillId);
        return value == null ? ZERO : value;
    }

    public boolean unlimited(BizCustomer customer) {
        return customer == null || customer.getCreditLimit() == null
                || customer.getCreditLimit().compareTo(ZERO) <= 0;
    }

    public CustomerCreditVO credit(BizCustomer customer) {
        CustomerCreditVO vo = new CustomerCreditVO();
        vo.setCustomerId(customer == null ? null : customer.getId());
        vo.setCreditLimit(customer == null ? null : customer.getCreditLimit());
        boolean unlimited = unlimited(customer);
        vo.setUnlimited(unlimited);
        BigDecimal used = used(customer == null ? null : customer.getId(), null);
        vo.setUsed(used);
        vo.setRemaining(unlimited ? null : customer.getCreditLimit().subtract(used).max(ZERO));
        return vo;
    }

    /** 开单/改单统一入口：additional 为本单新增占用（现付+回付+月结） */
    public void assertWithinCredit(BizCustomer customer, BigDecimal additional, Long excludeWaybillId) {
        if (customer == null || unlimited(customer)) {
            return;
        }
        BigDecimal add = additional == null ? ZERO : additional.max(ZERO);
        BigDecimal used = used(customer.getId(), excludeWaybillId);
        BigDecimal projected = used.add(add);
        if (projected.compareTo(customer.getCreditLimit()) > 0) {
            BigDecimal over = projected.subtract(customer.getCreditLimit());
            throw new BizException("客户【" + customer.getCustomerName() + "】授信超额：授信 "
                    + money(customer.getCreditLimit()) + " 元，已用 " + money(used)
                    + " 元，本单新增 " + money(add) + " 元，超出 " + money(over)
                    + " 元，请调整支付方式或先核销欠款");
        }
    }

    /** 月结硬约束：月结授权=否 / 未签约 / 合同过期均禁止月结 */
    public void assertMonthlyAllowed(BizCustomer customer, Integer payMethod, BigDecimal monthlyFee) {
        boolean monthly = Integer.valueOf(3).equals(payMethod)
                || (monthlyFee != null && monthlyFee.compareTo(ZERO) > 0);
        if (!monthly) {
            return;
        }
        if (customer == null) {
            throw new BizException("月结客户不存在，不能月结开单");
        }
        if (!Integer.valueOf(1).equals(customer.getMonthlyAllowed())) {
            throw new BizException("客户【" + customer.getCustomerName() + "】未开通月结授权，不能月结开单");
        }
        if (!Integer.valueOf(1).equals(customer.getSigned())) {
            throw new BizException("客户【" + customer.getCustomerName() + "】月结合同未签约，不能月结开单");
        }
        if (customer.getContractValidTo() != null
                && customer.getContractValidTo().isBefore(LocalDate.now())) {
            throw new BizException("客户【" + customer.getCustomerName() + "】月结合同已过期（有效期至 "
                    + customer.getContractValidTo() + "），请先续签");
        }
    }

    private String money(BigDecimal value) {
        return value == null ? "0.00" : value.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }
}
