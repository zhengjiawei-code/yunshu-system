-- 费用类型排序重排 + 三个预留成本项
-- 口径：收入 1-4（代码虚拟行），成本 5-23，代收/代付后续顺延；fee_code 不变

-- 1. 现有 16 个成本项标记为系统内置，并按“收入→成本→代收→代付”重排成本段
UPDATE `sys_fee_type`
SET `is_builtin` = 1,
    `sort_order` = CASE `fee_code`
      WHEN 'FEE0010' THEN 5
      WHEN 'FEE0011' THEN 6
      WHEN 'FEE0012' THEN 7
      WHEN 'FEE0013' THEN 8
      WHEN 'FEE0014' THEN 9
      WHEN 'FEE0015' THEN 10
      WHEN 'FEE0016' THEN 11
      WHEN 'FEE0017' THEN 12
      WHEN 'FEE0018' THEN 13
      WHEN 'FEE0019' THEN 14
      WHEN 'FEE0020' THEN 15
      WHEN 'FEE0021' THEN 16
      WHEN 'FEE0022' THEN 17
      WHEN 'FEE0023' THEN 19
      WHEN 'FEE0024' THEN 22
      WHEN 'FEE0025' THEN 23
    END
WHERE `fee_code` IN (
  'FEE0010','FEE0011','FEE0012','FEE0013','FEE0014','FEE0015',
  'FEE0016','FEE0017','FEE0018','FEE0019','FEE0020','FEE0021',
  'FEE0022','FEE0023','FEE0024','FEE0025'
);

-- 2. 清理联调测试行，释放 FEE0026 编码
DELETE FROM `sys_fee_type`
WHERE `fee_code` = 'FEE0026'
  AND `fee_name` = '临时测试费用-勿用'
  AND `is_builtin` = 0;

-- 3. 新增三个预留成本项（停用、参与毛利、字段预留）
INSERT INTO `sys_fee_type`
(`fee_code`,`fee_name`,`fee_category`,`enabled`,`profit_enabled`,`profit_direction`,
 `source_field`,`sort_order`,`remark`,`dept_id`,`is_builtin`) VALUES
('FEE0026','派送其他费',2,0,1,2,'biz_trip.total_delivery_other_fee',18,'本期停用，字段预留',1,1),
('FEE0027','外转送货费',2,0,1,2,'biz_trip.total_transfer_delivery_fee',20,'本期停用，字段预留',1,1),
('FEE0028','外转其他费',2,0,1,2,'biz_trip.total_transfer_other_fee',21,'本期停用，字段预留',1,1);
