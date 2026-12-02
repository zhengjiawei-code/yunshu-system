# 客户管理模块 · 开发拆解清单 v1.0

> 依据：[customer-management-design-v1.2](file:///Users/apple/Desktop/君达文件/yunshu-system/2026-12-02/customer-management/customer-management-design-v1.2.md)、[customer-management-ddl-v1.0.sql](file:///Users/apple/Desktop/君达文件/yunshu-system/2026-12-02/customer-management/customer-management-ddl-v1.0.sql)
> 状态：待开发。DDL 未执行；所有任务按依赖顺序推进。
> 验收用例统一引用设计文档 §11，不在本清单重复展开。

---

## 0. 开发前门禁（必须先做）

| ID | 任务 | 动作 | 完成标准 |
|---|---|---|---|
| D00 | DDL 评审与备份 | 家伟确认 DDL 稿；备份 `biz_customer/biz_waybill/biz_verification_item/biz_verification_bill/sys_menu/sys_role_menu` | 备份文件与回滚脚本就位 |
| D01 | 重复数据预检 | 执行 DDL 稿第 0 节只读 SQL | **只处理电话重复**；名称重复不再拦截（同名不同电话=不同客户） |
| D02 | 冻结枚举 | 确认设计 §1.3 枚举码值 | 前后端常量一致，不再改动 |

> D01 不通过，不允许加 `uk_customer_active_phone` 唯一索引；名称唯一索引已在 V54 删除。

---

## 1. 数据库（V52 / V53）

| ID | 任务 | 产出 | 验收 |
|---|---|---|---|
| D10 | 扩 `biz_customer` | 15 个业务字段 + 2 个生成列 + 编码回填 + 唯一索引 | 设计 §3.2/§3.9；历史数据全部有 `customer_code` |
| D11 | 新建 `biz_customer_sender` | 发货人子表 | 设计 §3.3；允许同名同电话，多客户共用 |
| D12 | 新建 `biz_customer_use_dept` | 指定机构清单 | 设计 §3.4 |
| D13 | 新建 `biz_customer_contract_file` | 合同附件表 | 设计 §3.5 |
| D14 | 新建 `biz_salesperson` | 业务员主数据 | 设计 §3.6 |
| D15 | 新建 `biz_customer_salesperson` | 客户维度线路绑定 + 活跃唯一键 | 设计 §3.7；同一客户同一线路只允许一个启用 |
| D16 | 新建 `biz_customer_no_seq` | 编码日流水 + 历史初始化 | 设计 §3.8/DDL §1.4 |
| D17 | `biz_waybill` 加 `salesperson_id` | 新列 + 索引，保留 `sales_id/sales_name` | 设计 §3.1/Q11 |
| D18 | V53 菜单/按钮 | 2002 + 3601-3608 + 3611-3615 | 设计 §8.2；管理员可授权 |
| D19 | V54 取消名称唯一 | 删除 `uk_customer_active_name` 与 `active_name_key` | 已执行；电话唯一与编码唯一保留 |

---

## 2. 后端：客户域（新增 `modules/customer`）

### 2.1 迁移现有客户代码（先做，避免循环依赖）

| ID | 任务 | 文件 |
|---|---|---|
| D20 | 迁移实体/Mapper | `modules/operation/entity/BizCustomer.java` → `modules/customer/entity/BizCustomer.java`；`modules/operation/mapper/BizCustomerMapper.java` → `modules/customer/mapper/BizCustomerMapper.java` |
| D21 | 更新引用 | `CustomerMatchService`、`WaybillService` 的 import；全量编译通过 |
| D22 | 实体补字段 | `BizCustomer` 增加设计 §3.2 的 15 个字段（含枚举/日期/金额） |

> 现有引用面只有 4 个文件（已核对），迁移成本低；不要保留两份实体。

### 2.2 客户 CRUD 与子表

| ID | 任务 | 关键规则 | 验收 |
|---|---|---|---|
| D23 | `CustomerNoGenerator` | `KH+yyyyMMdd+4位`；`biz_customer_no_seq` 原子自增；与插入同事务 | 并发/重试不重号（设计 §3.9） |
| D24 | `CustomerScopeService` | `canUse` 四档；`canManage` 用 `manageDeptIds`；可见性 SQL 显式拼接 | 设计 §3.10 |
| D25 | `CustomerService.create/update` | 编码只读；企业必填 `company_name`、个人清空；联系人默认名称；**电话全局唯一，名称允许重复**；发货人≥1；指定机构清单替换；合同/绑定子表级联 | 设计 §6.2、§3.9 |
| D26 | `CustomerService.delete/status` | 有运单引用只允许停用；停用后匹配排除、历史保留 | Q9 |
| D27 | `CustomerService.page/detail` | 列表 `canManage OR canUse`；批量授信列；详情聚合子表 | 设计 §6.1、§4.5 |
| D28 | `CustomerController` | 设计 §7.1 的客户接口（分页、详情、增改删、启停、match、credit、contract） | 接口自测通过 |
| D29 | DTO 校验与错误码 | 字段级中文提示；重名/重电话 409；超出范围 403 | 前端能定位字段 |

### 2.3 业务员

| ID | 任务 | 关键规则 | 验收 |
|---|---|---|---|
| D30 | `SalespersonService` + Controller | 姓名/电话/所属组织/状态；CRUD；被绑定引用时禁止删除 | 设计 §6.3、§7.2 |
| D31 | `CustomerSalespersonService` | 客户维度绑定；同一客户同一线路唯一启用；线路可空=不限 | Q4 |
| D32 | 线路匹配器 | 输入线路链路 `routeScope:routeId` 列表；按第一个命中；否则取不限线路；返回唯一业务员或空 | 设计 §5.2 |

> 线路链路直接复用开单候选结构（`RouteCandidateVO.legs`），不要新造一套线路解析。

### 2.4 授信

| ID | 任务 | 关键规则 | 验收 |
|---|---|---|---|
| D33 | `CustomerCreditMapper` + XML/注解 SQL | 设计 §4.2 的聚合 SQL；`INC01/INC03/INC04`；`is_child=0`；`status<>90`；`@InterceptorIgnore(dataPermission="true")` | 与核销页“已核/已结算”口径一致 |
| D34 | `CustomerCreditService.used/check/batch` | 本单金额计入；核销中计入占用；0/空不限；到付新增 0；改单按增量 | Q5、设计 §4.3/§4.4 |
| D35 | 错误文案 | 客户名称、授信、已用、本单新增、超出金额 | 前端可直接展示 |

---

## 3. 后端：开单链路改造

| ID | 任务 | 文件 | 关键点 |
|---|---|---|---|
| D40 | 请求体加字段 | [WaybillSaveRequest.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/operation/dto/WaybillSaveRequest.java) | `customerId`、`salespersonId`；更新“刻意不接收客户字段”的注释 |
| D41 | 匹配服务重写 | [CustomerMatchService.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/operation/service/CustomerMatchService.java) | 查发货人子表；名称/电话任一可触发；只返回启用+`canUse`；返回授信摘要；多候选不自动选 |
| D42 | 开单保存接入 | [WaybillService.create](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/operation/service/WaybillService.java#L101-L170) | 优先用 `customerId`；无则匹配；多候选中止；未命中自动建档；写 `customer_id/name/phone` |
| D43 | 自动建档 | 新 `CustomerAutoCreateService` | 个人/散户/非会员/本机构及下级/月结否/公司名称空；补发货人；电话判重；与运单同事务 |
| D44 | 业务员带出 | `WaybillService` | 客户+线路有绑定 → 覆盖客户端值并锁 `salesperson_id`；无绑定 → 接受手填 `salesName` |
| D45 | 授信拦截 | `WaybillService` | 金额计算后、插入前；含本单；到付不占；错误回滚 |
| D46 | 改单校验 | [WaybillService.amend](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/modules/operation/service/WaybillService.java#L574-L613) | `used - oldThisOrder + newThisOrder`；月结硬约束同样生效 |
| D47 | 月结硬约束 | `WaybillService` | 月结授权=否、未签约、合同过期 → 禁止 `payMethod=3` |
| D48 | 匹配接口兼容 | `OperationWaybillController` | 保留旧 URL，内部委托客户模块；前端可渐进切换 |
| D49 | 运单查询补充 | 运单详情/列表 VO | 返回 `salespersonId/salesName`，不影响历史字段 |

---

## 4. 前端：客户管理

| ID | 任务 | 文件 | 关键点 |
|---|---|---|---|
| D50 | API/类型 | `api/customer.ts`、`types/customer.ts` | 对应设计 §7.1；沿用 axios 封装 |
| D51 | 客户列表 | `views/customer/archive/index.vue` | `SmartTable` + 筛选 + 列设置；列按设计 §6.1；授信列 `0/空` 显示“不限” |
| D52 | 客户表单抽屉 | `views/customer/archive/components/CustomerFormDrawer.vue` | 三块：基本信息/授权/签约；企业公司名称必填、个人禁用；编码只读 |
| D53 | 发货人编辑器 | `.../SenderEditor.vue` | 可增删行；姓名电话必填；至少一行；默认标记；重复行提示 |
| D54 | 业务员绑定编辑器 | `.../SalespersonEditor.vue` | 选择业务员 + 线路（可空）；同线路重复启用即时提示 |
| D55 | 合同面板 | `.../ContractPanel.vue` | 上传/查看/删除；pdf/png/jpg ≤10MB；仅月结客户展示 |
| D56 | 客户匹配组件 | `views/operation/create/components/CustomerMatchPanel.vue` | 客户名称加粗突出；多候选面板；授信/月结徽标；未命中提示“保存后自动建档” |
| D57 | 开单页接入 | [create/index.vue](file:///Users/apple/Desktop/君达文件/yunshu-system/frontend/src/views/operation/create/index.vue) | 发货人/电话 debounce 匹配；选中后锁客户；payload 加 `customerId/salespersonId`；授信/月结错误定位展示 |
| D58 | 业务员锁定 | 同 D57 | 自动带出只读；线路切换重新带出；无绑定允许手填 |
| D59 | 权限按钮 | 列表/表单/合同 | 用 `userStore.hasPerm` 控制，perms 见设计 §8.2 |

---

## 5. 前端：业务员管理

| ID | 任务 | 文件 | 关键点 |
|---|---|---|---|
| D60 | API/类型 | `api/salesperson.ts`、`types/salesperson.ts` | 对应设计 §7.2 |
| D61 | 业务员列表/表单 | `views/customer/salesperson/index.vue` | 姓名、电话、所属组织、状态、备注；CRUD + 启停 |
| D62 | 菜单挂载 | 无前端路由文件改动 | 依赖 V53 菜单 `customer/salesperson/index`，`menuToRoute` 自动解析 |

---

## 6. 权限与数据权限（安全相关，单独验收）

| ID | 任务 | 文件 | 关键点 |
|---|---|---|---|
| D70 | 豁免登记 | [DataScopeTables.java](file:///Users/apple/Desktop/君达文件/yunshu-system/backend/src/main/java/com/yunshu/common/datascope/DataScopeTables.java) | 7 张客户域表加入 `EXEMPT_TABLES` |
| D71 | 可见性显式校验 | `CustomerScopeService` | 所有客户域查询/写入必须显式调用，不能依赖拦截器 |
| D72 | 授信跨机构 | `CustomerCreditMapper` | `@InterceptorIgnore(dataPermission="true")` |
| D73 | 反查用例 | 手工/接口 | 设计 §11 第 16 条：B 机构开单后 A 机构看到已用额度 |

> D70 是本次唯一会改变全局数据权限行为的改动，必须在评审时重点确认；如果遗漏，授权统计会静默少算，属于资金风险。

---

## 7. 验证与交付

| ID | 任务 | 命令/方式 | 完成标准 |
|---|---|---|---|
| D80 | 后端编译 | `cd backend && mvn -q -DskipTests compile` | BUILD SUCCESS |
| D81 | 前端类型+构建 | `cd frontend && npm run build` | `vue-tsc` 与 vite 均通过 |
| D82 | 接口自测 | Postman/curl | 设计 §7 全部接口 2xx/4xx 符合预期 |
| D83 | 回归用例 | 设计 §11 共 16 条 | 全部通过，重点 1/4/7/9/16 |
| D84 | 浏览器验收 | 开单页 + 客户页 + 业务员页 | 多候选选择、授信提示、月结拦截、合同上传可用 |
| D85 | 上线脚本 | V52/V53 | 预检→备份→迁移→编译→冒烟→授权菜单 |

---

## 8. 任务依赖关系（简图）

```text
D00/D01/D02
   └─ D10-D18（DB）
        └─ D20-D22（实体迁移）
             ├─ D23-D29（客户 CRUD）
             │    ├─ D30-D32（业务员/绑定）
             │    └─ D50-D56（客户前端）
             ├─ D33-D35（授信）
             └─ D40-D49（开单链路）
                  └─ D57-D58（开单前端）
        └─ D60-D62（业务员前端，依赖 D30）
D70-D73 与 D33-D49 并行，但必须在上线前完成
D80-D85 最后执行
```

---

## 9. 明确不做（防止范围膨胀）

- 不做客户合并工具、不做批量导入导出模板设计（导出按钮仅导出当前筛选）。
- 不做合同历史版本、OCR、电子签、到期自动提醒。
- 不做月结账单按账期自动生成。
- 不重构运单现有 `sales_id/sales_name` 语义，只新增 `salesperson_id`。
- 不改动现有核销/结算状态机，授信只读核销结果。

---

## 10. 交付物清单

1. `V52__customer_management.sql`、`V53__customer_menu_perms.sql`（由 DDL 稿转正）。
2. 后端 `modules/customer` 全套 + 开单链路改动。
3. 前端客户管理、业务员管理、开单页客户匹配组件。
4. 设计文档 v1.1、DDL 稿、本开发清单。
5. 验收记录（§11 十六条逐条勾选）。
