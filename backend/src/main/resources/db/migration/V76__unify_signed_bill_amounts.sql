UPDATE biz_verification_bill
SET total_amount = CASE
        WHEN pay_direction = 2 THEN -ABS(net_amount)
        WHEN pay_direction = 3 THEN 0
        ELSE ABS(net_amount)
    END,
    net_amount = CASE
        WHEN pay_direction = 2 THEN -ABS(net_amount)
        WHEN pay_direction = 3 THEN 0
        ELSE ABS(net_amount)
    END
WHERE pay_direction IN (1, 2, 3);

UPDATE biz_verification_item i
JOIN biz_verification_bill b ON b.id = i.bill_id
SET i.sign = CASE
        WHEN b.bill_type = 5 THEN i.sign
        WHEN b.pay_direction = 2 THEN IF(i.actual_amount = 0, i.sign, 2)
        WHEN i.actual_amount < 0 THEN 2
        WHEN i.actual_amount > 0 THEN 1
        ELSE i.sign
    END;

UPDATE biz_verification_item i
JOIN biz_verification_bill b ON b.id = i.bill_id
SET i.actual_amount = CASE
        WHEN b.bill_type = 5 THEN IF(i.sign = 2, -ABS(i.actual_amount), ABS(i.actual_amount))
        WHEN i.sign = 2 THEN -ABS(i.actual_amount)
        ELSE ABS(i.actual_amount)
    END;

UPDATE biz_verification_settle s
JOIN biz_verification_bill b ON b.id = s.bill_id
SET s.settle_amount = b.total_amount
WHERE s.settle_amount <> b.total_amount;

UPDATE biz_verification_oplog o
JOIN biz_verification_bill b ON b.id = o.bill_id
SET o.amount = b.total_amount,
    o.bill_total = b.total_amount
WHERE o.amount <> b.total_amount OR o.bill_total IS NULL OR o.bill_total <> b.total_amount;

ALTER TABLE biz_verification_bill
    MODIFY COLUMN total_amount DECIMAL(14,2) NOT NULL COMMENT '账单金额（带符号：收款为正、付款为负）',
    MODIFY COLUMN net_amount DECIMAL(14,2) NOT NULL DEFAULT 0.00 COMMENT '账单净额（带符号：收款为正、付款为负）';

ALTER TABLE biz_verification_item
    MODIFY COLUMN fee_amount DECIMAL(14,2) NOT NULL COMMENT '费用原额快照（正数）',
    MODIFY COLUMN actual_amount DECIMAL(14,2) NOT NULL COMMENT '本次实际核销/对账金额（带符号：加项为正、减项为负）',
    MODIFY COLUMN sign TINYINT NOT NULL DEFAULT 1 COMMENT '1加项(正金额) 2减项(负金额)';

ALTER TABLE biz_verification_settle
    MODIFY COLUMN settle_amount DECIMAL(14,2) NOT NULL COMMENT '本次结算金额（带符号：收款为正、付款为负）';

ALTER TABLE biz_verification_oplog
    MODIFY COLUMN amount DECIMAL(14,2) NOT NULL COMMENT '本次涉及金额（带符号）',
    MODIFY COLUMN bill_total DECIMAL(14,2) NULL COMMENT '动作时账单金额快照（带符号）';
