UPDATE biz_verification_item i
JOIN biz_verification_bill b ON b.id = i.bill_id
SET i.sign = 1
WHERE b.bill_type <> 5 AND b.pay_direction = 2 AND i.sign = 2;

UPDATE biz_verification_item
SET actual_amount = ABS(actual_amount)
WHERE actual_amount < 0;

ALTER TABLE biz_verification_item
    MODIFY COLUMN actual_amount DECIMAL(14,2) NOT NULL COMMENT '本次实际核销/对账金额（正值）',
    MODIFY COLUMN sign TINYINT NOT NULL DEFAULT 1 COMMENT '1加项 2减项（费用金额均为正值，按本字段参与计算）';
