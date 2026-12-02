-- 客户管理 V54：取消客户名称唯一约束（家伟 2026-12-02 修正）
-- 背景：存在大量真实重名客户，同名不同电话应作为不同客户分别建档。
-- 保留：客户编码唯一 uk_customer_code、客户电话全系统唯一 uk_customer_active_phone。
-- 本迁移只改索引/生成列，不动任何客户业务数据。
SET NAMES utf8mb4;

ALTER TABLE `biz_customer` DROP INDEX `uk_customer_active_name`;
ALTER TABLE `biz_customer` DROP COLUMN `active_name_key`;
