# 客户管理模块设计方案 v1.2（已开发中）

> 状态：DDL V52-V54 已执行，开发进行中。
> 决策：2026-12-02 家伟拍板 Q1/Q2/Q4/Q5；同日修正 Q2：**同名不同电话视为不同客户，取消客户名称唯一约束，判重只认电话**；Q3/Q6/Q11 及 Q7-Q10/Q12 按本文建议值默认采纳（见 §12 决策记录）。
> 目标：客户档案 + 发货人 + 业务员 + 月结授权/签约 + 开单自动匹配/自动建档 + 授信拦截。
> 依据：需求原文（2026-12-02）、yunshu 现有表结构与代码、luohuo 可查证实现。
> 文中行号均对应当前仓库实际文件，可直接跳转核对。

---

## 0. 结论摘要（先看这一页）

1. **不新建“客户主表”，扩展现有 `biz_customer`**。现有表只有名称/电话/地址/状态/归属机构，正好是客户档案的骨架；新增客户编码、性质、类型、会员等级、使用范围、授信、月结授权、签约等字段。
2. **发货人必须是独立子表** `biz_customer_sender`。因为一个客户可有多个发货人，且“发货人 + 电话”允许重复、一个发货人可绑定多个客户；开单匹配必须查这张表，而不是查客户名称。
3. **业务员必须独立主数据** `biz_salesperson`，并增加“客户-业务员-线路”绑定（家伟已拍板：绑定放客户维度）。开单时按“命中客户 + 选中线路”自动带出并锁定。
4. **授信口径固定为**：客户名下未作废母单的 `prepaid_fee + return_fee + monthly_fee` 减去这些费用项已“审核通过且已结算”的核销金额。**到付 `collect_fee` 不计入**；`0/空` 为不限。
5. **授信必须绕过数据权限统计**，否则跨机构共用的客户会少算欠款，导致超授信开单。现有核销代码已有 `@InterceptorIgnore(dataPermission = "true")` 先例。
6. **客户“使用范围”直接复用车辆/车型的现成模型**：`1全部 / 2本机构 / 3本机构及下级 / 4指定机构`，指定机构用独立清单表。不要另造一套权限语义。
7. **开单页只做三件事**：发货人/电话触发客户匹配 → 多客户时让用户按“突出显示的客户名称”选择 → 展示授信/月结状态并拦截。未命中时允许正常开单，保存后事务内自动建档。
8. **已拍板的关键口径**：① “所属公司”改名为“公司名称”，存客户自己的公司名（自由文本），个人客户留空；② **客户电话全系统唯一、客户名称允许重复（同名不同电话=不同客户）、自动建档只按电话判重**；③ 业务员-线路绑定放客户维度；④ 授信判断计入本单金额，核销中金额也计入占用。

---

## 1. 需求口径拆解

### 1.1 本期范围
- 客户档案维护（基本信息、授权信息、签约信息）。
- 发货人维护（一个客户多个，不允许为空）。
- 业务员主数据与线路绑定。
- 开单页客户自动匹配、多客户选择、未命中自动建档。
- 授信金额校验与开单拦截。

### 1.2 不在本期范围（除非家伟追加）
- 客户自助端/小程序。
- 月结账单按账期自动生成（本期只记录账期）。
- 合同到期自动提醒、OCR、电子签。
- 客户合并/拆分工具（但迁移时需要人工处理重复数据，见 §10）。

### 1.3 枚举字典（建议值，需确认后冻结）

| 字段 | 码值 |
|---|---|
| 客户性质 `customer_nature` | 1 个人；2 企业 |
| 客户类型 `customer_type` | 1 散户；2 三方；3 厂家；4 项目客户 |
| 会员等级 `member_level` | 0 非会员；1 普通会员；2 VIP会员；3 SVIP会员 |
| 使用范围 `use_scope` | 1 全部；2 本机构；3 本机构及下级；4 指定机构（与车辆 `UsageScope` 完全一致） |
| 月结账期 `monthly_period` | 1 一月一结；2 一月两结；3 二月一结；4 三月一结；5 四月一结 |
| 客户状态 | 1 启用；0 停用（沿用现有 `biz_customer.status`） |

---

## 2. 现状盘点（真实表 / 字段 / 文件）

### 2.1 现有客户表：只是开单辅助表

