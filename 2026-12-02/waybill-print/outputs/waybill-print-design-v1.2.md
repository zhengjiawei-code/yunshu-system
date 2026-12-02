# 开单打印功能设计方案 v1.2（C-Lodop 版）

> 目标工程：`/Users/apple/Desktop/君达文件/yunshu-system`（Spring Boot 3 + MyBatis-Plus + Vue3 + Element Plus）
> 日期：2026-12-02
> 状态：**按家伟最新口径重做通道方案，待确认 2 项业务口径**。本文只做设计，不写业务代码、不执行 DDL/DML。
> 参考图：标签 `3779aa94-...image.png`；小票 `fd4855a6-...image.png`（新版）。
>
> **v1.2 变更（相对 v1.1）**
> - 打印通道改为 **C-Lodop**，废弃自研本地代理、双端口自签证书、配对 token 方案。
> - **标签和小票不做任何打印预览**，页面不出现预览区、预览弹窗、预览接口。
> - 交互固定为 **先保存成功，再打印**；保存失败绝不发送打印任务。
> - 打印结果按「成功 / 部分失败 / 保存失败」反馈，并支持重试失败项。

---

## 1. 目标与范围

### 1.1 本期目标

1. 系统配置新增「打印机配置」Tab：C-Lodop 打印机枚举、按账号绑定标签/小票/清单打印机、标签模版、多个小票模版与默认模版、小票字段显隐。
2. 开单页把「保存并继续开单」改为「保存并打印」，右侧下拉选择本次小票模版。
3. 底部新增标签打印数量、小票打印数量；标签默认 `min(件数, 上限)`，超过上限只打上限张。
4. 点击保存并打印：**保存成功后才调用 C-Lodop 打印**；保存失败不打印。
5. 打印结果用状态弹窗反馈：全部成功、部分失败、保存失败；失败项可重试。
6. 运输清单等 A4 单据可走清单打印机（激光），本期是否接入见 §11 Q1。

### 1.2 不在本期范围

- C-Lodop 安装包二次封装（使用官方安装包，IT 统一预装/升级）。
- 打印审计、打印次数统计。
- 标签/小票的页面预览（明确不做）。
- 除开单外其他单据的模板化（装车单/运输清单接入见 Q1）。

---

## 2. C-Lodop 通道方案

### 2.1 为什么用 C-Lodop

浏览器不能枚举操作系统打印机、不能静默指定打印机出纸。C-Lodop 是本地打印服务，提供：

- 本机打印机枚举与指定打印机；
- 静默直接打印（`PRINT()`，不走预览）；
- 纸张尺寸/方向、份数控制；
- 一维码/二维码原生输出；
- HTTP/HTTPS 双协议适配；
- 异步打印状态回调。

系统只负责「生成打印数据 + 调 C-Lodop」，不再自研打印代理。

### 2.2 端口与页面协议适配

C-Lodop 默认端口（官方安装包可在管理界面调整）：

| 协议 | 默认端口 | 说明 |
|---|---|---|
| HTTP | `8000`，备用 `18000` | 测试/内网页面使用；两个端口一个可用即可 |
| HTTPS | `8443` | 生产 HTTPS 页面使用 |

页面适配规则：

- **HTTP 页面**：使用官方 `LodopFuncs.js` 的 `getLodop()`，默认加载 `http://localhost:8000/CLodopfuncs.js`，8000 不可用时自动尝试 18000。
- **HTTPS 页面**：官方 `LodopFuncs.js` 自动改走 `https://localhost.lodop.net:8443/CLodopfuncs.js`（部分版本为 `https://localhost.c-lodop.com:8443`）。
- **不硬编码端口**：使用官方 `LodopFuncs.js` 的探测逻辑；如果现场改过端口，在 `LodopFuncs.js` 中配置或在系统配置页记录实际端口。
- **不跨协议回落**：HTTPS 页面不尝试 HTTP 端口，HTTP 页面不尝试 HTTPS 端口，避免混合内容和误判。

### 2.3 生产 HTTPS 如何调本地服务

C-Lodop 的 HTTPS 服务使用官方提供的、面向本地域名 `localhost.lodop.net` / `localhost.c-lodop.com` 的证书（官方说明为国际认证 SSL 证书），**不需要企业自签证书、不需要安装根证书**。

落地要求：

1. 页面引入官方 `LodopFuncs.js`（建议放到前端静态资源，跟系统版本一起发布），不要自己拼 HTTPS 地址。
2. 前端 CSP 放行：
   - `script-src` / `connect-src`：`http://localhost:8000`、`http://localhost:18000`、`https://localhost.lodop.net:8443`、`https://localhost.c-lodop.com:8443`。
3. 生产浏览器如启用「本地网络访问」权限（Chrome 新版本 PNA），首次需允许；配置页给出指引。
4. 如果 HTTPS 证书过期（C-Lodop 旧版本），升级 C-Lodop 到当前稳定版即可，不安装自签证书。
5. 企业安全软件/浏览器策略若拦截 localhost，需加白名单；这是运维配置，不是代码问题。

