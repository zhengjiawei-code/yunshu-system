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
        return next(prefix, 4);
    }

    /** 指定日流水位数：收支流水 RE/PY 按方案取 6 位，账单/结算单维持 4 位 */
    public String next(String prefix, int digits) {
        noSeqMapper.allocate(prefix);
        long value = noSeqMapper.lastValue();
        return prefix + LocalDate.now().format(DAY) + String.format("%0" + digits + "d", value);
    }
}
