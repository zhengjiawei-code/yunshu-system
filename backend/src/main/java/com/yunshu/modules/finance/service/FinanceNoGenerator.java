package com.yunshu.modules.finance.service;

import com.yunshu.modules.finance.mapper.BizVerificationNoSeqMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/** 账单号 SOA / 结算单号 RAB：前缀 + yyyyMMdd + 4 位日内流水 */
@Service
@RequiredArgsConstructor
public class FinanceNoGenerator {

    private static final DateTimeFormatter DAY = DateTimeFormatter.BASIC_ISO_DATE;

    private final BizVerificationNoSeqMapper noSeqMapper;

    /** 必须在发起/结算事务内调用，保证单号与业务写入同事务 */
    public String next(String prefix) {
        noSeqMapper.allocate(prefix);
        long value = noSeqMapper.lastValue();
        return prefix + LocalDate.now().format(DAY) + String.format("%04d", value);
    }
}