> 结论：HTTPS 生产环境**不需要自签证书和一次性信任流程**；测试 HTTP 环境更不需要任何证书。

### 2.4 打印机枚举与指定

```js
const LODOP = getLodop();                 // 官方 LodopFuncs.js 提供
const count = LODOP.GET_PRINTER_COUNT();
for (let i = 0; i < count; i++) {
  const name = LODOP.GET_PRINTER_NAME(i);
}
```

- `GET_PRINTER_NAME(-1)` 取默认打印机。
- 打印前用 `SET_PRINTER_INDEX(printerName)` 指定打印机；名称或序号都支持。
- `SET_PRINTER_INDEX` 选定后禁止用户在打印过程中改选；需要允许改选时用 `SET_PRINTER_INDEXA`。本系统用 `SET_PRINTER_INDEX`，保证按配置出纸。
- 配置页「重新枚举」直接调上述 API，不经过后端。

### 2.5 纸张尺寸、方向与模板映射

C-Lodop `SET_PRINT_PAGESIZE(intOrient, width, height, pageName)`，宽高单位 **0.1mm**：

| 单据 | 配置 | C-Lodop 调用 | 说明 |
|---|---|---|---|
| 标签 · 竖向 | 宽 70 / 高 90 | `SET_PRINT_PAGESIZE(1, 700, 900, "Label70x90")` | 1=纵向固定纸张 |
| 标签 · 横向 | 宽 70 / 高 90，方向横向 | `SET_PRINT_PAGESIZE(2, 900, 700, "Label90x70")` | 2=横向固定纸张；按实际横向纸宽高传入，内容按 90×70 重排 |
| 小票 | 宽 80（或 58/76） | `SET_PRINT_PAGESIZE(3, 800, 0, "")` | 3=纵向、宽度固定、高度按内容自适应 |
| 运输清单 | A4 | `SET_PRINT_PAGESIZE(1, 2100, 2970, "A4")` | 激光打印机 |

补充：

- 标签打印机驱动若不支持动态自定义纸张，需在驱动里预建同名纸张（如 `Label70x90`），`SET_PRINT_PAGESIZE` 传该纸张名。
- 用 `SET_PRINT_MODE("POS_BASEON_PAPER", true)` 让输出以纸张边缘为基准，减少不同打印机物理边距造成的偏移。
- 横向不是「把 70×90 纸旋转」，而是按横向纸张（90×70）出纸；配置页保存时同时存 `width/height/orientation`，打印时据此换算。

### 2.6 静默打印与份数

- **静默**：只调用 `PRINT()`，绝不调用 `PREVIEW()`；页面不出现任何预览。
- `SET_PRINT_MODE("ERROR_MESSAGE_SILENT", true)`：关闭 C-Lodop 自带错误弹窗，由业务页面统一提示。
- 份数：`SET_PRINT_COPIES(n)`。
  - 小票：内容相同，直接 `SET_PRINT_COPIES(小票份数)`。
  - 标签：每张标签的 `n/N` 不同，用多页方式：每张标签 `ADD_PRINT_HTM` 后 `NewPage()`，`SET_PRINT_COPIES(1)`，一次 `PRINT()` 打出 N 张。
- 打印内容：
  - 标签/小票正文：`ADD_PRINT_HTM(top, left, width, height, html)`，HTML 用简单表格/绝对定位，避免复杂 CSS。
  - 一维码：`ADD_PRINT_BARCODE(top, left, width, height, "Code128", waybillNo)`。
  - 二维码：`ADD_PRINT_BARCODE(top, left, width, height, "QRCode", waybillNo)`。
  - 不生成 PDF，不需要服务端 PDF 库和中文字体嵌入。

### 2.7 打印结果与部分失败

- `SET_PRINT_MODE("CATCH_PRINT_STATUS", true)` 后，`PRINT()` 返回 JOB 代码。
- 通过以下方式获取状态：
  - `On_Return = function(TaskID, Value) { ... }` 异步回调；
  - `GET_VALUE("PRINT_STATUS_EXIST", job)`：是否还在队列；
  - `GET_VALUE("PRINT_STATUS_CODE", job)`：状态码；
  - `GET_VALUE("PRINT_STATUS_DESCRIPTION", job)`：状态描述；
  - `GET_VALUE("PRINT_STATUS_SUCCESS", job)`：1 成功 / 0 不成功。
- 状态码含义（官方）：1 已暂停、2 错误、4 正删除、8 进入队列、16 正在打印、32 脱机、64 缺纸、128 打印结束、256 已删除、512 堵塞、1024 用户介入、2048 正在重新启动。
- **成功口径**：任务成功提交到打印队列即视为「已提交打印」；如状态码出现 2/32/64/512，标记失败并给出原因；如状态码含 128 且已不在队列，标记「已打印完成」。
- **部分失败**：标签和小票是两个独立 C-Lodop 任务，分别捕获结果。标签成功、小票失败时，弹窗显示「运单已保存，小票打印失败」，提供「重试小票」；不重新保存运单。
- 物理出纸无法 100% 确认（打印机可能无反馈），UI 用「已提交打印 / 已打印完成」区分，避免过度承诺。

