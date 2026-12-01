-- ============================================================================
-- V42 统一费用明细表（家伟 2026-12-01 拍板：费用明细合成一张表，复用 biz_waybill_fee）
-- 说明：
--   1) 本表是唯一费用明细物理表：row_type=1 来源事实、2 分摊结果、3 配载快照
--   2) 旧表 biz_trip_fee / biz_trip_waybill_fee 在迁移期保留，停止写入后再清理
--   3) 业务表金额列降为派生缓存，不再作为录入真值
--   4) 送货模块费用（FEE0022/FEE0026）本次挂起，source=4 仅预留
-- 执行前：停服 → 备份 biz_waybill/biz_trip/biz_trip_dest/biz_trip_waybill/
--         biz_trip_fee/biz_trip_waybill_fee/sys_fee_type/sys_config → 启动 Flyway
-- ============================================================================
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `biz_waybill_fee` (
  `id`                BIGINT          NOT NULL AUTO_INCREMENT COMMENT '主键',
  `row_type`          TINYINT         NOT NULL DEFAULT 1 COMMENT '行类型：1=来源事实 2=分摊结果 3=配载快照',
  `fee_level`         TINYINT         NOT NULL DEFAULT 1 COMMENT '层级：1=运单级 2=车次级 3=子车次级',
  `waybill_id`        BIGINT          NOT NULL DEFAULT 0 COMMENT '运单ID，无关联为0',
  `waybill_no`        VARCHAR(32)     DEFAULT NULL COMMENT '运单号快照',
  `trip_id`           BIGINT          NOT NULL DEFAULT 0 COMMENT '车次ID，无关联为0',
  `trip_dest_id`      BIGINT          NOT NULL DEFAULT 0 COMMENT '子车次ID，无关联为0',
  `trip_waybill_id`   BIGINT          NOT NULL DEFAULT 0 COMMENT '配载明细ID，仅分摊/快照行',
  `parent_fee_id`     BIGINT          NOT NULL DEFAULT 0 COMMENT '分摊行对应的来源事实ID',
  `fee_code`          VARCHAR(16)     NOT NULL COMMENT '科目编码',
  `fee_name`          VARCHAR(64)     NOT NULL COMMENT '科目名称快照',
  `fee_category`      TINYINT         NOT NULL DEFAULT 2 COMMENT '1=收入 2=成本 3=代收 4=代付',
  `amount`            DECIMAL(14,2)   NOT NULL DEFAULT 0.00 COMMENT '金额(元)',
  `fee_status`        TINYINT         NOT NULL DEFAULT 1 COMMENT '1=有效 2=已失效',
  `invalid_reason`    VARCHAR(200)    DEFAULT NULL COMMENT '失效原因',
  `profit_enabled`    TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '是否参与毛利',
  `profit_direction`  TINYINT         DEFAULT NULL COMMENT '1=加项 2=减项',
  `alloc_method`      TINYINT         DEFAULT NULL COMMENT '1=重量 2=体积 3=重泡比',
  `basis_value`       DECIMAL(14,3)   NOT NULL DEFAULT 0.000 COMMENT '本票分摊基数',
  `basis_total`       DECIMAL(16,3)   NOT NULL DEFAULT 0.000 COMMENT '分摊基数合计',
  `alloc_ratio`       DECIMAL(12,8)   NOT NULL DEFAULT 0.00000000 COMMENT '分摊比例',
  `sort_order`        INT             NOT NULL DEFAULT 0 COMMENT '展示顺序',
  `source`            TINYINT         NOT NULL DEFAULT 1 COMMENT '1=开单/改单 2=装车配载 3=到站卸车 4=派送(挂起) 5=分摊 6=快照',
  `remark`            VARCHAR(200)    DEFAULT NULL COMMENT '备注',
  `dept_id`           BIGINT          NOT NULL COMMENT '归属机构ID',
  `create_by`         BIGINT          DEFAULT NULL COMMENT '创建人',
  `create_time`       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by`         BIGINT          DEFAULT NULL COMMENT '修改人',
  `update_time`       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  `deleted`           TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除：0=正常 1=已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fee_row` (`row_type`,`fee_code`,`waybill_id`,`trip_id`,`trip_dest_id`,`trip_waybill_id`),
  KEY `idx_waybill` (`waybill_id`,`row_type`,`fee_status`,`deleted`),
  KEY `idx_trip` (`trip_id`,`row_type`,`fee_code`,`fee_status`,`deleted`),
  KEY `idx_dest` (`trip_dest_id`,`fee_code`,`fee_status`,`deleted`),
  KEY `idx_parent` (`parent_fee_id`),
  KEY `idx_dept` (`dept_id`,`fee_code`,`row_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='统一费用明细表：来源事实/分摊结果/配载快照';