`biz_customer` 建表见 [V13__operation_waybill.sql](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/resources/db/migration/V13__operation_waybill.sql#L160-L178)：

- 现有字段：`customer_name`、`contact_phone`、`address`、`status`、`remark`、`dept_id`、审计字段、`deleted`。
- 表注释明确写着“不预置信用、等级、结算方式”，所以本期不是推翻，而是扩展。
- 现有唯一性口径是“同一归属机构下应用层校验不重名”，与需求“客户名称/电话不允许重复”不同，需拍板。
- 现有后端实体/匹配/保存：
  - [BizCustomer.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/operation/entity/BizCustomer.java#L13-L47)
  - [CustomerMatchService.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/operation/service/CustomerMatchService.java#L24-L62)：**按发货人姓名精确匹配，电话只做同名消歧**，与需求“输入发货人或发货电话都能加载”不一致。
  - [WaybillService.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/operation/service/WaybillService.java#L1392-L1399)：开单只读匹配，**未命中不建档**，与需求“保存运单后自动保存客户”不一致。

### 2.2 运单表：客户、发货人、业务员、支付拆分都已有落点

`biz_waybill` 见 [V13__operation_waybill.sql](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/resources/db/migration/V13__operation_waybill.sql#L23-L121)：

- 客户：`customer_id`、`customer_name` 快照、`customer_phone` 快照（L52-L54）。
- 发货人：`sender_name`、`sender_phone`、`sender_address`（L55-L57）；`sender_company` 为 V14 追加（[V14](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/resources/db/migration/V14__operation_waybill_goods.sql#L49)）。
- 业务员：`sales_id`（注释“引用系统用户ID”）、`sales_name` 快照（L35-L36）。
- 支付拆分：`pay_method` 1现付/2到付/3月结/4回付/5多笔付（L68）；`prepaid_fee`、`collect_fee`、`monthly_fee`、`return_fee`（L78-L81）。
- 母/子单：`is_child`、`parent_id`（L30-L32），授信统计必须只算母单，避免未来拆单重复计算。
- 作废：`status=90` 已作废（L32）；逻辑删除 `deleted`（L100）。

开单保存现状：[WaybillService.create](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/operation/service/WaybillService.java#L101-L170)：
- L111 先 `resolveCustomer(senderName, senderPhone)`，再写 `customer_id/customer_name/customer_phone`。
- L131-L137 业务员：传 `salesId` 就查 `sys_user` 取姓名，否则落手填 `salesName`。
- L1392-L1399 匹配失败返回 `null`，运单客户字段留空。

请求体现状：[WaybillSaveRequest.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/operation/dto/WaybillSaveRequest.java#L21-L37)：
- 明确注释“刻意不接收客户字段”，只有 `salesId/salesName` 与 `senderName/senderPhone`。
- 要支持“多客户时用户选择”，必须新增 `customerId` 入参并更新该注释。

### 2.3 核销/结算：已有明确的“已结算/未结算”口径

- 账单主表 `biz_verification_bill`：`audit_status` 0待审核/1已审核/2已驳回，`settle_status` 0未结算/1已结算（[V49](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/resources/db/migration/V49__verification_bill_tables.sql#L49-L110)）。
- 账单明细 `biz_verification_item`：`source_type` 1运单、`source_id` 运单ID、`fee_code`、`actual_amount`（[V49](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/resources/db/migration/V49__verification_bill_tables.sql#L115-L161)）。
- 现有口径（与本方案必须一致）：
  - 已核/已结算：`b.audit_status=1 AND b.settle_status=1`（[VerificationQueryService.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/finance/service/VerificationQueryService.java#L495-L511)）。
  - 核销中（在途）：`b.audit_status IN (0,1) AND b.settle_status=0`（同上）。
  - 锁内复算占用：同样两条 CASE（[VerificationSourceMapper.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/finance/mapper/VerificationSourceMapper.java#L53-L64)），且该方法带 `@InterceptorIgnore(dataPermission = "true")`。
- 费用金额真值来源：`INC01=prepaid_fee`、`INC02=collect_fee`、`INC03=return_fee`、`INC04=monthly_fee`（[VerificationService.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/finance/service/VerificationService.java#L290-L303)）。**授信取数必须沿用这个映射，不要改读 `biz_waybill_fee`。**

### 2.4 机构 / 用户 / 线路

- 机构树 `sys_dept`：`dept_type` 1总部/2公司/3部门/4分拨中心/5网点，最多 5 级（[V4](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/resources/db/migration/V4__init_sys_dept.sql#L26-L78)）。
- 用户 `sys_user`：`dept_id` 主机构、`user_type`、`data_scope`（[V6](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/resources/db/migration/V6__init_sys_user.sql#L21-L59)）。
- 当前机构与管理范围：`UserOrgService.current()`、`manageDeptIds()`、`companyOfDept()`（[UserOrgService.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/system/dept/service/UserOrgService.java#L55-L62)、[L90-L117](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/system/dept/service/UserOrgService.java#L90-L117)、[L157-L176](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/system/dept/service/UserOrgService.java#L157-L176)）。
- 线路：`sys_route` 短驳/干线（[V8](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/resources/db/migration/V8__init_carrier_and_route.sql#L30-L64)），`sys_route_transfer` 外转/直达（L66-L95）。开单实际线路是多种 `routeScope:routeId` 组成的链路（[RouteCandidateVO](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/operation/vo/RouteCandidateVO.java#L41-L103)），“业务员按线路”必须先定义匹配哪一段，见问题 Q4。

### 2.5 两个可直接复用的现成先例

1. **使用范围**：车辆/车型已有完整实现。
   - 枚举：[UsageScope.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/capacity/constant/UsageScope.java#L4-L34)（1全部/2本机构/3本机构及下级/4自定义）。
   - 指定机构清单：`sys_vehicle_scope_dept`（[V46](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/resources/db/migration/V46__vehicle_management.sql#L22-L32)）。
   - 判定逻辑：[VehicleScopeService.available](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/capacity/support/VehicleScopeService.java#L88-L116)。
   - 结论：客户使用范围照此实现，语义/交互/校验一致，降低理解和维护成本。

2. **合同附件上传**：车辆证件已有鉴权上传/读取。
   - 落盘：[VehicleFileStorage.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/capacity/support/VehicleFileStorage.java#L20-L75)（jpg/png/pdf，≤10MB，`yunshu.upload.dir`）。
   - 接口：[VehicleFileController.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/capacity/controller/VehicleFileController.java#L26-L64)。
   - 结论：月结合同附件复用同一存储方式，新增客户合同文件表即可，不引入 OSS。

### 2.6 数据权限现状（关键）

- 默认全表过滤、平台表豁免（[DataScopeTables.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/common/datascope/DataScopeTables.java#L16-L53)）。
- 四档：1全部、3本机构、4本机构乃至子树、5仅本人（[DataScopeContext.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/common/datascope/DataScopeContext.java#L14-L31)）；开关已启用（[application.yml](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/resources/application.yml#L57-L61)）。
- 影响：`biz_customer` 若直接参与过滤，`use_scope=全部` 的客户在其他机构会“看不见”；授信统计也会因 `dept_id` 过滤而少算。因此客户域必须**显式可见性 + 授信统计绕过**，不能靠拦截器兜底。

### 2.7 前端现状

- 客户菜单已存在：`1010 客户管理` → `2001 客户档案`，路由 `/customer/archive`，组件 `customer/archive/index`（[V2__init_sys_menu_seed.sql](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/resources/db/migration/V2__init_sys_menu_seed.sql#L43-L44)）。
- 但 `frontend/src/views/customer/` 目录不存在，当前会落到占位页（[menuToRoute.ts](file:///Users/apple/Desktop/君达文件/yunshu-system/frontend/src/router/menuToRoute.ts#L10-L22)）。
- 开单页现状：
  - 业务员是自由文本输入（[create/index.vue](file:///Users/apple/Desktop/君达文件/yunshu-system/frontend/src/views/operation/create/index.vue#L68-L70)）。
  - 客户名称是只读框，只显示“已匹配/—”，多候选时只取第一个（[L207-L218](file:///Users/apple/Desktop/君达文件/yunshu-system/frontend/src/views/operation/create/index.vue#L207-L218)、[L895-L920](file:///Users/apple/Desktop/君达文件/yunshu-system/frontend/src/views/operation/create/index.vue#L895-L920)）。
  - 保存 payload 不含 `customerId`（[L1082-L1093](file:///Users/apple/Desktop/君达文件/yunshu-system/frontend/src/views/operation/create/index.vue#L1082-L1093)）。
- 列表基座：`SmartTable` + `ColumnFilter` + `ColumnSettingTrigger`（照 `system/carrier`、`capacity/vehicleType` 的写法）。

### 2.8 luohuo 参考查证结论

已实际查阅 luohuo 源码，结论：**luohuo 的客户模块只有最简档案，没有本需求的授信、发货人、业务员、合同能力，不能照搬**。

- `sys_customer` 仅：编码、名称、联系人、电话、地址、状态、排序、备注、机构（[02_core_schema.sql](file:///Users/apple/Desktop/君达文件/luohuo-system/backend/database/release/02_core_schema.sql#L11-L32)）。
- 模型同样没有信用/等级/发货人字段（[customer.py](file:///Users/apple/Desktop/君达文件/luohuo-system/backend/app/models/customer.py#L11-L35)）。
- 客户页是标准列表 + 单弹窗，只有基础字段（[system/customer/index.vue](file:///Users/apple/Desktop/君达文件/luohuo-system/frontend/src/views/system/customer/index.vue#L1-L140)）。
- 客户对账复用了 `biz_verification_bill/item`，也没有授信（[customer-reconciliation-ddl.sql](file:///Users/apple/Desktop/君达文件/luohuo-system/design/customer-reconciliation-ddl.sql#L1-L60)）。
- 全库检索 `授信 / credit_limit / 月结账期 / 发货人子表 / 业务员主数据` 均无实现可参考。

**可借鉴的只有两点**：客户编码显示/检索的列表形态；客户与机构绑定的归属思路。业务规则以本方案为准。

---

## 3. 数据模型设计（建议 DDL，未执行）

### 3.1 总览

| 表 | 性质 | 说明 |
|---|---|---|
| `biz_customer` | 扩展现有 | 客户档案主表 |
| `biz_customer_sender` | 新增 | 客户发货人（多行） |
| `biz_customer_use_dept` | 新增 | 使用范围=指定机构时的机构清单 |
| `biz_customer_contract_file` | 新增 | 月结合同附件 |
| `biz_salesperson` | 新增 | 业务员主数据 |
| `biz_customer_salesperson` | 新增 | 客户-业务员-线路绑定（若拍板为客户维度） |
| `biz_customer_no_seq` | 新增 | 客户编码日流水 |
| `biz_waybill` | 扩展 | 新增 `salesperson_id`（已拍板，见 Q11） |

### 3.2 `biz_customer` 扩展字段

保留现有 `customer_name / contact_phone / address / status / remark / dept_id / 审计 / deleted`。

新增：

```sql
ALTER TABLE biz_customer
  ADD COLUMN customer_code      VARCHAR(32)     NULL COMMENT '客户编码：自动生成，全局唯一，创建后不可改' AFTER id,
  ADD COLUMN customer_nature    TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '客户性质：1个人 2企业',
  ADD COLUMN customer_type      TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '客户类型：1散户 2三方 3厂家 4项目客户',
  ADD COLUMN member_level       TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '会员等级：0非会员 1普通 2VIP 3SVIP',
  ADD COLUMN company_name       VARCHAR(128)    NULL COMMENT '公司名称：客户自己的公司名（自由文本）；个人客户为空',
  ADD COLUMN use_scope          TINYINT UNSIGNED NOT NULL DEFAULT 2 COMMENT '使用范围：1全部 2本机构 3本机构及下级 4指定机构',
  ADD COLUMN credit_limit       DECIMAL(14,2)   NULL COMMENT '授信金额；NULL或0=不受限',
  ADD COLUMN email              VARCHAR(100)    NULL COMMENT '客户邮箱',
  ADD COLUMN contact_name       VARCHAR(50)     NULL COMMENT '客户联系人；个人客户默认=客户名称',
  ADD COLUMN monthly_allowed    TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '月结授权：1允许 0不允许',
  ADD COLUMN monthly_period     TINYINT UNSIGNED NULL COMMENT '月结账期：1一月一结 2一月两结 3二月一结 4三月一结 5四月一结',
  ADD COLUMN signed             TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '是否已签约',
  ADD COLUMN sign_time          DATE            NULL COMMENT '签约时间',
  ADD COLUMN contract_valid_from DATE           NULL COMMENT '合同有效期起',
  ADD COLUMN contract_valid_to   DATE           NULL COMMENT '合同有效期止',
  ADD KEY idx_customer_code (customer_code),
  ADD KEY idx_customer_name (customer_name),
  ADD KEY idx_customer_phone (contact_phone);
```

> 现有 `idx_name / idx_phone` 已存在（V13 L174-L175），实际迁移时复用/改名即可，不重复建索引。
> `customer_code` 分两步：先加可空列 → 回填 → 再建唯一索引（见 §10）。

### 3.3 `biz_customer_sender`（发货人，必须非空）

```sql
CREATE TABLE biz_customer_sender (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  customer_id   BIGINT UNSIGNED NOT NULL COMMENT '客户ID',
  sender_name   VARCHAR(50)     NOT NULL COMMENT '发货人姓名',
  sender_phone  VARCHAR(20)     NOT NULL COMMENT '发货人电话',
  is_default    TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '是否默认发货人',
  sort_order    INT             NOT NULL DEFAULT 0,
  status        TINYINT(1)      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  dept_id       BIGINT UNSIGNED NOT NULL COMMENT '客户所属组织快照，审计/权限锚点',
  create_by     BIGINT UNSIGNED NULL,
  create_time   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_by     BIGINT UNSIGNED NULL,
  update_time   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted       TINYINT(1)      NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  KEY idx_sender_customer (customer_id, deleted),
  KEY idx_sender_phone (sender_phone),
  KEY idx_sender_name (sender_name),
  KEY idx_sender_dept (dept_id)
) COMMENT='客户发货人：一个客户多行；发货人+电话允许重复；每个客户至少一行';
```

不建唯一索引：需求明确“发货人和发货电话允许重复”。同一客户内完全相同的行由服务层去重，避免无意义重复。

### 3.4 `biz_customer_use_dept`（指定机构）

```sql
CREATE TABLE biz_customer_use_dept (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  customer_id BIGINT UNSIGNED NOT NULL,
  dept_id     BIGINT UNSIGNED NOT NULL,
  create_by   BIGINT UNSIGNED NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_customer_dept (customer_id, dept_id),
  KEY idx_use_dept (dept_id)
) COMMENT='客户使用范围=指定机构时的机构清单';
```

### 3.5 `biz_customer_contract_file`（月结合同附件）

```sql
CREATE TABLE biz_customer_contract_file (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  customer_id   BIGINT UNSIGNED NOT NULL,
  original_name VARCHAR(255) NOT NULL,
  relative_path VARCHAR(500) NOT NULL COMMENT '相对 yunshu.upload.dir 的路径',
  content_type  VARCHAR(100) NULL,
  file_size     BIGINT UNSIGNED NOT NULL,
  upload_by     BIGINT UNSIGNED NULL,
  dept_id       BIGINT UNSIGNED NOT NULL,
  create_time   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted       TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  KEY idx_contract_customer (customer_id, deleted)
) COMMENT='客户月结合同附件；复用车辆证件相同的落盘与鉴权读取方式';
```

是否保留历史版本见 Q8。建议：本期按“当前合同附件”保存，重新上传覆盖旧附件（逻辑删除旧行），避免过度设计。

### 3.6 `biz_salesperson`（业务员主数据）

```sql
CREATE TABLE biz_salesperson (
  id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  salesperson_name VARCHAR(50) NOT NULL COMMENT '业务员姓名',
  phone            VARCHAR(20) NULL COMMENT '业务员电话',
  dept_id          BIGINT UNSIGNED NOT NULL COMMENT '所属组织',
  status           TINYINT(1) NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  remark           VARCHAR(500) NULL,
  create_by        BIGINT UNSIGNED NULL,
  create_time      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_by        BIGINT UNSIGNED NULL,
  update_time      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted          TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  KEY idx_sales_name (salesperson_name),
  KEY idx_sales_phone (phone),
  KEY idx_sales_dept (dept_id)
) COMMENT='业务员主数据：姓名、电话、所属组织';
```

### 3.7 `biz_customer_salesperson`（客户-业务员-线路绑定）

按“参考图”的交互（业务员列表 + 线路列）设计；已拍板绑定放客户维度，因此本表保留，不再建 `biz_salesperson_route`。

```sql
CREATE TABLE biz_customer_salesperson (
  id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  customer_id    BIGINT UNSIGNED NOT NULL,
  salesperson_id BIGINT UNSIGNED NOT NULL,
  route_scope    TINYINT UNSIGNED NULL COMMENT '1短驳/干线 2外转/直达；NULL=不限线路',
  route_id       BIGINT UNSIGNED NULL COMMENT 'route_scope 对应路由ID',
  route_scope_key TINYINT UNSIGNED AS (IFNULL(route_scope,0)) STORED,
  route_id_key    BIGINT UNSIGNED AS (IFNULL(route_id,0)) STORED,
  sort_order     INT NOT NULL DEFAULT 0,
  status         TINYINT(1) NOT NULL DEFAULT 1,
  dept_id        BIGINT UNSIGNED NOT NULL COMMENT '客户所属组织快照',
  create_by      BIGINT UNSIGNED NULL,
  create_time    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_by      BIGINT UNSIGNED NULL,
  update_time    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted        TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  UNIQUE KEY uk_customer_sales_route (customer_id, salesperson_id, route_scope_key, route_id_key, deleted),
  KEY idx_cs_customer (customer_id, status, deleted),
  KEY idx_cs_sales (salesperson_id)
) COMMENT='客户业务员与线路绑定；route 为空表示不限线路';
```

> MySQL 唯一索引中 NULL 不参与去重，所以用生成列把 NULL 归一为 0，保证“不限线路”也只有一条。

### 3.8 `biz_customer_no_seq`（客户编码流水）

```sql
CREATE TABLE biz_customer_no_seq (
  seq_date    DATE NOT NULL,
  current_val INT UNSIGNED NOT NULL DEFAULT 0,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (seq_date)
) COMMENT='客户编码日流水；数据权限豁免';
```

编码已按 Q3 采纳：`KH + yyyyMMdd + 4位日内流水`（与账单号 `SOA+日期+4位` 风格一致，[FinanceNoGenerator](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/finance/service/FinanceNoGenerator.java#L10-L24)）。

### 3.9 唯一性与编码规则（需求落地）

| 对象 | 约束（已拍板） | 落地方式 |
|---|---|---|
| 客户编码 | 全系统唯一、自动生成、不可改 | `customer_code` 唯一索引；`KH+yyyyMMdd+4位`；取号与插入同事务 |
| 客户电话 | 全系统唯一（非空时） | 活跃行唯一索引 `active_phone_key` + 服务层字段级提示 |
| 客户名称 | **允许重复**（同名不同电话视为不同客户） | 不建唯一索引；仅保留普通索引 `idx_name` 供搜索 |
| 发货人+电话 | 允许重复；同名不同电话按不同发货人维护 | 不建唯一索引，不做名称合并 |
| 客户唯一标识 | 客户编码 | 对外展示/导入用编码；内部业务外键仍用 `customer_id` |

用生成列实现“活跃行唯一”，既满足唯一性，又不违反逻辑删除后重建的惯例：

```sql
-- 最终状态（V54 已删除名称唯一索引/生成列）
ALTER TABLE biz_customer
  ADD COLUMN active_phone_key VARCHAR(20)
    GENERATED ALWAYS AS (IF(deleted = 0 AND contact_phone IS NOT NULL AND contact_phone <> '', contact_phone, NULL)) STORED,
  ADD UNIQUE KEY uk_customer_active_phone (active_phone_key);
```

> 生成列只在 `deleted=0` 时产出值，删除后自动变 NULL，不会阻塞同号重建。上线前必须先执行 §10.3 重复预检并清理存量重复。
> 服务层仍做电话前置校验并返回字段级中文提示；唯一索引只做并发兜底，不把数据库原始报错抛给用户。
> 客户名称没有唯一索引，同名客户通过“名称 + 电话后缀/归属机构”在列表与开单候选中区分。

自动建档判重顺序（已修正为**只按电话**）：

1. 按发货电话查活跃客户：命中 → 绑定该客户并补发货人，不新建。
2. 电话未命中 → **直接新建客户**（个人/散户/非会员）。即使同名客户已存在，也不合并；同名不同电话是不同客户。
3. 新建时若并发撞电话唯一索引：重新按电话查询后绑定；仍失败则整体回滚，不留下半张运单。
4. 开单反查如只输入发货人姓名、未输入电话：返回全部同名候选，由用户按“名称+电话”选择；不自动建档。

### 3.10 可见性与权限模型（必须显式实现）

**两个不同概念，不能混用：**

- `可维护`：当前账号管理范围包含客户 `dept_id`（`UserOrgService.manageDeptIds`）。
- `可使用`：按客户 `use_scope` 判定当前机构能否在开单中匹配到它。

```text
canUse(customer, currentDept):
  use_scope == 1                         -> true
  use_scope == 2                         -> currentDept == customer.dept_id
  use_scope == 3                         -> currentDept ∈ subtree(customer.dept_id)
  use_scope == 4                         -> currentDept ∈ biz_customer_use_dept

canManage(customer, userOrg):
  userOrg.manageDeptIds().contains(customer.dept_id)
```

- 客户列表：默认展示 `canManage OR canUse`；只有 `canManage` 显示编辑/停用/删除按钮。
- 开单匹配：只按 `canUse` 过滤，且 `status=1`。
- 指定机构清单维护：只能在 `canManage` 时修改。
- 子表（发货人、绑定、合同、指定机构）不做独立行级过滤，统一随父客户可见性；因此这些表需登记 `DataScopeTables.EXEMPT_TABLES`，并在服务层显式校验父客户可见性。客户编码流水表也必须豁免（无 `dept_id`）。
- `biz_salesperson`：维护按管理范围；开单自动带出时通过“客户绑定”读取，不按当前机构过滤（否则跨机构共享客户的业务员带不出来）。

---

## 4. 授信与开单拦截（核心口径）

### 4.1 口径定义（严格按需求）

- 计入欠款的支付方式：**现付、回付、月结**；**到付不计入**。
- 单票应收基数：`prepaid_fee + return_fee + monthly_fee`（多笔付时三项可能同时有值）。
- 已释放金额：该运单 `INC01/INC03/INC04` 在核销明细中“**审核通过且已结算**”的 `actual_amount` 合计。
- 单票未结算欠款：`GREATEST(应收基数 − 已释放金额, 0)`。
- 客户已用授信：客户名下所有**未删除、未作废、母单**的上述未结算欠款之和。
- 授信金额 `credit_limit` 为 `NULL` 或 `0`：不受限，不做任何拦截。

> 已拍板：**核销中（待审核/已审核未结算）计入占用**；只有“审核通过且已结算”才释放额度。这与现有核销三态口径一致，也与需求“未结算”字面一致。

### 4.2 精确取数 SQL（建议实现，未执行）

```sql
SELECT COALESCE(SUM(
         GREATEST(w.prepaid_fee + w.return_fee + w.monthly_fee - COALESCE(s.settled, 0), 0)
       ), 0) AS used_amount
FROM biz_waybill w
LEFT JOIN (
    SELECT i.source_id AS waybill_id,
           SUM(i.actual_amount) AS settled
    FROM biz_verification_item i
    JOIN biz_verification_bill b
      ON b.id = i.bill_id AND b.deleted = 0
    WHERE i.deleted = 0
      AND i.source_type = 1
      AND i.fee_code IN ('INC01','INC03','INC04')
      AND b.audit_status = 1
      AND b.settle_status = 1
    GROUP BY i.source_id
) s ON s.waybill_id = w.id
WHERE w.deleted = 0
  AND w.is_child = 0
  AND w.status <> 90
  AND w.customer_id = #{customerId};
```

要点：

1. `IN ('INC01','INC03','INC04')`：对应现付/回付/月结，排除 `INC02` 到付（[FinanceEnums.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/finance/constant/FinanceEnums.java#L172-L175)）。
2. `b.audit_status=1 AND b.settle_status=1`：与核销页、锁内复算完全一致（§2.3）。
3. `is_child=0`：只算母单，避免未来拆单后母子重复计欠。
4. `status<>90`：作废单不占额度。
5. 必须加 `@InterceptorIgnore(dataPermission = "true")`，只按 `customer_id` 统计；否则数据权限按当前机构裁剪，跨机构共用客户会少算欠款，直接造成超授信开单。该写法在核销锁内复算已有先例（[VerificationSourceMapper](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/finance/mapper/VerificationSourceMapper.java#L53-L64)）。
6. 超额核销的极端情况被 `GREATEST(...,0)` 限制为单票不为负；若同一票不同费用项一多一少，按整票合并兜底。需要按费用项逐项兜底再相加也可以，但本期不建议增加复杂度。

### 4.3 开单判定流程（建议）

在 `WaybillService.create` 完成 `amounts` 计算后、插入运单前执行：

```text
if customer == null or customer.credit_limit == null or credit_limit <= 0:
    放行
else:
    used = 客户已用授信（§4.2）
    thisOrder = amounts.prepaidFee + amounts.returnFee + amounts.monthlyFee
    projected = used + thisOrder
    if projected > credit_limit:
        拒绝保存，返回明确文案：
        “客户【X】授信额度不足：授信 10000.00，已用 9000.00，本单新增 2000.00，预计超出 1000.00，请先回款/核销后再开单”
```

- **本单金额计入**（家伟已拍板）：`projected = used + thisOrder`，不能只看历史已用。
- 到付单：`thisOrder=0`，不占授信；已超授信客户仍可开到付单，但页面提示“当前已超授信”。
- 前端体验：选择客户后即显示“授信/已用/剩余”；修改费用或支付方式时本地预估，保存时以服务端为准。

### 4.4 改单、作废、拆单的影响

- **改单**：`WaybillService.amend` 在 `payMethod` 或费用金额变化时会重算（[L420](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/operation/service/WaybillService.java#L420)、[L574-L613](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/operation/service/WaybillService.java#L574-L613)）。授信校验应按“本单新口径 − 本单旧口径”计算增量：
  ```text
  projected = used - oldThisOrder + newThisOrder
  ```
  其中 `used` 已包含旧值，不能直接再加新值。
- **作废**：`status=90` 后自然从 `used` 中排除，额度自动释放。
- **拆单**：当前仓库尚未实现拆单写入（仅有母/子单字段与查询），本期按 `is_child=0` 统计即可；未来拆单若复制金额，也只会算母单，不会重复。

### 4.5 性能

- 单客户统计一条聚合 SQL，走 `biz_waybill.idx_customer` + `biz_verification_item.idx_item_source`。
- 客户列表若要显示“已用额度”，不要逐行查询；按当前页客户 ID 批量 `GROUP BY customer_id` 一次取回。
- 开单保存是低频操作，实时计算即可，不建议缓存额度（资金数据不能有延迟）。

---

## 5. 开单页改造点

### 5.1 客户匹配与选择（发货人/电话触发）

现状：`CustomerMatchService.match` 只按姓名匹配、电话消歧，未命中返回空；前端只取第一个候选。

改造后接口语义：

- 入参：`senderName`、`senderPhone` 至少一个非空；也可支持 `keyword`（客户名称/编码/电话）作为搜索补充，但开单主路径仍以发货人/电话为准。
- 匹配顺序：
  1. 名称 + 电话都命中 → 精确候选；
  2. 仅电话命中；
  3. 仅名称命中；
  4. 以上都为空 → 未命中。
- 返回候选：`customerId`、`customerCode`、`customerName`、`customerNature`、`customerType`、`memberLevel`、`matchedSenderName`、`matchedSenderPhone`、`monthlyAllowed`、`creditLimit`、`creditUsed`、`creditRemaining`。
- 只返回 `status=1` 且 `canUse(当前机构)` 的客户。
- 多候选时**不自动选第一个**，前端必须让用户选；否则一个发货人绑多个客户时会开错客户。

前端交互（参考图只作布局参考，不照搬）：

- 在“发货方”卡片内保留发货人/发货电话输入；其下或右侧增加客户识别区：
  - 单候选：显示加粗放大的客户名称 + 客户编码 + 类型/等级徽标 + 授信信息。
  - 多候选：客户名称区域可点击，展开候选面板；每行客户名称加粗（视觉第一优先级），**名称后固定展示“电话尾号/完整电话 + 归属机构”**，同名客户必须能一眼区分；辅以编码、类型。
  - 列表页同理：客户名称列展示 `名称（电话后4位）`，详情/表单头部展示完整电话与所属组织，禁止只显示名称。
  - 未命中：显示“未匹配到客户，保存后将自动建档（个人/散户/非会员）”。
- 客户名称仍为**只读**，不允许手填；真正落库的客户由服务端根据 `customerId` 或匹配结果确定。
- 选中客户后，如果其发货人表里没有当前输入的“发货人+电话”，保存时自动补一条发货人（同一客户多发货人场景）。

### 5.2 业务员自动加载（按线路）

- 触发时机：客户确定 + 线路确定后；线路切换时重新计算。
- 规则（按本方案推荐模型）：
  1. 在 `biz_customer_salesperson` 中找 `customer_id + status=1` 的绑定；
  2. 优先匹配当前线路链路中命中的 `route_scope + route_id`；
  3. 没有线路命中时，取 `route_scope IS NULL AND route_id IS NULL`（不限线路）的绑定；
  4. 仍没有 → 业务员留空，允许手填。
- 自动带出的业务员：前端只读；后端保存时以“客户+线路”重新计算并覆盖客户端传值，防止篡改。
- 手填场景：无任何绑定时，接受 `salesName` 文本（沿用现有逻辑）；此时 `salesperson_id` 为空。
- 已拍板：绑定放客户维度，多段按链路**第一个命中**，未命中取“不限线路”。按建议补充约束：同一客户+同一线路只允许一个启用业务员，重复绑定保存时拒绝，避免开单随机带出。

### 5.3 授信提示与拦截

- 选中客户后显示：授信金额、已用、剩余；`0/空` 显示“不限”。
- 月结授权=否：**硬拦截**选择月结（按建议采纳），并提示“该客户未开通月结”。
- 月结客户未签约或合同已过期：**硬拦截月结开单**（按建议采纳），提示先完成签约/续签；到付/现付/回付不受影响。
- 保存时服务端返回授信不足的明确错误（客户名称、授信、已用、本单新增、超出金额），前端定位到发货方区域展示，不清空已填内容。

### 5.4 提交字段与后端校验

- `WaybillSaveRequest` 新增 `customerId`（可空）。有值时必须校验：存在、启用、`canUse`。
- 无 `customerId` 时服务端重新匹配：
  - 唯一命中 → 使用；
  - 多命中 → 拒绝保存，提示“该发货人对应多个客户，请选择客户”；
  - 未命中 → 自动建档（§5.5）。
- 新增 `salespersonId`（可空）；有值时校验属于该客户绑定且启用；无绑定则只接受 `salesName`。
- 业务员字段按 Q11 落地：新增 `salesperson_id`，保留 `sales_id/sales_name` 兼容历史。

### 5.5 自动建档字段映射（严格按需求原文）

| 客户字段 | 自动建档取值 |
|---|---|
| 客户编码 | 自动生成 |
| 客户名称 | 发货人姓名 |
| 客户电话 | 发货电话 |
| 客户性质 | 个人 |
| 客户类型 | 散户 |
| 会员等级 | 非会员 |
| 公司名称 | 空（个人客户不允许填公司名称） |
| 所属组织 | 当前机构 `dept_id` |
| 使用范围 | 本机构及下级 |
| 客户联系人 | 发货人姓名（个人默认） |
| 客户地址 | 空（不取发货地址，需求未要求） |
| 发货人 | 当前发货人 + 发货电话（至少一行） |
| 业务员 | 空 |
| 月结授权 | 否 |
| 状态 | 启用 |

> 已拍板：字段名“公司名称”，自由文本，仅企业客户填写，个人客户留空。自动建档的个人客户不填公司名称。
> 判重按 §3.9 的“电话优先”顺序执行；自动建档与运单保存同一事务。

自动建档与运单保存必须在**同一事务**；建档失败不能留下半张运单。

---

## 6. 客户管理 / 业务员管理页面

### 6.1 客户档案列表（`/customer/archive`）

- 复用 `SmartTable`、`ColumnFilter`、`ColumnSettingTrigger`，照 `system/carrier` / `capacity/vehicleType`。
- 列建议：客户编码、客户名称、客户性质、客户类型、会员等级、客户电话、所属组织、使用范围、授信金额、已用额度、月结授权、状态、修改人、修改时间。
- 筛选：编码/名称/电话（文本）、性质/类型/等级/状态/使用范围（枚举）、所属组织（机构树）、修改时间。
- 顶部按钮：新增客户、导出、列设置、分页。
- 行操作：编辑、停用/启用、删除（仅可维护范围）。
- 删除策略：被运单引用时只允许停用，不允许逻辑删除，避免历史运单客户快照断链。

### 6.2 客户新增/编辑（抽屉或大弹窗，三块内容）

1. **基本信息**
   - 客户编码（只读）、客户名称、客户性质（个人/企业）、客户类型、会员等级、公司名称（企业必填，自由文本；个人禁用）、所属组织（默认当前机构；仅总部/有权限账号可改）、使用范围（四档；指定机构时选机构树）、授信金额、客户邮箱、客户联系人（个人默认名称）、客户电话、客户地址、状态、备注。
   - 发货人子表：可增删行；姓名、电话必填；至少一行；支持默认标记。
   - 业务员子表（已拍板：客户维度绑定）：选择业务员 + 选择线路（可空=不限线路）。
2. **授权信息**
   - 月结授权（是/否）；月结账期（仅授权=是时可选，五项）。
3. **签约信息**
   - 是否签约、签约时间、有效期起止、合同附件上传/查看/删除（仅月结客户展示）。

交互约束：
- 企业客户：`company_name` 必填；个人客户：公司名称禁用并清空；联系人默认名称。
- 门店编码自动生成，保存后不可编辑。
- 名称/电话重复在保存时校验并定位字段；不要只在最后弹全局错误。

### 6.3 业务员管理（新增菜单）

- 列表：业务员姓名、电话、所属组织、状态、备注、修改人/时间。
- 新增/编辑：姓名、电话、所属组织（默认当前机构，可管范围内选择）、状态、备注。
- 已拍板：线路绑定在客户档案里维护；业务员管理页只维护姓名、电话、所属组织、状态、备注。

---

## 7. 接口设计（建议）

统一前缀 `/api/v1`，返回 `ApiResult<T>`（与现有控制器一致）。

### 7.1 客户

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/customers/page` | 分页/筛选/排序 |
| GET | `/customers/options?keyword=` | 下拉/选择器（只返回启用且可使用的客户） |
| GET | `/customers/{id}` | 详情（含发货人、业务员绑定、合同、指定机构） |
| POST | `/customers` | 新增（含子表一次性保存） |
| PUT | `/customers/{id}` | 编辑（含子表） |
| DELETE | `/customers/{id}` | 逻辑删除（有运单引用时拒绝） |
| PUT | `/customers/{id}/status` | 启用/停用 |
| GET | `/customers/match` | 开单匹配（`senderName`/`senderPhone`/`keyword`） |
| GET | `/customers/{id}/credit` | 授信概览（授信/已用/剩余） |
| POST | `/customers/{id}/credit-check` | 传本单金额，返回是否超限（前端实时提示） |
| POST | `/customers/{id}/contract-files` | 上传合同（multipart） |
| GET | `/customers/{id}/contract-files/{fileId}` | 鉴权查看/下载 |
| DELETE | `/customers/{id}/contract-files/{fileId}` | 删除附件 |

匹配接口保留现有路径 `/api/v1/operation/customers/match` 也可以（现有前端已调用，[api/operation.ts](file:///Users/apple/Desktop/君达文件/yunshu-system/frontend/src/api/operation.ts#L32-L35)）。建议：**保留旧路径做兼容，内部实现迁移到客户模块**，避免一次性改前端。

### 7.2 业务员

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/salespersons/page` | 分页 |
| GET | `/salespersons/options` | 开单/客户绑定选择 |
| POST | `/salespersons` | 新增 |
| PUT | `/salespersons/{id}` | 编辑 |
| PUT | `/salespersons/{id}/status` | 启用/停用 |
| DELETE | `/salespersons/{id}` | 逻辑删除（被客户绑定引用时拒绝） |

---

## 8. 权限与菜单

### 8.1 菜单

- `1010 客户管理` 与 `2001 客户档案` 已存在（V2 L43-L44），无需新建。前端补齐 `views/customer/archive/index.vue` 即自动挂载（`menuToRoute` 按组件路径解析）。
- 新增 `2002 业务员管理`，父级 `1010`（客户管理，已按 Q12 采纳），路由 `/customer/salesperson`，组件 `customer/salesperson/index`。

### 8.2 按钮权限（建议 ID，避开已用的 3501-3514）

客户档案（父级 2001）：

| ID | 名称 | perms |
|---|---|---|
| 3601 | 客户列表 | `customer:archive:list` |
| 3602 | 新增客户 | `customer:archive:add` |
| 3603 | 编辑客户 | `customer:archive:edit` |
| 3604 | 启停客户 | `customer:archive:toggle` |
| 3605 | 删除客户 | `customer:archive:remove` |
| 3606 | 导出客户 | `customer:archive:export` |
| 3607 | 查看授信 | `customer:archive:credit` |
| 3608 | 合同上传 | `customer:contract:upload` |

业务员管理（父级 2002）：

| ID | 名称 | perms |
|---|---|---|
| 3611 | 业务员列表 | `customer:salesperson:list` |
| 3612 | 新增业务员 | `customer:salesperson:add` |
| 3613 | 编辑业务员 | `customer:salesperson:edit` |
| 3614 | 启停业务员 | `customer:salesperson:toggle` |
| 3615 | 删除业务员 | `customer:salesperson:remove` |

> 只插 `sys_menu` 按钮，不自动写 `sys_role_menu`，由管理员按职责授权，沿用 V50 的做法（[V50](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/resources/db/migration/V50__finance_verification_perms.sql#L1-L46)）。

---

## 9. 后端改造清单（按文件）

### 9.1 新增 `modules/customer`

- `controller/CustomerController.java`、`controller/SalespersonController.java`
- `dto/CustomerQuery.java`、`CustomerSaveRequest.java`（内嵌 `SenderItem`、`SalespersonItem`）、`CustomerStatusRequest.java`、`SalespersonSaveRequest.java`
- `entity/BizCustomer.java`（建议从 operation 迁移到此，或保留原位置仅加字段）、`BizCustomerSender`、`BizCustomerUseDept`、`BizCustomerContractFile`、`BizSalesperson`、`BizCustomerSalesperson`、`BizCustomerNoSeq`
- `mapper/*Mapper.java`、`mapper/CustomerCreditMapper.java`（授信聚合 SQL）
- `service/CustomerService`、`CustomerScopeService`、`CustomerCreditService`、`CustomerNoGenerator`、`CustomerContractService`、`SalespersonService`
- `vo/CustomerVO`、`CustomerDetailVO`、`CustomerOptionVO`、`CustomerMatchVO`（扩展）、`CreditVO`、`SalespersonVO`
- `constant/CustomerEnums.java`、`CustomerUsageScope.java`（或复用 capacity 的 UsageScope，建议抽出公共枚举避免跨模块依赖）

### 9.2 改造 `modules/operation`

| 文件 | 改动 |
|---|---|
| [CustomerMatchService.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/operation/service/CustomerMatchService.java) | 改为“按发货人子表 + 名称/电话”匹配，返回客户详情与授信摘要；应用 `canUse` |
| [WaybillService.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/operation/service/WaybillService.java#L101-L170) | 接收 `customerId`；未命中自动建档；授信校验；业务员自动带出 |
| [WaybillService.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/operation/service/WaybillService.java#L1392-L1399) | `resolveCustomer` 改为客户模块服务调用 |
| [WaybillSaveRequest.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/operation/dto/WaybillSaveRequest.java#L21-L37) | 新增 `customerId`、`salespersonId`；更新“刻意不接收客户字段”的注释 |
| [OperationWaybillController.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/operation/controller/OperationWaybillController.java) | 匹配接口委托新服务；可保留旧 URL |
| `BizWaybill.java` + 迁移 | 已拍板：新增 `salesperson_id` |

### 9.3 其它必须同步

- `DataScopeTables.EXEMPT_TABLES`：新增 `biz_customer`、`biz_customer_sender`、`biz_customer_use_dept`、`biz_customer_contract_file`、`biz_salesperson`、`biz_customer_salesperson`、`biz_customer_no_seq`。理由：客户域可见性由 `use_scope` 显式计算，不能让 `dept_id` 拦截器把“全部/指定机构”的共享客户裁掉；授信统计必须跨机构全量。**这是安全相关变更，需在方案确认时一并批准。**
- `WaybillQueryService` / 列表：若增加“客户编码/授信”列，按需补充 VO，不影响历史字段。
- 前端类型：`types/customer.ts`、`api/customer.ts`、`api/salesperson.ts`。

---

## 10. 迁移与兼容（重点风险）

### 10.1 历史客户数据

现有 `biz_customer` 可能有存量行，迁移步骤建议：

1. 加可空列 `customer_code`，按 `KH + 日期 + 流水` 或 `KH + LPAD(id,8,'0')` 回填；
2. 回填后再建唯一索引；
3. 为有电话的历史客户生成一条发货人：
   - `sender_name = customer_name`
   - `sender_phone = contact_phone`
   - `contact_phone` 为空的客户**不生成发货人行**（不造假数据）；该客户首次编辑时必须补录至少一个发货人。新客户保存时强校验发货人非空。
4. 历史客户 `customer_nature` 默认 1 个人、`customer_type` 默认 1 散户、`member_level` 默认 0、`use_scope` 默认 2 本机构、`monthly_allowed` 默认 0。

### 10.2 历史运单

- 现有运单 `customer_id` 可能为空、`customer_name` 可能为空字符串（V13 设计如此）。
- 不建议强行按 `sender_name` 回填客户：同名同电话误绑风险高，且会影响授信历史。
- 已按 Q10 采纳：历史运单保持原样、`customer_id` 不回填；从上线时刻起新开单严格关联客户。若后续要求历史欠款纳入授信，再单独做“历史运单客户归属确认/批量绑定”脚本，**不能静默自动绑定**。

### 10.3 重复数据预检（必须在建唯一索引前）

上线前跑只读 SQL 报告：

```sql
-- 重复客户名称
SELECT customer_name, COUNT(*) FROM biz_customer WHERE deleted = 0
GROUP BY customer_name HAVING COUNT(*) > 1;
-- 重复客户电话（非空）
SELECT contact_phone, COUNT(*) FROM biz_customer WHERE deleted = 0 AND contact_phone IS NOT NULL AND contact_phone <> ''
GROUP BY contact_phone HAVING COUNT(*) > 1;
```

有重复必须先人工合并/改名，否则应用层唯一校验会让这些老客户无法编辑保存。

### 10.4 迁移脚本命名

当前最新为 `V51__verification_bill_verify_mode.sql`，建议：

- `V52__customer_management.sql`：扩表 + 新表 + 索引；
- `V53__customer_menu_perms.sql`：菜单/按钮权限种子。

执行前备份 `biz_customer`、`biz_waybill`、`biz_verification_item`、`biz_verification_bill`、`sys_menu`。

---

## 11. 验收用例（开发完成后必须实测）

1. **自动建档**：客户管理中无此发货人 → 开单保存成功 → 客户管理出现新客户（个人/散户/非会员/本机构及下级/月结否），且发货人一行存在。
2. **自动匹配**：同一发货人第二次开单 → 自动带出客户，客户名称突出显示，不新建重复客户。
3. **一户多发货人**：给客户新增第二个发货人 → 用第二个发货人开单能匹配到同一客户；保存后不重复建客户。
4. **一发货人多客户**：同一发货人+电话绑定 A/B 两个客户 → 开单时出现候选列表，不自动选第一个；不选直接保存被拒绝并提示选择。
5. **名称/电话重复**：新增与现有客户同名/同电话 → 保存被拒绝，字段级提示；编辑保存同样校验。
6. **使用范围**：
   - 全部：其他机构能匹配到；
   - 本机构：其他机构匹配不到；
   - 本机构及下级：下级机构能匹配，平级/上级不能；
   - 指定机构：仅清单内机构能匹配。
7. **授信拦截**：授信 10000，已用 9000，新单现付 2000 → 保存被拒，提示授信/已用/新增/超出；授信 0 → 不拦截。
8. **到付不计入**：到付单新增 0，不因本单金额被拦。
9. **结算释放**：把欠款账单审核+结算 → 已用额度下降，可继续开单。
10. **作废释放**：作废运单 → 已用额度下降。
11. **多笔付**：现付+回付+月结三项之和计入本单新增；到付部分不计。
12. **业务员自动带出**：客户+线路有绑定 → 自动带出且只读；切换线路 → 重新带出；无绑定 → 允许手填。
13. **月结授权**：月结授权=否时选择月结 → 按拍板结果提示/拦截；账期仅在授权=是时可选。
14. **合同**：月结客户上传 pdf/png/jpg ≤10MB → 可查看/下载；非授权用户不可访问；删除后列表消失。
15. **权限**：无 `customer:archive:add` 不显示新增；无管理范围只能查看共享客户，不能编辑。
16. **数据权限反查**：A 机构客户 `use_scope=全部`，B 机构能匹配到；但 B 机构不能编辑；B 机构开单后，A 机构客户列表“已用额度”包含 B 机构运单欠款（验证跨机构统计未被裁剪）。

---

## 12. 决策记录（2026-12-02 家伟拍板）

| 编号 | 事项 | 结论 | 状态 |
|---|---|---|---|
| Q1 | 所属公司语义 | 字段改名“公司名称”，存客户自己的公司名（自由文本，128 字符）；企业客户必填，个人客户为空；不做机构关联 | 已拍板 |
| Q2 | 唯一性 | **2026-12-02 修正**：客户电话全系统唯一；客户名称允许重复（同名不同电话=不同客户）；自动建档只按电话判重；V54 已删除名称唯一索引 | 已拍板（修正） |
| Q3 | 客户编码 | `KH + yyyyMMdd + 4位日内流水`；不可手工改；删除号不回收 | 按建议采纳 |
| Q4 | 业务员-线路绑定 | 绑定放客户维度；按开单链路第一个命中；未命中取“不限线路”；同一客户同一线路只允许一个启用业务员 | 已拍板（模型）+ 按建议采纳（约束） |
| Q5 | 授信判定 | 计入本单金额；核销中金额计入占用；到付本单不占授信但提示；0/空不限 | 已拍板 |
| Q6 | 月结硬约束 | 月结授权=否硬拦截月结；未签约/合同过期硬拦截月结；账期本期只记录 | 按建议采纳 |
| Q7 | 使用范围基准 | 以客户所属组织为基准；指定机构可跨公司但仅管理权限账号可维护；列表显示可维护+可使用 | 按建议采纳 |
| Q8 | 合同版本 | 本期只保留当前合同；重新上传覆盖旧附件；到期仅展示不自动拦截；jpg/png/pdf ≤10MB | 按建议采纳 |
| Q9 | 停用/删除 | 有运单引用只允许停用；停用后开单匹配排除、历史快照保留；允许重新启用 | 按建议采纳 |
| Q10 | 历史迁移 | 有电话的历史客户补一条发货人；无电话的不造假数据、首次编辑补录；历史运单 `customer_id` 不回填 | 按建议采纳 |
| Q11 | 运单业务员字段 | 新增 `salesperson_id`，保留 `sales_id/sales_name` 兼容历史 | 按建议采纳 |
| Q12 | 菜单位置/列表视图 | 业务员管理放“客户管理”下；客户列表默认“可维护+可使用” | 按建议采纳 |

> 以上无待确认项。DDL 稿见 [customer-management-ddl-v1.0.sql](file:///Users/apple/Desktop/君达文件/yunshu-system/2026-12-02/customer-management/customer-management-ddl-v1.0.sql)，开发拆解见 [customer-management-dev-plan-v1.0.md](file:///Users/apple/Desktop/君达文件/yunshu-system/2026-12-02/customer-management/customer-management-dev-plan-v1.0.md)。

---

## 13. 实施顺序（已确认，按序推进）

1. **第一步（基础档案）**：扩 `biz_customer`、发货人、使用范围、编码、客户管理页、业务员主数据与绑定。
2. **第二步（开单闭环）**：匹配接口改造、多客户选择、未命中自动建档、业务员自动带出、保存校验。
3. **第三步（资金风控）**：授信统计、开单拦截、改单增量校验、列表已用额度。
4. **第四步（签约与月结硬约束）**：合同上传/查看/删除；月结授权=否、未签约/合同过期硬拦截月结开单；账期仅记录。

> 每一步独立可验收，避免一次性改开单主链路导致回归面过大。

---

## 附：本方案引用的关键现有文件索引

- 运单建表/客户简易表：[V13__operation_waybill.sql](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/resources/db/migration/V13__operation_waybill.sql)
- 统一费用明细：[V42__unified_fee_detail.sql](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/resources/db/migration/V42__unified_fee_detail.sql)
- 核销/账单表：[V49__verification_bill_tables.sql](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/resources/db/migration/V49__verification_bill_tables.sql)
- 机构：[V4__init_sys_dept.sql](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/resources/db/migration/V4__init_sys_dept.sql)
- 用户：[V6__init_sys_user.sql](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/resources/db/migration/V6__init_sys_user.sql)
- 线路：[V8__init_carrier_and_route.sql](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/resources/db/migration/V8__init_carrier_and_route.sql)
- 分公司字段：[V43__company_volume_ratio.sql](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/resources/db/migration/V43__company_volume_ratio.sql)
- 车辆使用范围先例：[VehicleScopeService.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/capacity/support/VehicleScopeService.java)
- 文件上传先例：[VehicleFileStorage.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/capacity/support/VehicleFileStorage.java)
- 数据权限：[DataScopeContext.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/common/datascope/DataScopeContext.java)、[DataScopeTables.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/common/datascope/DataScopeTables.java)
- 开单保存：[WaybillService.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/operation/service/WaybillService.java)
- 开单页：[create/index.vue](file:///Users/apple/Desktop/君达文件/yunshu-system/frontend/src/views/operation/create/index.vue)
- 客户菜单种子：[V2__init_sys_menu_seed.sql](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/resources/db/migration/V2__init_sys_menu_seed.sql)