### 2.8 安装与升级

- **安装**：IT 在每台开单电脑安装官方 C-Lodop（Windows 服务，开机自启），默认 HTTP 8000/18000、HTTPS 8443；安装时选择「本机模式」即可。
- **端口冲突**：C-Lodop 会自动调整端口或由 IT 在管理界面改端口；系统配置页显示实际连通端口。
- **版本**：前端启动时 `getLodop()`，并在配置页显示 C-Lodop 版本；低于最低版本（建议 6.6.x）提示升级。
- **升级**：官方安装包覆盖安装，重启服务；同时更新前端静态资源中的 `LodopFuncs.js`，保持与 C-Lodop 版本匹配。
- **分发**：安装包和版本由 IT 统一管理；系统只做版本检测和提示，不自动下载安装。

### 2.9 失败诊断与提示

| 现象 | 判断 | 提示/处理 |
|---|---|---|
| `getLodop()` 返回 null | C-Lodop 未安装/未启动 | 「请安装并启动 C-Lodop 打印服务」，给官方下载/IT 联系方式 |
| HTTP 8000/18000 都连不上 | 服务未启动/端口被占/防火墙 | 检查服务状态与端口；给出实际端口配置说明 |
| HTTPS 8443 连不上 | 服务未启动/证书过期/浏览器拦截 | 升级 C-Lodop、检查 8443、放行本地网络权限 |
| 打印机名为空或不存在 | 账号配置的打印机不在本机 | 重新选择打印机；不回落默认打印机 |
| 纸张尺寸不支持 | 驱动无自定义纸张 | 在驱动中预建 `Label70x90` 等纸张，或改用支持的尺寸 |
| 打印状态 32/64 | 脱机/缺纸 | 提示检查打印机，支持重试 |
| 保存失败 | 运单接口返回错误 | **不调用任何打印指令**；弹窗展示保存错误，返回修改/重试保存 |

### 2.10 测试环境

- 测试页面为 HTTP，直接走 `http://localhost:8000`（或 18000）。
- **不需要任何证书、不需要改浏览器设置、不需要配对**。
- 只要求 C-Lodop 已安装并启动；未安装时按 §2.9 提示。
- 测试环境与生产环境使用同一套前端代码，仅页面协议不同，由 `getLodop()` 自动适配。

---

## 3. 总体架构

```
┌──────────────────────────┐
│ Vue3 开单页 / 系统配置页  │
│  - 打印机枚举（C-Lodop）  │
│  - 保存运单               │
│  - 组装打印内容           │
│  - 调 C-Lodop 静默打印    │
│  - 结果反馈/重试          │
└───────┬──────────┬───────┘
        │ HTTPS/HTTP│ 本地 HTTP/HTTPS
        ▼           ▼
┌───────────────┐  ┌─────────────────────────┐
│ Spring Boot   │  │ C-Lodop 本地打印服务     │
│  - 打印配置    │  │  - HTTP 8000 / 18000     │
│  - 小票模版    │  │  - HTTPS 8443            │
│  - 账号绑定    │  │  - 枚举/指定打印机        │
│  - 打印数据    │  │  - 静默打印/份数/状态     │
│  - 权限/数据   │  └───────────┬─────────────┘
└───────┬───────┘              ▼
        ▼              标签机 / 小票机 / 激光打印机
     MySQL（配置/模版/按账号打印机绑定）
```

职责：

- **后端**：配置/模版持久化、按运单解析打印数据、权限校验；不生成 PDF、不做预览。
- **前端**：用 C-Lodop 枚举打印机、组装标签/小票 HTML、调用打印、捕获状态、展示结果与重试。
- **C-Lodop**：只负责本机打印服务，不承载业务规则。

---

## 4. 打印数据与业务规则

### 4.1 标签字段映射

标签默认 70mm × 90mm 竖向；横向按 90mm × 70mm 出纸。

