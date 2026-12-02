package com.yunshu.modules.customer.service;

import com.yunshu.common.exception.BizException;
import com.yunshu.modules.customer.mapper.BizCustomerNoSeqMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * 客户编码：KH + yyyyMMdd + 4位日内流水。
 * 通过 biz_customer_no_seq 行锁分配，必须与客户插入在同一事务内。
 */
@Service
@RequiredArgsConstructor
public class CustomerNoGenerator {

    private static final DateTimeFormatter DAY = DateTimeFormatter.BASIC_ISO_DATE;

    private final BizCustomerNoSeqMapper seqMapper;

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public String next() {
        LocalDate today = LocalDate.now();
        seqMapper.insertIfAbsent(today);
        Integer current = seqMapper.lockCurrent(today);
        if (current == null) {
            throw new BizException(500, "客户编码流水初始化失败，请重试");
        }
        seqMapper.increment(today);
        int next = current + 1;
        return "KH" + today.format(DAY) + String.format("%04d", next);
    }
}
