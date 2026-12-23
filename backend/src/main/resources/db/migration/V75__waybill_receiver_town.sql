-- 运单收货乡镇：开单/改单保存收货地址解析或手选的四级乡镇（可选，名称由服务端按区划表派生）
ALTER TABLE `biz_waybill`
  ADD COLUMN `receiver_town_code` VARCHAR(12) NULL DEFAULT NULL COMMENT '收货乡镇行政编码：取自区划表四级，可空' AFTER `receiver_district_name`,
  ADD COLUMN `receiver_town_name` VARCHAR(64) NULL DEFAULT NULL COMMENT '收货乡镇名称快照：如王舍人街道，可空' AFTER `receiver_town_code`;