| # | 图上内容 | 示例 | 数据来源 | 规则 |
|---|---|---|---|---|
| 1 | 库区号（灰底） | A01 | `biz_waybill_route_node.warehouse_area` | 取路由链首段库区；首段空取链上第一个非空；仍空留空 |
| 2 | 运达网点 | 广州 | `biz_waybill.dest_hub_name` | — |
| 3 | 目的地 | 广州市/白云区 | `dest_city_name + "/" + dest_district_name` | 缺失回落 `dest_name` |
| 4 | 右上「转」角标 | 转 | 路由含外转节点 | 仅外转显示 |
| 5 | 货物/重量/体积 | 货物名称 /100kg/0.2m³ | `goods_name`、`weight`、`volume` | 数值去尾零 |
| 6 | 【发】发货人 | 【发】郑*伟 188****9989 | `sender_name`、`sender_phone` | 电话/姓名脱敏 |
| 7 | 开单网点 | 济南集配 | `biz_waybill.dept_name` | — |
| 8 | 件数序号 | 1/2 | 第 n 张 / 实际打印张数 | 见 §4.5 |
| 9 | 线路/外转 | 线路 | 路由节点 | 含 `route_scope=1 && route_category=2` → 线路；否则外转 |
| 10 | 送货方式 | 自提 | `delivery_method` 字典 | — |
| 11 | 备注 | 备注 | `remark` | 空值灰字「备注」 |
| 12 | 【收】收货人 | 【收】李*荣 188****9989 地址 | `receiver_name`、`receiver_phone`、省市区+地址 | 姓名/电话脱敏，地址完整 |
| 13 | 关联单号 | 25092200006 | `related_no` | — |
| 14 | 条码 | 11470003-1 | `waybill_no` | Code128 |
| 15 | 右下公司 | 济南 | `company_name` | 原样 |
| 16 | 开单时间 | 2025-09-22 17:15:00 | `create_time` | — |
| 17 | 顶部 Logo/公司名 | 君达集配 | 打印配置 | — |
| 18 | 服务热线 | 4006065656 | 打印配置 | — |
| — | 二维码 | — | `waybill_no` | QRCode |

### 4.2 小票字段映射（新版图）

| 行 | 左字段 | 左值 | 右字段 | 右值 | 来源 |
|---|---|---|---|---|---|
| 标题 | — | 君达集配客户联 | — | — | 模版 `title` |
| 头行 | 时间 | 2026-12-02 11:45:00 | 客服 | 4006065656 | `create_time`；配置热线 |
| 1 | 单号 | 11223344 | 跨列 | — | `waybill_no` |
| 2 | 关联单号 | 12345678 | 跨列 | — | `related_no` |
| 3 | 目的地 | 广东省广州市白云区 | 跨列 | — | 省市区，缺失回落 `dest_name` |
| 4 | 运达网点 | 广州 | 电话 | 18888299989 | `dest_hub_name`；到达网点 `sys_dept.phone` |
| 5 | 始发网点 | 济南驰程 | 电话 | 18653171082 | `dept_name`；优先线路 `contact_phone`，再 `service_phone`，再网点 `phone` |
| 6 | 发货人 | 郑先生 | 电话 | 18888238853 | 小票不脱敏 |
| 7 | 收货人 | 李小姐 | 电话 | 18725653533 | 小票不脱敏 |
| 8 | 收货地址 | 广东省广州市********** | 跨列 | — | 完整地址；参考图打码视为样例 |
| 9 | 货物名称 | 跨列 | — | — | `goods_name` |
| 10 | 包装 |  | 件数 |  | `package_type` / `quantity` |
| 11 | 重量 |  | 体积 |  | `weight` / `volume` |
| 12 | 送货方式 |  | 声明价值 |  | 字典 / `declared_value` |
| 13 | 付款方式 |  | 运费合计 |  | 字典 / `total_fee` |
| 14 | 代收款 |  | 到付合计 |  | `cod_amount` / `collect_fee + cod_amount`（Q2） |
| 15 | 是否等通知 |  | 二维码 |  | `wait_notice`；QRCode |
| 16 | 回单数量 |  | 二维码跨行 |  | `need_receipt ? receipt_count : 空` |
| 17 | 运单备注 |  | 二维码跨行 |  | `remark` |
| 18 | 客户签字 |  | 日期 |  | 空白签字区 |
| 底部 | 免责说明 | 参考图文本 | — | — | 模版 `footer_text` |

### 4.3 可显隐字段

`relatedNo`、`dest`、`destHub`、`destHubPhone`、`originHub`、`originHubPhone`、`senderName`、`senderPhone`、`receiverName`、`receiverPhone`、`receiverAddress`、`goodsName`、`package`、`quantity`、`weight`、`volume`、`deliveryMethod`、`declaredValue`、`payMethod`、`totalFee`、`codAmount`、`collectTotal`、`waitNotice`、`receiptCount`、`remark`、`qrCode`、`signature`；模版级：`showTitle`、`showHotline`、`showLogo`、`showFooter`。

成对行（包装/件数等）：只关一侧时另一侧占满整行；两侧都关则整行折叠。

### 4.4 脱敏规则

- 标签：手机号 `前3 + **** + 后4`；姓名 3 字 `首+*+末`、2 字 `首+*`、4 字以上 `首+***+末`；地址完整。
- 小票：电话/姓名/地址完整（客户联）。

### 4.5 份数与边界

- 标签份数 = `min(件数, label_max_copies)`；件数 > 上限只打上限张，界面提示「件数超过上限，仅打印 N 张」；`n/N` 的 N = 实际打印张数。
- 份数输入允许在 `1 ~ 上限` 内修改；件数变化且用户未手动改过时自动跟随；重置后恢复自动。
- 小票份数默认 1，范围 1–20。
- 标签多页：每张内容不同（n/N），用 `NewPage()`；小票同内容，用 `SET_PRINT_COPIES`。

