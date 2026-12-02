-- 核销方式：1 人工核销 2 自动核销；存量账单统一按人工核销处理
ALTER TABLE biz_verification_bill
    ADD COLUMN verify_mode TINYINT NOT NULL DEFAULT 1 COMMENT '核销方式：1人工核销 2自动核销' AFTER item_count;
