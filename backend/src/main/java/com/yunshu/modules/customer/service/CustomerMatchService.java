package com.yunshu.modules.customer.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yunshu.common.datascope.DataScopeContext;
import com.yunshu.modules.customer.entity.BizCustomer;
import com.yunshu.modules.customer.entity.BizCustomerSender;
import com.yunshu.modules.customer.mapper.BizCustomerMapper;
import com.yunshu.modules.customer.mapper.BizCustomerSenderMapper;
import com.yunshu.modules.customer.vo.CustomerMatchVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 开单页客户反查：发货人或发货电话任一命中即可，返回全部可用客户。
 * 一个发货人可绑定多个客户，因此多候选时前端必须让用户按客户名称选择，不能自动取第一条。
 */
@Service
@RequiredArgsConstructor
public class CustomerMatchService {

    private final BizCustomerMapper customerMapper;
    private final BizCustomerSenderMapper senderMapper;
    private final CustomerScopeService scopeService;
    private final CustomerCreditService creditService;

    public CustomerMatchVO match(String senderName, String senderPhone) {
        DataScopeContext context = scopeService.requireLogin();
        CustomerMatchVO result = new CustomerMatchVO();
        result.setCandidates(List.of());
        result.setMatched(false);
        String name = StringUtils.hasText(senderName) ? senderName.trim() : null;
        String phone = StringUtils.hasText(senderPhone) ? senderPhone.trim() : null;
        if (name == null && phone == null) {
            return result;
        }

        LambdaQueryWrapper<BizCustomerSender> senderQuery = Wrappers.lambdaQuery();
        senderQuery.eq(BizCustomerSender::getStatus, 1);
        if (phone != null) {
            senderQuery.eq(BizCustomerSender::getSenderPhone, phone);
        } else {
            senderQuery.eq(BizCustomerSender::getSenderName, name);
        }
        List<BizCustomerSender> senderRows = senderMapper.selectList(senderQuery);
        Map<Long, BizCustomerSender> primarySenders = new HashMap<>();
        Set<Long> ids = new LinkedHashSet<>();
        for (BizCustomerSender row : senderRows) {
            ids.add(row.getCustomerId());
            primarySenders.putIfAbsent(row.getCustomerId(), row);
        }

        // 兼容历史客户：没有发货人子表数据时，用客户名称/电话兜底
        if (ids.isEmpty()) {
            LambdaQueryWrapper<BizCustomer> customerQuery = Wrappers.lambdaQuery();
            if (phone != null) {
                customerQuery.eq(BizCustomer::getContactPhone, phone);
            } else {
                customerQuery.eq(BizCustomer::getCustomerName, name);
            }
            customerQuery.last("LIMIT 50");
            customerMapper.selectList(customerQuery).forEach(item -> ids.add(item.getId()));
        }
        if (ids.isEmpty()) {
            return result;
        }

        List<BizCustomer> customers = customerMapper.selectBatchIds(ids);
        List<CustomerMatchVO.Item> items = new ArrayList<>();
        for (BizCustomer customer : customers) {
            if (!Integer.valueOf(1).equals(customer.getStatus()) || !scopeService.canUse(customer, context)) {
                continue;
            }
            CustomerMatchVO.Item item = new CustomerMatchVO.Item();
            item.setId(customer.getId());
            item.setCustomerCode(customer.getCustomerCode());
            item.setCustomerName(customer.getCustomerName());
            item.setContactPhone(customer.getContactPhone());
            item.setAddress(customer.getAddress());
            item.setCustomerNature(customer.getCustomerNature());
            item.setMonthlyAllowed(customer.getMonthlyAllowed());
            item.setSigned(customer.getSigned());
            item.setCreditLimit(customer.getCreditLimit());
            var credit = creditService.credit(customer);
            item.setCreditUsed(credit.getUsed());
            item.setCreditUnlimited(credit.getUnlimited());
            BizCustomerSender sender = primarySenders.get(customer.getId());
            item.setPrimarySenderName(sender == null ? customer.getContactName() : sender.getSenderName());
            item.setPrimarySenderPhone(sender == null ? customer.getContactPhone() : sender.getSenderPhone());
            items.add(item);
        }
        result.setCandidates(items);
        result.setMatched(items.size() == 1);
        return result;
    }
}