### 4.6 条码/二维码

- 标签条码：Code128，`ADD_PRINT_BARCODE(..., "Code128", waybill_no)`。
- 标签二维码：`ADD_PRINT_BARCODE(..., "QRCode", waybill_no)`。
- 小票二维码：同运单号，放在「是否等通知/回单数量/运单备注」右侧。
- 不依赖图片生成库，使用 C-Lodop 原生条码输出。

---

## 5. 页面设计（无预览）

### 5.1 系统配置 → 打印机配置 Tab

```
系统配置
┌ 基础配置 ┬ 打印机配置 ┐
│ ┌ 一、打印机绑定（当前账号：家伟） ────────────────────────┐
│ │ C-Lodop：● 已连接 6.647 · HTTP 8000   [重新枚举] [测试打印]│
│ │ 标签打印机 [TSC TE244 ▾]  小票打印机 [POS-80C ▾]          │
│ │ 清单打印机 [HP LaserJet Pro M404dn ▾]                     │
│ │ 提示：打印机列表来自本机 C-Lodop；配置按账号保存。          │
│ └──────────────────────────────────────────────────────────┘
│ ┌ 二、标签模版 ─────────────────────────────────────────────┐
│ │ 宽 [70] mm  高 [90] mm  方向 (•竖向 ○横向)                 │
│ │ 最大打印张数 [50]  公司名称 [君达集配]  热线 [4006065656]  │
│ │ Logo [上传]                                                │
│ │ 版式说明：A01 库区 / 广州 运达网点 / …（文字说明，不预览）  │
│ └──────────────────────────────────────────────────────────┘
│ ┌ 三、小票模版 ─────────────────────────────────────────────┐
│ │ 模版列表          │ 编辑区（名称/纸宽/标题/字段显隐/底部）  │
│ │ ● 默认客户联(默认) │ ☑ 单号 ☑ 关联单号 ☑ 目的地 …           │
│ │ ○ 简约客户联      │ [保存模版] [设为默认] [复制] [删除]     │
│ └──────────────────────────────────────────────────────────┘
│                                          [保存全部配置]      │
└──────────────────────────────────────────────────────────────┘
```

- **无预览区**：标签/小票均不做页面预览；配置页只做参数和字段显隐。
- 打印机下拉由 C-Lodop `GET_PRINTER_COUNT/GET_PRINTER_NAME` 填充；未连接时禁用并提示安装/启动。
- 测试打印：直接调用 `PRINT()` 打一张测试页，用结果 toast/弹窗反馈。
- 权限：`system:config:print:view` / `system:config:print:edit`。

### 5.2 开单页

```
底部：
标签打印 [2] 张（默认=件数，最多50）  小票打印 [1] 张
                         [重置] [保存] [保存并打印 ▾]
                                         └ 默认模版 / 默认客户联 / 简约客户联
```

点击「保存并打印」：

1. 校验表单；
2. 调保存接口；
3. **保存成功** → 调 C-Lodop 打印标签、小票；
4. 保存失败 → 不调用任何打印指令；
5. 打印结果弹窗：
   - 全部成功：绿色「保存并打印成功」，显示标签/小票份数与打印机；
   - 部分失败：琥珀色「运单已保存，部分打印失败」，列出失败项和原因，提供「重试失败项」；
   - 保存失败：红色「保存失败，未发送打印任务」，提供「返回修改 / 重试保存」；
6. 成功后可「完成并继续开单」重置表单；打印失败不回滚运单。

### 5.3 结果弹窗（替代预览）

```
┌ 保存并打印 ────────────────────────────────────────────┐
│ ✓ 运单保存成功      YD20261202000001                   │
│ ✓ 标签打印成功      2 张 · TSC TE244                    │
│ ✕ 小票打印失败      POS-80C · 打印机脱机/缺纸           │
│                                                        │
│ 打印明细：单据 / 打印机 / 份数 / 状态 / 说明             │
│                                                        │
│ [重试失败项] [全部重试]              [完成并继续开单]    │
└────────────────────────────────────────────────────────┘
```

- 绝不出现标签/小票图像预览。
- 状态来自 C-Lodop 的 `On_Return` / `PRINT_STATUS_*`，不是前端猜测。
- 保存失败时，标签/小票步骤显示「未执行」。

---

## 6. 接口设计

### 6.1 配置与模版

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/print/config` | 全局配置 + 当前账号打印机绑定 |
| PUT | `/print/config` | 保存全局配置（标签尺寸/方向/上限/公司/热线/默认模版/清单纸张） |
| GET | `/print/user-config` | 当前账号打印机绑定 |
| PUT | `/print/user-config` | 保存当前账号标签/小票/清单打印机名称、C-Lodop 版本 |
| GET | `/print/templates?type=RECEIPT` | 小票模版列表 |
| POST/PUT/DELETE | `/print/templates` | 模版增删改 |
| PUT | `/print/templates/{id}/default` | 设为默认（事务互斥） |
| POST | `/print/logo` | 上传 Logo |

> 打印机枚举不经过后端：前端直接用 C-Lodop API 取本机打印机。

### 6.2 打印数据

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/print/waybills/{id}/task?templateId=&labelCopies=&receiptCopies=` | 返回标签/小票结构化打印数据（无预览、无 PDF） |

响应示例：

```json
{
  "waybillId": 123,
  "waybillNo": "YD20261202000001",
  "label": {
    "copies": 2,
    "paper": { "widthMm": 70, "heightMm": 90, "orientation": "PORTRAIT" },
    "fields": {
      "warehouseArea": "A01", "destHubName": "广州", "dest": "广州市/白云区",
      "goodsName": "货物名称", "weight": 100, "volume": 0.2,
      "senderName": "郑*伟", "senderPhone": "188****9989", "deptName": "济南集配",
      "receiverName": "李*荣", "receiverPhone": "188****9989",
      "receiverAddress": "广东省广州市白云区*****街道",
      "routeType": "线路", "deliveryMethod": "自提",
      "relatedNo": "25092200006", "waybillNo": "YD20261202000001",
      "companyName": "济南", "createTime": "2025-09-22 17:15:00"
    }
  },
  "receipt": {
    "copies": 1,
    "paper": { "widthMm": 80, "heightMm": 0, "orientation": "PORTRAIT" },
    "title": "君达集配客户联",
    "footer": "感谢您对君达集配的认可。…",
    "rows": [
      { "key": "waybillNo", "label": "单号", "value": "11223344", "span": 3 },
      { "key": "destHub", "label": "运达网点", "value": "广州", "rightLabel": "电话", "rightValue": "18888299989" }
    ],
    "show": { "relatedNo": true, "totalFee": false }
  }
}
```

> 后端只给数据，前端 `lodopTemplates.ts` 统一组装 HTML；标签/小票版式只有前端一份实现。

### 6.3 保存接口

复用现有 `POST /operation/waybills`。**打印调用必须在其成功返回之后**；保存失败直接结束，不进入打印流程。

---

## 7. 数据库设计（待审批，不执行）

### 7.1 `sys_print_config`（全局单行）

与 v1.1 相同：标签宽高/方向/上限、公司名、热线、Logo、默认小票模版、清单纸张。无需改动。

### 7.2 `sys_print_template`（小票模版）

与 v1.1 相同：名称、纸宽、标题、`content_json` 显隐、底部说明、默认、状态、排序。

### 7.3 `sys_print_user_config`（按账号存打印机）

```sql
CREATE TABLE `sys_print_user_config` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '账号ID：一个账号一份',
  `label_printer` VARCHAR(128) NULL DEFAULT NULL COMMENT '标签打印机名称',
  `receipt_printer` VARCHAR(128) NULL DEFAULT NULL COMMENT '小票打印机名称',
  `manifest_printer` VARCHAR(128) NULL DEFAULT NULL COMMENT '清单/激光打印机名称',
  `lodop_version` VARCHAR(32) NULL DEFAULT NULL COMMENT '最近一次保存时的C-Lodop版本',
  `last_seen_time` DATETIME NULL DEFAULT NULL COMMENT '最近一次保存/心跳时间',
  `create_by` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '创建人',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '最后修改人',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='按账号保存打印机绑定：打印机名是本机资源，换电脑需重新校验';
```

变化：

- 删除 `agent_id`、`agent_http_url`、`agent_https_url`、`pair_token_cipher`（C-Lodop 不需要配对和自签证书）。
- 增加 `lodop_version`，便于排查“版本过低/证书过期”。
- 仍按 `user_id` 唯一；换电脑时对比本机 C-Lodop 打印机列表，找不到同名打印机要求重选。

### 7.4 权限、数据权限、回滚

- 菜单权限：3417 `system:config:print:view`、3418 `system:config:print:edit`。
- `DataScopeTables.EXEMPT_TABLES` 增加 `sys_print_config`、`sys_print_template`、`sys_print_user_config`；用户配置在服务层强制按 `user_id` 过滤。
- 回滚：删除三张表 + 两条菜单权限 + 代码豁免登记。

---

## 8. 后端实现设计

- 模块：`com.yunshu.modules.print`。
- 实体/Mapper：`SysPrintConfig`、`SysPrintTemplate`、`SysPrintUserConfig`。
- 服务：
  - `PrintConfigService`：配置读写、默认模版事务互斥。
  - `PrintTemplateService`：模版 CRUD、默认模版校验。
  - `PrintUserConfigService`：账号绑定、打印机存在性由前端 C-Lodop 校验。
  - `PrintTaskService`：按运单解析标签/小票数据（库区、线路/外转、脱敏、电话优先级、到付合计）。
- **不引入 PDF 库**、不生成图片、不做预览。
- 校验：标签宽 40–150mm、高 40–200mm、上限 1–200；小票纸宽 58/76/80；模版名称唯一；默认模版唯一。
- 权限：打印任务接口复用运单详情的数据权限，越权 403。

---

## 9. 前端实现设计

### 9.1 文件

修改：
- `views/system/config/index.vue`：新增打印机配置 Tab。
- `views/operation/create/index.vue`：底部份数、保存并打印、结果弹窗。
- `views/transport/loading/components/TripPrintDialog.vue`：若接清单，改为 C-Lodop（Q1）。

新增：
- `components/print/PrintResultDialog.vue`：保存/打印结果、部分失败、重试。
- `components/print/PrinterBindingPanel.vue`
- `components/print/LabelTemplatePanel.vue`
- `components/print/ReceiptTemplatePanel.vue`
- `api/print.ts`、`types/print.ts`
- `utils/lodop.ts`：加载/获取 C-Lodop、枚举打印机、打印、状态轮询。
- `utils/lodopTemplates.ts`：标签/小票 HTML 组装（简单表格 + 绝对定位，适配 C-Lodop）。
- 静态资源：官方 `LodopFuncs.js`（本地托管，随系统版本发布）。

删除/不再使用：
- `printAgent.ts`、PDF Blob 下载、`PrintPreviewDialog`、所有预览区/预览接口。

### 9.2 C-Lodop 封装

```ts
// utils/lodop.ts
export function getLodopSafe() {
  const lodop = (window as any).getLodop?.();
  if (!lodop) throw new Error('CLODOP_NOT_READY');
  return lodop;
}
export function listPrinters() {
  const l = getLodopSafe();
  const count = l.GET_PRINTER_COUNT();
  const list = [];
  for (let i = 0; i < count; i++) list.push(l.GET_PRINTER_NAME(i));
  return list;
}
export function printLabel(task) {
  const l = getLodopSafe();
  l.PRINT_INIT('标签打印');
  l.SET_PRINT_MODE('ERROR_MESSAGE_SILENT', true);
  l.SET_PRINT_MODE('CATCH_PRINT_STATUS', true);
  l.SET_PRINTER_INDEX(task.printer);
  l.SET_PRINT_PAGESIZE(task.orientation === 'LANDSCAPE' ? 2 : 1,
    task.paperWidth * 10, task.paperHeight * 10,
    task.orientation === 'LANDSCAPE' ? 'Label90x70' : 'Label70x90');
  l.SET_PRINT_COPIES(1);
  task.pages.forEach((html, idx) => {
    if (idx > 0) l.NewPage();
    l.ADD_PRINT_HTM(0, 0, '100%', '100%', html);
    l.ADD_PRINT_BARCODE(/* 条码坐标 */);
    l.ADD_PRINT_BARCODE(/* 二维码坐标 */);
  });
  return l.PRINT();
}
export function printReceipt(task) {
  const l = getLodopSafe();
  l.PRINT_INIT('小票打印');
  l.SET_PRINT_MODE('ERROR_MESSAGE_SILENT', true);
  l.SET_PRINT_MODE('CATCH_PRINT_STATUS', true);
  l.SET_PRINTER_INDEX(task.printer);
  l.SET_PRINT_PAGESIZE(3, task.paperWidth * 10, 0, '');
  l.SET_PRINT_COPIES(task.copies);
  l.ADD_PRINT_HTM(0, 0, '100%', '100%', task.html);
  return l.PRINT();
}
```

### 9.3 保存并打印流程

```
点击保存并打印
 → 表单校验
 → POST /operation/waybills
 → 失败：弹「保存失败」，不调用 C-Lodop
 → 成功：GET /print/waybills/{id}/task
 → 组装标签 HTML（N 页） / 小票 HTML
 → C-Lodop 打印标签（指定标签打印机）
 → C-Lodop 打印小票（指定小票打印机）
 → On_Return / 状态轮询聚合
 → 结果弹窗：成功 / 部分失败 / 保存失败
 → 成功：重置表单；失败：保留表单，可重试
```

### 9.4 结果反馈

- 标签、小票分别记录：`pending / printing / success / failed / skipped`。
- 失败原因来自 C-Lodop 状态码/描述、打印机不存在、纸张不支持、保存接口错误。
- 「重试失败项」只重打失败的单据，不重新保存运单。
- 「完成并继续开单」仅在保存成功后出现。
- 不使用任何 `PREVIEW()` 调用。

---

## 10. 实施阶段与验收

| 阶段 | 内容 |
|---|---|
| P0 | DDL + 配置/模版/账号绑定 CRUD + 权限 |
| P1 | 打印数据接口（标签/小票数据解析） |
| P2 | 系统配置「打印机配置」Tab（C-Lodop 枚举） |
| P3 | 开单页保存并打印 + 结果弹窗 + 重试 |
| P4 | C-Lodop 联调：标签/小票/清单、纸张/份数/状态 |
| P5 | 清单/装车单接入（按 Q1） |

验收：

1. HTTP 测试环境：不装证书，C-Lodop 8000 出纸。
2. HTTPS 生产环境：C-Lodop 8443 出纸，不安装自签证书；证书过期时升级 C-Lodop。
3. 保存失败时，C-Lodop 未被调用（无打印任务）。
4. 保存成功后自动打印标签 N 张、小票 M 张；标签每张 n/N 正确。
5. 标签份数超过上限只打上限张。
6. 小票字段显隐、纸宽、默认模版生效。
7. 打印机不存在/离线/缺纸/纸张不支持时，结果弹窗给出明确原因。
8. 部分失败可只重试失败项；运单不回滚。
9. 页面不存在任何打印预览区和预览弹窗。
10. 越权不能打印他人运单；无权限不能改配置。

---

## 11. 确认清单

### 11.1 已拍板

| 事项 | 结论 |
|---|---|
| 打印通道 | C-Lodop（官方本地打印服务） |
| 预览 | 标签/小票都不做预览 |
| 保存与打印顺序 | 先保存成功，再打印；保存失败不打印 |
| 打印机配置粒度 | 按账号 |
| 标签份数 | `min(件数, 上限)`；超上限只打上限；分母=实际张数 |
| 按钮文案 | 「保存并继续开单」改为「保存并打印」 |

### 11.2 仍需确认（2 项）

| # | 事项 | 选项 | 建议 |
|---|---|---|---|
| Q1 | 运输清单/装车单范围 | 本期只做打印机配置 / 本期同时接入 C-Lodop 打印 | 本期只做配置，装车单下一期接入 |
| Q2 | 小票「到付合计」 | `collect_fee + cod_amount` / 仅 `collect_fee` | 两者相加，与提货「应收合计」同口径 |

---

## 12. 附录：C-Lodop 关键调用清单

```js
// 1. 取打印机
const l = getLodop();
const n = l.GET_PRINTER_COUNT();
const names = Array.from({length:n}, (_,i)=>l.GET_PRINTER_NAME(i));

// 2. 标签（竖向 70×90，N 页）
l.PRINT_INIT('标签打印');
l.SET_PRINT_MODE('ERROR_MESSAGE_SILENT', true);
l.SET_PRINT_MODE('CATCH_PRINT_STATUS', true);
l.SET_PRINTER_INDEX('TSC TE244');
l.SET_PRINT_PAGESIZE(1, 700, 900, 'Label70x90');
l.SET_PRINT_COPIES(1);
for (let i=0;i<N;i++) {
  if (i>0) l.NewPage();
  l.ADD_PRINT_HTM(0,0,'100%','100%', labelHtml(i+1, N));
  l.ADD_PRINT_BARCODE(0,0,0,0,'Code128', waybillNo); // 坐标为实际布局值
  l.ADD_PRINT_BARCODE(0,0,0,0,'QRCode', waybillNo);
}
const job = l.PRINT();

// 3. 小票（80mm，宽度固定、高度自适应）
l.PRINT_INIT('小票打印');
l.SET_PRINT_MODE('ERROR_MESSAGE_SILENT', true);
l.SET_PRINT_MODE('CATCH_PRINT_STATUS', true);
l.SET_PRINTER_INDEX('POS-80C');
l.SET_PRINT_PAGESIZE(3, 800, 0, '');
l.SET_PRINT_COPIES(1);
l.ADD_PRINT_HTM(0,0,'100%','100%', receiptHtml);
l.PRINT();

// 4. 状态（示例）
l.On_Return = function(taskId, value) { /* value 为任务结果 */ };
const code = l.GET_VALUE('PRINT_STATUS_CODE', job);
const desc = l.GET_VALUE('PRINT_STATUS_DESCRIPTION', job);
const success = l.GET_VALUE('PRINT_STATUS_SUCCESS', job);
```

> 具体条码/二维码坐标按标签版式计算；HTML 使用简单表格和内联样式，避免 C-Lodop 渲染引擎不支持的 CSS。

---

## 13. 参考（官方 C-Lodop 资料）

- [单独使用 C-Lodop 如何设置（官方 FAQ 34）](http://m.c-lodop.com/faq/pp34.html)
- [控制纸张大小和连续打印（官方样例 5）](http://www.c-lodop.com/demolist/PrintSample5.html)
- [获得打印设备和选择打印机输出（官方样例 7）](https://www.lodop.net/demolist/PrintSample7.html)
- [获得打印状态及控制打印（官方样例 45）](https://www.lodop.net/demolist/PrintSample45.html)
- [C-Lodop HTTPS 与 SSL 证书说明（官方 Blog 21）](http://www.c-lodop.com/blogs/Blog021.html)
- [Lodop 升级注意事项（官方 Blog 20）](http://www.c-lodop.com/blogs/Blog020.html)
- [C-Lodop 技术手册（安装与端口设置）](https://liuxufei.gitbooks.io/c-lodop/content/)
- [C-Lodop 官方下载](https://www.lodop.net/download.html)
