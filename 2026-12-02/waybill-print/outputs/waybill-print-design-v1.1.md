# 开单打印功能设计方案 v1.1

> 目标工程：`/Users/apple/Desktop/君达文件/yunshu-system`（Spring Boot 3 + MyBatis-Plus + Vue3 + Element Plus）
> 日期：2026-12-02
> 状态：**家伟已拍板主要口径，待确认「本地证书方案 / 清单范围 / 到付合计口径」三项**。本文只做设计，不写业务代码、不执行 DDL/DML。
> 参考图：标签 `3779aa94-...image.png`；小票 `fd4855a6-...image.png`（新版，旧版作废）。
>
> v1.1 变更：打印通道确定为本地云打印插件、绝不使用浏览器打印对话框；生产 HTTPS + 测试 HTTP 双环境；打印机配置改为按账号；标签份数上限规则确定；待拍板项收敛为短清单。

---

## 1. 目标与范围

### 1.1 本期目标

1. 系统配置新增「打印机配置」Tab：绑定标签打印机、小票打印机、清单打印机；配置标签模版、小票模版，保存到数据库。
2. 开单页把「保存并继续开单」改为「保存并打印」，右侧带下拉选择小票模版；未选择时使用默认模版。
3. 开单页底部新增「标签打印数量」「小票打印数量」：标签默认 = `min(货物件数, 上限)`，超过上限只打上限张，低于上限按实际件数打印；小票默认 1。上限放打印配置（默认 50）。
4. 保存后按标签模版打标签、按小票模版打小票；运输清单等 A4 单据走清单打印机（激光）。
5. 打印统一走本机「云打印插件」，**任何情况都不使用浏览器打印对话框**；同时兼容 HTTP 测试环境与 HTTPS 生产环境。

### 1.2 不在本期范围

- 打印代理安装包的打包/签名/自动更新（本期只定义接口契约与部署要求）。
- 除开单外其他业务单据的模板化改造（装车单/运输清单是否本期接入，见 §11.3 Q2）。
- 打印审计表、打印次数统计（需求未提，避免过度设计）。

---

## 2. 关键前提与技术约束（请先看这一节）

### 2.1 浏览器无法直接枚举/指定本机打印机

这是硬限制：浏览器 JS 没有「列出操作系统打印机」「静默打印到指定打印机」的标准 API。现有装车单打印（`frontend/src/views/transport/loading/components/TripPrintDialog.vue`）用的是 `window.open + window.print()`，只能弹系统打印对话框让用户手选打印机。

因此需求 1 的「从电脑已连接的打印机中选择」和需求 2 的「保存并打印直接出纸」**无法只靠当前 Web 前端实现**。家伟已拍板：**走本地打印代理，以「云打印插件」形式安装，绝不使用浏览器打印对话框。**

| 方案 | 做法 | 结论 |
|---|---|---|
| **A. 本地云打印插件（已选定）** | 开单电脑装常驻插件，页面通过本地 HTTP/HTTPS 接口取打印机列表并提交 PDF | **采用** |
| B. 浏览器打印对话框 | `window.print()` / PDF 预览后手动打印 | **明确禁止**，不作为任何降级路径 |
| C. QZ Tray 等第三方打印桥 | 引入现成客户端 | 不采用，避免授权与二次封包 |
| D. WebUSB/WebSerial 直连打印机 | 浏览器直发 ESC/POS、TSPL/ZPL | 不采用，兼容性差 |

插件承担两件事：**枚举操作系统打印机**、**把 PDF 打到指定打印机**。配置页的打印机下拉只认插件返回值，不再提供「手输打印机名」的假选择。

### 2.2 双环境：HTTP 测试 + HTTPS 生产

家伟补充约束：**测试环境不走 HTTPS，也必须能正常打印；测试环境不安装任何证书。** 因此插件必须双协议监听，页面按当前协议自动选端点。

#### 2.2.1 协议与端点矩阵

| 页面协议 | 页面调用端点 | 是否要证书 | 说明 |
|---|---|---|---|
| `http://`（测试/内网） | `http://127.0.0.1:17890` | **不需要** | 同协议，无混合内容；测试包常开，生产包默认关闭 |
| `https://`（生产） | `https://127.0.0.1:17891` | 需要一次性信任本地证书 | HTTPS 页面不能调 HTTP 回环（混合内容） |

插件同时监听两个端口：

- `17890`：HTTP，测试环境专用，也可作为生产排障口（生产安装包可配置关闭）；
- `17891`：HTTPS，生产使用，使用插件本机生成的证书。

**协议探测逻辑**（前端 `printAgent.ts`）：

1. 读 `window.location.protocol`；
2. `http:` → 先探测 `http://127.0.0.1:17890/api/health`，超时 1.5s；
3. `https:` → 先探测 `https://127.0.0.1:17891/api/health`，超时 1.5s；
4. 探测成功再拉 `GET /api/printers`；
5. 不做「HTTPS 失败就偷偷改 HTTP」的跨协议回落：HTTPS 页面调 HTTP 会被浏览器直接拦截，静默回落只会制造误判。失败时按 §2.2.5 给出明确诊断；
6. 端点允许在账号配置里覆盖端口（默认 17890/17891），便于现场改端口。

#### 2.2.2 生产 HTTPS 方案 P1：本地 HTTPS + 自签证书一次性信任（推荐）

**证书生成**

- 插件首次安装时本机生成，不上传私钥、不在安装包内共享证书：
  - 自签叶子证书，`Subject/SAN` 同时包含 `IP:127.0.0.1` 与 `DNS:localhost`（现代浏览器只认 SAN，不认 CN）；
  - RSA 2048 或 ECC P-256，有效期 10 年；
  - 私钥 ACL 仅当前用户可读，存插件安装目录/用户数据目录。
- 也支持「本地根 CA + 叶子证书」模式：根 CA 10 年、叶子 2 年自动轮换，浏览器只信任一次根 CA，后续轮换不再打扰用户。两种模式安装包二选一，默认用**自签叶子（实现简单、无私钥签发风险）**。
- 证书指纹在插件托盘和系统配置页同时展示，用户可核对，防止本机被冒充。

**证书信任与分发**

| 方式 | 操作 | 权限 | 适用 |
|---|---|---|---|
| 当前用户信任（默认） | `certutil -addstore -user Root cert.cer`（Windows）；macOS `security add-trusted-cert -k login.keychain-db` | 不需要管理员 | 单用户开单电脑 |
| 全机信任 | `certutil -addstore Root cert.cer` / 组策略推送 | 需要管理员 | 多人共用电脑、批量部署 |
| 企业统一分发 | 域控 GPO / MDM 推送根证书 | IT 管理员 | 多网点、规模化 |

注意：

- Chrome / Edge 在 Windows/macOS 通常使用操作系统证书库，把证书（自签叶子或本地根 CA）加入受信任根即可；
- **Firefox 使用自有证书库**，需要单独导入或企业策略，部署时要在验收清单里注明；
- 证书只用于 `127.0.0.1`，不对外网暴露；插件只监听回环地址。

**首次配对（防止任意网页调用本机打印）**

1. 插件安装后托盘显示 6 位配对码（10 分钟有效、一次性）；
2. 配置页点「连接云打印插件」，输入配对码；
3. 页面调 `POST https://127.0.0.1:17891/api/pairing`，携带 `{code, origin}`；插件校验来源白名单后返回 `agentId + token`；
4. 页面把 `agentId/token/端点` 保存到后端账号配置（token 加密存储），同一账号换浏览器可复用；
5. 后续所有请求带 `X-Print-Token`；插件同时校验 `Origin` 白名单，双重限制；
6. 换电脑/重装插件后 `agentId` 变化，页面提示重新配对，不静默失败。

**CORS / Private Network Access**

- 插件对白名单 Origin 返回 `Access-Control-Allow-Origin`、`Access-Control-Allow-Headers: X-Print-Token, Content-Type`；
- 处理 `OPTIONS` 预检；对 PNA 预检返回 `Access-Control-Allow-Private-Network: true`；
- Chrome 新版本可能弹「允许访问本地网络」权限，配置页要给出允许指引；
- 只接受 `application/pdf`，PDF ≤ 20MB。

**失败诊断与降级（不使用浏览器打印）**

| 失败现象 | 诊断 | 处理 |
|---|---|---|
| 连不上 17891 | 插件未启动/端口被占 | 启动插件、检查端口；订单已保存，可重试 |
| `ERR_CERT_AUTHORITY_INVALID` | 证书未信任 | 引导安装证书（安装包一键/下载证书），核对指纹 |
| PNA 权限被拒 | 浏览器本地网络权限未允许 | 站点设置里允许，刷新重试 |
| 401 | token 失效/换电脑 | 重新配对 |
| 打印机不存在/离线 | 账号配置的打印机名在本机不存在 | 重新选择打印机；**不回落默认打印机** |

**明确：所有失败都不弹浏览器打印对话框。** 订单保存不受影响，打印任务可重试；生产环境如插件长期不可用，由 IT 用插件自带「测试打印/日志」排障。

**部署成本与风险**

- 成本：每台开单电脑装一次插件；证书信任可随安装包静默完成（当前用户）或由 IT 批量推送。
- 风险：证书安装是敏感操作，部分企业安全软件会拦截；Firefox 需额外处理；PNA 权限提示需要用户点一次；证书私钥泄露只影响本机回环，风险可控。

#### 2.2.3 生产 HTTPS 方案 P3：云端打印中继（规模化备选）

插件不监听本地端口，而是**主动出站长连接**到后端（`wss://<域名>/api/v1/print/agent`），后端把打印任务推给插件，插件出纸。

- 优点：彻底没有混合内容、证书信任、PNA 问题；插件可在 NAT 后；可集中监控、远程排障、离线排队。
- 缺点：后端要新增 WebSocket/任务队列/任务表；打印链路依赖后端在线；实现量明显大于 P1。
- 适用：多网点、IT 不允许安装根证书、需要远程运维时。
- 成本/风险：中高；需要处理插件鉴权、任务重试、任务保留期与清理。

#### 2.2.4 备选 P2：浏览器扩展 + Native Messaging

浏览器扩展通过 `chrome.runtime.connectNative` 调本机插件，页面只与扩展通信，不直接访问 localhost。

- 优点：无证书、无混合内容。
- 缺点：Chrome/Edge 扩展需企业策略统一安装；Firefox/Safari 另做；扩展审核与版本管理成本高。
- 适用：已有企业浏览器统一管理能力的场景；一般不推荐。

#### 2.2.5 测试环境：零证书

- 测试环境页面是 `http://`，插件只走 `17890` HTTP 监听；
- 安装包提供 `http-only` 模式（或默认双监听但 HTTPS 未生成证书也不影响 HTTP）；
- **测试环境不需要安装任何证书、不需要改浏览器设置**；
- 配对 token 仍然需要（防止任意网页调用），但配对码由托盘显示，纯本地操作；
- 如果测试环境插件未启动，页面提示「云打印插件未连接」，保存运单不受影响。

#### 2.2.6 建议

- **默认采用 P1（本地 HTTPS + 自签证书一次性信任）**：改动集中在插件与部署，后端/前端最简单，符合当前「本地打印代理」定位。
- 若确认开单电脑数量多、跨网点、IT 不接受装证书，则改 P3 云端中继。
- 这条需要家伟拍板（见 §11 确认清单第 1 项）。

### 2.3 打印内容由谁渲染

建议**后端统一生成 PDF**，前端只做预览与把 PDF 交给打印代理。原因：

- 标签/小票版式只有一份实现，配置页预览与真实打印不会两套样式跑偏；
- 多份打印天然是多页 PDF，`份数 = 页数`，打印插件不用理解业务；
- 条码、二维码、中文字体在后端可控；
- 前端只需把 PDF 交给插件，不承担排版；PDF 预览仅用于核对，**不作为打印通道**。

代价：后端新增 PDF 生成依赖与中文字体资源（见 §8）。

---

## 3. 总体架构

```
┌──────────────────────────┐
│ Vue3 开单页 / 系统配置页  │
│  - 配置读写               │
│  - 获取打印机列表         │
│  - PDF 预览（仅核对）     │
└───────┬──────────┬───────┘
        │ HTTPS     │ 按页面协议选择：
        │           │  https → https://127.0.0.1:17891
        ▼           │  http  → http://127.0.0.1:17890
┌───────────────┐  ▼
│ Spring Boot   │  ┌─────────────────────────────┐
│  - 打印配置    │  │ 本机云打印插件 Print Agent   │
│  - 小票模版    │  │  - HTTP 17890 / HTTPS 17891  │
│  - 标签/小票   │  │  - 枚举 OS 打印机            │
│    PDF 渲染    │  │  - 配对 token + Origin 白名单│
│  - 权限/数据   │  │  - 接收 PDF + 打印机名出纸   │
└───────┬───────┘  └───────────┬─────────────────┘
        ▼                      ▼
     MySQL（全局配置 / 模版 / 按账号打印机绑定）
```

职责边界：

- **后端**：配置与模版持久化、按运单数据渲染 PDF、权限校验、打印数据取值规则、账号级打印机绑定。
- **前端**：配置界面、开单页交互、协议探测与配对、调用本机插件、PDF 预览、失败诊断提示。
- **云打印插件**：枚举打印机、双协议监听、证书与配对、把 PDF 打到指定打印机；不承载业务规则。

---

## 4. 打印数据与业务规则

### 4.1 标签字段映射（按标签参考图逐项）

标签默认 70mm × 90mm 竖向；横向时宽高对调。

| # | 图上内容 | 示例 | 数据来源 | 规则/备注 |
|---|---|---|---|---|
| 1 | 库区号（灰底） | A01 | `sys_route.warehouse_area`，取运单路由快照 `biz_waybill_route_node.warehouse_area` | 取路由链**首段**库区；首段为空时取链上第一个非空值；仍为空留空 |
| 2 | 运达网点名称 | 广州 | `biz_waybill.dest_hub_name` | 到达网点 |
| 3 | 目的地 | 广州市/白云区 | `dest_city_name + "/" + dest_district_name` | 缺失回落 `dest_name` |
| 4 | 右上角「转」角标 | 转 | 路由含外转节点 | 仅外转时显示；线路不显示（默认口径） |
| 5 | 货物名称/重量/体积 | 货物名称 /100kg/0.2m³ | `goods_name`、`weight`、`volume` | 格式 `{货物名称} /{重量}kg/{体积}m³`，数值去尾零 |
| 6 | 【发】发货人 | 【发】郑*伟 188****9989 | `sender_name`、`sender_phone` | 姓名/电话脱敏规则见 §4.5 |
| 7 | 开单网点/始发网点 | 济南集配 | `biz_waybill.dept_name` | 开单时快照 |
| 8 | 件数序号 | 1/2 | 第 n 张 / 实际打印张数 | 见 §4.6 |
| 9 | 线路/外转 | 线路 | 路由节点判定 | 规则见 §4.2 |
| 10 | 送货方式 | 自提 | `delivery_method` → 字典（送货/自提/大车直送） | 需求原文「送货费方」按送货方式理解 |
| 11 | 备注 | 备注 | `biz_waybill.remark` | 显示备注内容；空值时显示灰色「备注」占位 |
| 12 | 【收】收货人 | 【收】李*荣 188****9989 广东省广州市白云区*****街道 | `receiver_name`、`receiver_phone`、`receiver_province_name + city + district + receiver_address` | 姓名/电话脱敏，地址完整（§4.5） |
| 13 | 关联单号 | 25092200006 | `biz_waybill.related_no` | 空则留空 |
| 14 | 条码 + 条码号 | 11470003-1 | `biz_waybill.waybill_no` | Code128；条码下方文本同运单号 |
| 15 | 右下角公司（蓝框） | 济南 | `biz_waybill.company_name`（所属分公司快照） | 原样打印，不截简称 |
| 16 | 开单日期时间 | 2025-09-22 17:15:00 | `biz_waybill.create_time` | `yyyy-MM-dd HH:mm:ss` |
| 17 | 顶部 Logo + 公司名 | 君 / 君达集配 | 打印配置 `logo_file_path`、`company_name` | 配置页维护 |
| 18 | 服务热线 | 4006065656 | 打印配置 `service_hotline` | 配置页维护 |
| — | 中央二维码 | — | `waybill_no` | 默认内容=运单号；未来可扩展为扫码跳转 URL |

### 4.2 「线路 / 外转」判定

按路由快照 `biz_waybill_route_node`：

- 只要存在 `route_scope = 1`（短驳/干线）且 `route_category = 2`（干线）的节点 → 显示 **线路**；
- 否则 → 显示 **外转**。

即「路由中含有干线路由的即为线路，其他为外转」，与需求原文一致。末段 `route_scope = 2` 的外转/直达节点不参与「线路」判定，只用于「转」角标（若确认角标=外转）。

### 4.3 小票字段映射（按新版小票图逐行）

小票默认纸宽 80mm，行高随内容自适应；每份一张，多份为多页 PDF。

| 行 | 左字段 | 左值 | 右字段 | 右值 | 数据来源 |
|---|---|---|---|---|---|
| 标题 | — | 君达集配客户联 | — | — | 模版 `title` |
| 头行 | 开单时间 | 2026-12-02 11:45:00 | 客服 | 4006065656 | `create_time`；配置 `service_hotline` |
| 1 | 单号 | 11223344 | （值跨列） | — | `waybill_no` |
| 2 | 关联单号 | 12345678 | （值跨列） | — | `related_no` |
| 3 | 目的地 | 广东省广州市白云区 | （值跨列） | — | 省+市+区，缺失回落 `dest_name` |
| 4 | 运达网点 | 广州 | 电话 | 18888299989 | `dest_hub_name`；`sys_dept.phone`（网点机构预留电话） |
| 5 | 始发网点 | 济南驰程 | 电话 | 18653171082 | `dept_name`；**优先取对应线路联系电话 `sys_route.contact_phone`，空则 `service_phone`，再空取始发网点 `sys_dept.phone`** |
| 6 | 发货人 | 郑先生 | 电话 | 18888238853 | `sender_name` / `sender_phone`（小票不脱敏） |
| 7 | 收货人 | 李小姐 | 电话 | 18725653533 | `receiver_name` / `receiver_phone`（小票不脱敏） |
| 8 | 收货地址 | 广东省广州市********** | （值跨列） | — | 省+市+区+详细地址，完整打印；参考图打码视为样例 |
| 9 | 货物名称 | （跨列） | — | — | `goods_name` |
| 10 | 包装 |  | 件数 |  | `package_type` / `quantity` |
| 11 | 重量 |  | 体积 |  | `weight` / `volume` |
| 12 | 送货方式 |  | 声明价值 |  | `delivery_method` 字典 / `declared_value` |
| 13 | 付款方式 |  | 运费合计 |  | `pay_method` 字典 / `total_fee` |
| 14 | 代收款 |  | 到付合计 |  | `cod_amount` / `collect_fee + cod_amount`（与提货「应收合计」同口径，默认采用） |
| 15 | 是否等通知 |  | 二维码 |  | `wait_notice` 是/否；二维码默认内容=运单号 |
| 16 | 回单数量 |  | （二维码跨行） |  | `need_receipt = 1 ? receipt_count : 空` |
| 17 | 运单备注 |  | （二维码跨行） |  | `remark` |
| 18 | 客户签字： |  | 日期： |  | 空白签字区 |
| 底部 | 感谢语 + 免责说明 | 感谢您对君达集配的认可。无包装货物，保丢不保损……最高不超过3000元 | — | — | 模版 `footer_text`，配置页可改 |

> 说明：参考图右侧三行灰字（「网点机构里预留的电话」「默认取对应线路的手机号……」「此部分内容在打印配置中配置」）是需求批注，**不打印**。二维码是新版小票新增元素。

### 4.4 小票可显隐字段

需求明确「有些信息不允许客户看，需要隐藏」。以下字段逐项开关，默认全开；某行左右都关闭时整行折叠：

`relatedNo`、`dest`、`destHub`、`destHubPhone`、`originHub`、`originHubPhone`、`senderName`、`senderPhone`、`receiverName`、`receiverPhone`、`receiverAddress`、`goodsName`、`package`、`quantity`、`weight`、`volume`、`deliveryMethod`、`declaredValue`、`payMethod`、`totalFee`、`codAmount`、`collectTotal`、`waitNotice`、`receiptCount`、`remark`、`qrCode`、`signature`。

另外模版级开关：`showLogo`、`showHotline`、`showTitle`、`showFooter`。

**行折叠规则**：左右成对的行（10–14），若只关一侧，另一侧占满整行；若关两侧，整行不渲染、后续行上移。单值跨列行（1–3、8、9）关闭即整行消失。

### 4.5 脱敏规则

| 字段 | 标签 | 小票 |
|---|---|---|
| 手机号 | 11 位：前 3 + `****` + 后 4，如 `188****9989` | 完整显示 |
| 姓名 | 3 字：首字 + `*` + 末字（郑*伟、李*荣）；2 字：首字+`*`；4 字及以上：首字 + `***` + 末字 | 完整显示 |
| 收货地址 | 完整打印（送货需要） | 完整打印（客户联） |
| 银行卡号 | 标签不打印 | 小票不打印 |

> 已按最佳实践定稿：**标签只脱敏电话与姓名，地址完整；小票全部完整。** 参考图的 `**********` 视为样例打码，不作为脱敏依据。若后续业务要求小票也脱敏，按模版开关扩展，不改版式。

### 4.6 打印份数与边界（已拍板）

- **标签份数 = `min(货物件数, label_max_copies)`**：
  - 件数 ≤ 上限：按实际件数打印；
  - 件数 > 上限：只打上限张，界面提示「件数超过上限，仅打印 N 张」；不补打；
  - 标签上的 `n/N` 分母 `N` = **本次实际打印张数**（件数 100、上限 50 时显示 `n/50`，不显示 `n/100`）；
  - 份数输入框默认按上述规则带出，允许在 `1 ~ 上限` 内修改，不允许超过上限；
  - 件数变化且用户未手动改过时自动跟随；手动改过后保持用户值，重置表单恢复自动。
- **小票份数**：默认 1，范围 `1 ~ 20`（上限可放配置，先按 20 实现）。
- **清单**：A4 激光打印，份数默认 1，不随开单自动打印（除非 Q2 确认自动带出）。
- 任一份数为 0 视为不打印该类单据；两类都为 0 时「保存并打印」退化为「保存」并提示。

### 4.7 条码与二维码

- 标签条码：Code128，内容 = `waybill_no`；下方文本同号；条码高度约 8mm。
- 标签二维码：默认内容 = `waybill_no`（扫码枪/小程序可直接定位运单）；未来若需扫码跳转，改为 `https://<域名>/waybill?no=...`，作为模版配置项扩展。
- 小票二维码：建议内容同运单号；位置在「是否等通知/回单数量/运单备注」右侧，跨 3 行，约 18mm × 18mm。
- 后端用 ZXing 生成条码/二维码位图，嵌入 PDF。

---

## 5. 页面设计

### 5.1 系统配置 → 打印机配置 Tab

入口：现有 `/system/config`（`frontend/src/views/system/config/index.vue`），新增 Tab「打印机配置」，排在「基础配置」后。

```
系统配置
┌ 基础配置 ┬ 打印机配置 ┐
│                        │
│ ┌ 一、打印机绑定（当前账号：家伟；连接：HTTP 测试环境） ─────┐
│ │ 云打印插件：● 已连接 v1.0.0  [重新探测] [配对] [测试打印]  │
│ │ 标签打印机  [请选择打印机 ▾]  （必填，标签 70×90）         │
│ │ 小票打印机  [请选择打印机 ▾]  （必填，小票 80mm）          │
│ │ 清单打印机  [请选择打印机 ▾]  （选填，A4 激光）            │
│ │ 提示：打印机列表读取自本机，配置按账号保存；换电脑未找到    │
│ │       同名打印机时会要求重新选择，不静默回落。             │
│ └──────────────────────────────────────────────────────────┘
│ ┌ 二、标签模版 ─────────────────────────────────────────────┐
│ │ 宽度 [70] mm   高度 [90] mm   方向 (•竖向 ○横向)           │
│ │ 最大打印张数 [50] 张                                      │
│ │ 公司名称 [君达集配]  服务热线 [4006065656]  [上传 Logo]    │
│ │ 预览：┌──────────────┐                                   │
│ │       │  70×90 实时预览 │   [刷新预览]                    │
│ │       └──────────────┘                                   │
│ └──────────────────────────────────────────────────────────┘
│ ┌ 三、小票模版 ─────────────────────────────────────────────┐
│ │ 模版列表              │ 编辑区                             │
│ │ ● 默认客户联（默认）   │ 名称 [默认客户联]                  │
│ │ ○ 简约客户联          │ 纸张宽度 [80mm ▾]                  │
│ │                       │ 标题 [君达集配客户联]              │
│ │ [+ 新增] [复制] [删除] │ 显示字段：☑单号 ☑关联单号 ☑目的地… │
│ │                       │ 底部说明 [......................]  │
│ │                       │ [预览] [保存] [设为默认]           │
│ └──────────────────────────────────────────────────────────┘
│                                          [保存全部配置]      │
└──────────────────────────────────────────────────────────────┘
```

交互要点：

1. 进入页面先按 `window.location.protocol` 探测插件：
   - `http:` → `http://127.0.0.1:17890/api/health`（测试环境，零证书）；
   - `https:` → `https://127.0.0.1:17891/api/health`（生产，需证书信任）；
   - 已连接：下拉从 `GET /api/printers` 加载，显示打印机名、是否默认、状态；
   - 未连接：下拉禁用，按 §2.2.2 表格给出「未启动 / 证书未信任 / PNA 未允许 / 未配对」诊断，**不提供手输打印机名，不提供浏览器打印**。
2. 账号绑定：打印机配置存 `sys_print_user_config`，一个账号一份（见 §7.3）；换电脑登录时若配置的打印机在本机不存在，下拉标红并要求重新选择，保存前校验。页头显示当前账号与连接协议（HTTP/HTTPS）。
3. 配对：首次使用点「配对」，输入插件托盘显示的 6 位配对码；配对成功后 token 存后端账号配置，页面所有插件请求带 `X-Print-Token`。
4. 「测试打印」：用当前标签/小票模版 + 样例数据生成 PDF，直接发给对应打印机，返回成功/失败原因。
5. 标签尺寸/方向变更后，预览 300ms 防抖刷新；宽度范围建议 40–150mm，高度 40–200mm。
6. 小票模版切换时，未保存的编辑要提示「有未保存修改」；默认模版不可删除、不可停用，必须先设其他模版为默认。
7. 权限：查看 `system:config:print:view`，编辑/保存 `system:config:print:edit`；无编辑权限时全部只读。

### 5.2 标签模版配置

只做一套标签版式，可配置项：

- 宽度（默认 70mm）、高度（默认 90mm）；
- 方向：竖向 / 横向（横向时实际打印页面宽高对调）；
- 最大打印张数（默认 50，正整数，建议 1–200）；
- 公司名称（默认「君达集配」）、服务热线（默认 4006065656）、Logo（上传图片，PNG/JPG，≤1MB，建议透明底）。

版式本身固定（按参考图），不做拖拽设计器，避免过度设计。

### 5.3 小票模版配置

支持多个模版，字段：

- 模版名称（唯一，必填）；
- 纸张宽度：58 / 76 / 80mm（默认 80）；
- 标题（默认「君达集配客户联」）；
- 标题/热线/Logo/底部说明 显隐；
- 逐字段显隐（§4.4）；
- 底部说明文本（多行，默认参考图免责声明）；
- 是否默认（全局唯一）；
- 启用/停用、排序。

列表操作：新增、复制、删除、设为默认、预览。删除默认模版前必须先指定新默认；最后一套启用模版不允许删除/停用。

### 5.4 开单页改造

现状：底部只有 `[重置] [保存] [保存并继续开单]`（`frontend/src/views/operation/create/index.vue` 第 501–508 行）。家伟已确认：把「保存并继续开单」改成「保存并打印」。

改造后底部：

```
┌ 底部操作栏 ───────────────────────────────────────────────────────────┐
│ 运费合计=运费+送货费+…（原提示）                                        │
│ 标签打印 [ 2 ] 张（默认=件数，最多 50）  小票打印 [ 1 ] 张              │
│                              [重置] [保存] [保存并打印 ▾]               │
│                                              └─ 默认模版（当前）         │
│                                                 默认客户联               │
│                                                 简约客户联               │
└───────────────────────────────────────────────────────────────────────┘
```

交互规则：

1. 主按钮「保存并打印」：校验 → 保存运单 → 生成 PDF → 按页面协议调本机插件 → 成功后重置表单（继续开单）。
2. 下拉：列出启用的小票模版 + 「默认模版」项；选中只影响本次打印，不修改系统默认；未选=默认模版。选择后按钮文案可显示 `保存并打印 · 简约客户联`，避免用户忘记。
3. 标签份数：
   - 初始/重置后 = `min(件数, 最大张数)`；件数 ≤ 上限按实际件数，件数 > 上限只打上限张；
   - 件数变化且用户未手动改过 → 自动跟随；
   - 用户改过 → 保持用户值，不覆盖；范围 `1 ~ 最大张数`，越界钳制并提示；
   - 标签 `n/N` 的 `N` = 本次实际打印张数。
4. 小票份数默认 1，范围 `1 ~ 20`。
5. 保存成功但打印失败：**运单不回滚**，保留表单并弹「打印失败」对话框，提供 `重试打印` / `仅保存并关闭` / `查看 PDF 核对`（仅核对，不提供浏览器打印）；选择后才重置。
6. 插件未连接 / 证书未信任 / 未配对：按 §2.2.2 诊断表提示，保存照常成功，打印任务可重试；**绝不降级到浏览器打印对话框**。
7. 未配置标签/小票打印机：保存照常成功，打印任务提示「未绑定打印机，已跳过」，并引导去配置页。
8. HTTP/HTTPS 双环境：按钮流程完全一致，仅 `printAgent.ts` 按当前页面协议选择 17890/17891 端点；测试环境无任何证书步骤。

### 5.5 打印预览与失败处理

- 预览统一用后端返回的 PDF Blob，前端放 `iframe`/`embed`；**仅用于核对版式，不提供浏览器打印按钮**。
- 打印任务状态：`待发送 → 发送中 → 成功 / 失败（原因）`；多份标签一次性作为一个 PDF 任务发送，插件按 PDF 页数打印，避免 50 次 HTTP。
- 失败原因透传：插件未启动、证书未信任、PNA 未允许、未配对/token 失效、打印机不存在、离线、缺纸、驱动报错、PDF 过大。
- 所有打印失败只提示，不影响运单数据；可重试或查看 PDF 核对。

---

## 6. 接口设计

统一前缀 `/api/v1`，返回 `ApiResult<T>`。写操作按现有权限体系校验。

### 6.1 打印配置

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/print/config` | 读取全局打印配置 + 当前账号打印机绑定 |
| PUT | `/print/config` | 保存全局配置（标签尺寸/方向/上限/公司名/热线/默认模版/清单纸张） |
| GET | `/print/user-config` | 读取当前账号的插件/打印机绑定（含 agentId、端点、加密 token） |
| PUT | `/print/user-config` | 保存当前账号的插件/打印机绑定 |
| DELETE | `/print/user-config` | 解除当前账号的插件绑定（换电脑/重装时用） |
| GET | `/print/templates?type=RECEIPT` | 小票模版列表 |
| GET | `/print/templates/{id}` | 模版详情 |
| POST | `/print/templates` | 新增模版 |
| PUT | `/print/templates/{id}` | 修改模版 |
| DELETE | `/print/templates/{id}` | 删除模版（默认模版禁止） |
| PUT | `/print/templates/{id}/default` | 设为默认（事务内互斥） |
| POST | `/print/logo` | 上传 Logo（multipart，≤1MB） |

> 配对动作发生在「页面 ↔ 本机插件」之间，后端不参与校验；后端只负责把配对结果（`agentId`、端点、token 密文）按账号存下来，方便同账号换浏览器复用。

`GET /print/config` 响应示例：

```json
{
  "labelWidthMm": 70,
  "labelHeightMm": 90,
  "labelOrientation": "PORTRAIT",
  "labelMaxCopies": 50,
  "companyName": "君达集配",
  "serviceHotline": "4006065656",
  "logoUrl": "/api/v1/print/logo/xxx.png",
  "defaultReceiptTemplateId": 1,
  "manifestPaperSize": "A4",
  "userConfig": {
    "userId": 12,
    "agentId": "agent-8f2a...",
    "agentHttpUrl": "http://127.0.0.1:17890",
    "agentHttpsUrl": "https://127.0.0.1:17891",
    "labelPrinter": "TSC TE244",
    "receiptPrinter": "POS-80",
    "manifestPrinter": "HP LaserJet M404",
    "paired": true
  }
}
```

> `pairToken` 不回传明文；后端按账号解密后在需要时下发给同账号浏览器（免重复配对），换电脑/重装后 `agentId` 变化则要求重新配对。若安全要求更严，可改为「每次换浏览器都重新配对」。

### 6.2 预览与打印数据

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/print/preview/label.pdf?width=70&height=90&orientation=PORTRAIT` | 标签样例预览 |
| GET | `/print/preview/receipt.pdf?templateId=1` | 小票样例预览 |
| GET | `/print/waybills/{id}/label.pdf?copies=2` | 运单标签 PDF（多页） |
| GET | `/print/waybills/{id}/receipt.pdf?templateId=1&copies=1` | 运单小票 PDF（多页） |
| GET | `/print/waybills/{id}/manifest.pdf` | 运输清单 PDF（若本期接入） |
| GET | `/print/waybills/{id}/job?templateId=1&labelCopies=2&receiptCopies=1` | 打印任务描述（角色 + PDF 地址 + 份数） |

`GET /print/waybills/{id}/job` 响应：

```json
{
  "waybillId": 123,
  "waybillNo": "YD20261202000001",
  "documents": [
    {
      "role": "label",
      "pdfUrl": "/api/v1/print/waybills/123/label.pdf?copies=2",
      "copies": 2,
      "paper": { "widthMm": 70, "heightMm": 90, "orientation": "PORTRAIT" }
    },
    {
      "role": "receipt",
      "pdfUrl": "/api/v1/print/waybills/123/receipt.pdf?templateId=1&copies=1",
      "copies": 1,
      "paper": { "widthMm": 80, "heightMm": 0, "orientation": "PORTRAIT" }
    }
  ]
}
```

前端拿到后并行下载 PDF Blob（带登录 Token），再分别提交给本机代理对应打印机。

### 6.3 云打印插件契约（本机）

监听：

- HTTP：`http://127.0.0.1:17890`（测试环境；生产可配置关闭）
- HTTPS：`https://127.0.0.1:17891`（生产；证书见 §2.2.2）

两个端口提供同一套 API，仅协议不同。除健康检查/配对接口外，均需 `X-Print-Token`。

| 方法 | 路径 | 鉴权 | 说明 |
|---|---|---|---|
| GET | `/api/health` | 否 | `{ "version":"1.0.0","os":"Windows","agentId":"...","paired":true }` |
| GET | `/api/cert/fingerprint` | 否 | 返回证书指纹，供页面核对 |
| POST | `/api/pairing` | 否 | `{ "code":"123456","origin":"https://..." }` → `{ "agentId":"...","token":"..." }`，配对码一次性 |
| GET | `/api/printers` | 是 | `[{ "name":"TSC TE244","displayName":"TSC TE244","default":false,"status":"READY" }]` |
| POST | `/api/print` | 是 | 提交打印任务，见下 |
| POST | `/api/print/test` | 是 | 测试页打印 |

`POST /api/print` 请求：

```json
{
  "printer": "TSC TE244",
  "copies": 2,
  "documentName": "YD20261202000001-label.pdf",
  "pdfBase64": "JVBERi0xLjQK..."
}
```

响应：`{ "success": true, "jobId": "...", "message": "" }`；失败返回 `success=false` + 可读原因。

插件要求：

- 只绑定回环地址，校验 `Origin` 白名单与 token；
- 处理 CORS 预检与 PNA 预检（`Access-Control-Allow-Private-Network: true`）；
- PDF ≤ 20MB，只接受 `application/pdf`；
- 使用 Apache PDFBox `PDFPageable + PrinterJob` 按 PDF 页面尺寸打印，`copies` 由插件设置；
- 打印机不存在/离线直接返回失败，不静默回落到默认打印机；
- HTTP/HTTPS 双监听可独立启停；测试环境可只开 HTTP；
- 安装为开机自启托盘程序，提供「配对码」「测试打印」「查看日志」「证书指纹」。

---

## 7. 数据库设计（待审批，不执行）

### 7.1 `sys_print_config`（全局单行）

```sql
CREATE TABLE `sys_print_config` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `label_width_mm` DECIMAL(6,1) NOT NULL DEFAULT 70.0 COMMENT '标签宽度(mm)',
  `label_height_mm` DECIMAL(6,1) NOT NULL DEFAULT 90.0 COMMENT '标签高度(mm)',
  `label_orientation` VARCHAR(10) NOT NULL DEFAULT 'PORTRAIT' COMMENT '标签方向：PORTRAIT=竖向，LANDSCAPE=横向',
  `label_max_copies` INT UNSIGNED NOT NULL DEFAULT 50 COMMENT '标签最大打印张数',
  `company_name` VARCHAR(100) NOT NULL DEFAULT '君达集配' COMMENT '标签/小票公司名称',
  `service_hotline` VARCHAR(32) NOT NULL DEFAULT '4006065656' COMMENT '服务热线',
  `logo_file_path` VARCHAR(255) NULL DEFAULT NULL COMMENT 'Logo文件相对路径',
  `default_receipt_template_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '默认小票模版ID',
  `manifest_paper_size` VARCHAR(16) NOT NULL DEFAULT 'A4' COMMENT '清单纸张规格',
  `create_by` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '创建人',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '最后修改人',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='打印全局配置：单行，id=1；标签尺寸/方向/份数上限/公司标识/默认小票模版';
```

### 7.2 `sys_print_template`（小票模版，多行）

```sql
CREATE TABLE `sys_print_template` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `template_name` VARCHAR(64) NOT NULL COMMENT '模版名称：唯一',
  `template_type` VARCHAR(16) NOT NULL DEFAULT 'RECEIPT' COMMENT '模版类型：RECEIPT=小票（预留扩展）',
  `paper_width_mm` SMALLINT UNSIGNED NOT NULL DEFAULT 80 COMMENT '纸张宽度(mm)：58/76/80',
  `title` VARCHAR(100) NOT NULL DEFAULT '君达集配客户联' COMMENT '抬头标题',
  `content_json` JSON NOT NULL COMMENT '内容配置：字段显隐、标题/热线/Logo/底部开关',
  `footer_text` VARCHAR(1000) NULL DEFAULT NULL COMMENT '底部说明文本',
  `is_default` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否默认模版：全局最多1条',
  `status` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '1=启用，0=停用',
  `sort_order` INT NOT NULL DEFAULT 0 COMMENT '排序',
  `create_by` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '创建人',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '最后修改人',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
  `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除：0=正常，1=已删除',
  PRIMARY KEY (`id`),
  KEY `idx_template_type_status` (`template_type`, `status`),
  KEY `idx_template_default` (`is_default`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='小票打印模版：支持多套，默认模版全局唯一，由服务层事务保证';
```

> 名称唯一性由服务层校验（含逻辑删除后的重名策略），不建唯一索引，避免与逻辑删除冲突。

### 7.3 `sys_print_user_config`（按账号存打印机）

家伟已拍板：**打印机配置按账号一份，不按电脑。** 打印机名仍是本机资源，所以换电脑登录时要做「本机是否存在该打印机」校验；找不到就要求重新选择，不静默回落。

```sql
CREATE TABLE `sys_print_user_config` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '账号ID：引用sys_user.id，一个账号一份',
  `agent_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '云打印插件实例ID：换电脑/重装后变化，用于识别需要重新配对',
  `agent_http_url` VARCHAR(200) NOT NULL DEFAULT 'http://127.0.0.1:17890' COMMENT 'HTTP端点（测试环境）',
  `agent_https_url` VARCHAR(200) NOT NULL DEFAULT 'https://127.0.0.1:17891' COMMENT 'HTTPS端点（生产环境）',
  `pair_token_cipher` VARCHAR(512) NULL DEFAULT NULL COMMENT '配对token密文：按账号保存，便于同账号换浏览器复用',
  `label_printer` VARCHAR(128) NULL DEFAULT NULL COMMENT '标签打印机名称（操作系统中的名称）',
  `receipt_printer` VARCHAR(128) NULL DEFAULT NULL COMMENT '小票打印机名称',
  `manifest_printer` VARCHAR(128) NULL DEFAULT NULL COMMENT '清单/激光打印机名称',
  `last_seen_time` DATETIME NULL DEFAULT NULL COMMENT '最近一次保存/心跳时间',
  `create_by` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '创建人',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '最后修改人',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='打印账号配置：一个账号一份打印机绑定；换电脑需校验本机打印机存在';
```

设计说明：

- **不存工作站表**：按家伟口径收敛为账号级，减少一张表与一套管理界面。
- **token 加密**：`pair_token_cipher` 用应用密钥（如 `yunshu.print.token-secret`）AES 加密；页面不直接拿到明文，由后端在需要时解密下发，或换浏览器要求重新配对（实现二选一，默认前者更方便）。
- **换电脑风险**：同一账号在另一台电脑登录，`agentId` 不一致且打印机名可能不存在；配置页与打印前都校验，提示重新绑定。
- **多账号共用一台电脑**：每个账号各自配对/绑定，互不影响。

### 7.4 种子数据

```sql
INSERT INTO `sys_print_config` (`id`, `label_width_mm`, `label_height_mm`, `label_orientation`,
  `label_max_copies`, `company_name`, `service_hotline`, `manifest_paper_size`)
VALUES (1, 70.0, 90.0, 'PORTRAIT', 50, '君达集配', '4006065656', 'A4')
ON DUPLICATE KEY UPDATE `company_name` = VALUES(`company_name`);

INSERT INTO `sys_print_template` (`template_name`, `template_type`, `paper_width_mm`, `title`,
  `content_json`, `footer_text`, `is_default`, `status`, `sort_order`)
VALUES ('默认客户联', 'RECEIPT', 80, '君达集配客户联',
  '{"show":{"relatedNo":true,"dest":true,"destHub":true,"destHubPhone":true,"originHub":true,"originHubPhone":true,"senderName":true,"senderPhone":true,"receiverName":true,"receiverPhone":true,"receiverAddress":true,"goodsName":true,"package":true,"quantity":true,"weight":true,"volume":true,"deliveryMethod":true,"declaredValue":true,"payMethod":true,"totalFee":true,"codAmount":true,"collectTotal":true,"waitNotice":true,"receiptCount":true,"remark":true,"qrCode":true,"signature":true},"header":{"showTitle":true,"showHotline":true,"showLogo":true}}',
  '感谢您对君达集配的认可。\n无包装货物，保丢不保损。本次托运未声明货物价值货物毁损灭失，双方约定按本次运费的3倍赔偿，最高不超过3000元',
  1, 1, 0);
```

同时把 `sys_print_config.default_receipt_template_id` 指向该模版 ID。

### 7.5 权限与菜单

在 `sys_menu`（父级 1108 系统配置）新增按钮权限：

| ID | 名称 | perms | 说明 |
|---|---|---|---|
| 3417 | 打印配置查看 | `system:config:print:view` | 打印机配置 Tab 可见 |
| 3418 | 打印配置编辑 | `system:config:print:edit` | 保存配置/模版/绑定打印机 |

沿用现有写法：显式 ID + `ON DUPLICATE KEY UPDATE`，**不写已删除的 `portal_type` 列**（V40 踩过坑）。

### 7.6 数据权限

三张新表均为平台配置/账号配置，需登记到 `DataScopeTables.EXEMPT_TABLES`：

- `sys_print_config`
- `sys_print_template`
- `sys_print_user_config`

否则会被数据权限拦截器按黑名单模式追加 `dept_id` 条件而报错。`sys_print_user_config` 的可见性由服务层强制按 `user_id = 当前登录人` 过滤，不能只依赖拦截器。

### 7.7 回滚

```sql
DROP TABLE IF EXISTS `sys_print_template`;
DROP TABLE IF EXISTS `sys_print_user_config`;
DROP TABLE IF EXISTS `sys_print_config`;
DELETE FROM `sys_menu` WHERE `id` IN (3417, 3418);
-- DataScopeTables 的豁免登记需同步移除（代码回滚）
```

---

## 8. 后端实现设计

### 8.1 模块结构

新增 `com.yunshu.modules.print`：

```
modules/print/
  entity/      SysPrintConfig、SysPrintTemplate、SysPrintUserConfig
  mapper/      SysPrintConfigMapper、SysPrintTemplateMapper、SysPrintUserConfigMapper
  dto/         PrintConfigSaveRequest、PrintTemplateSaveRequest、PrintUserConfigSaveRequest
  vo/          PrintConfigVO、PrintTemplateVO、PrintUserConfigVO、PrintJobVO、PrintPreviewVO
  service/     PrintConfigService、PrintTemplateService、PrintUserConfigService、
               PrintRenderService、PrintJobService
  support/     PdfLabelRenderer、PdfReceiptRenderer、PdfManifestRenderer、PdfFonts、
               BarcodeRenderer、MaskUtils、TokenCipher
  controller/  PrintConfigController、PrintPreviewController、PrintJobController
```

依赖：`com.yunshu.modules.operation` 的运单查询、`system.dept`、`system.route`。打印模块只读业务数据，不反向依赖。插件侧的 TLS/证书/配对不进入后端模块（由插件实现），后端只保存账号级绑定。

### 8.2 PDF 生成

- 库：OpenPDF（`com.github.librepdf:openpdf`）+ ZXing（`com.google.zxing:core`、`javase`）。
- 中文字体：内置 `NotoSansSC-Regular.ttf`（OFL 授权）到 `resources/fonts/`，用 `BaseFont.IDENTITY_H` 嵌入，避免服务器缺字体导致方框。
- 页面尺寸：`mm × 2.83465 = pt`。
  - 标签：单页，`width/height` 按方向换算；N 份 = N 页。
  - 小票：宽 = 配置 mm，高 = 内容计算高度（最小 100mm）；N 份 = N 页。
  - 清单：A4，210×297mm。
- 版式：用表格绘制边框，行高按比例分配；标签参考图比例见 §4.1，小票见 §4.3。
- 条码/二维码：ZXing 生成 PNG，`Image.getInstance` 嵌入；条码下方单独绘制文本。
- 预览：用样例数据（固定假运单）走同一渲染器，保证预览=实际。

### 8.3 数据取值

`PrintJobService` 按运单 ID 读取：

- 运单主表、货物明细、路由节点（`biz_waybill_route_node`）；
- 到达网点 `sys_dept`（电话）；
- 路由首段 `sys_route`（库区、线路联系电话）；
- 打印配置与模版。

权限：复用 `WaybillService.detail(id)` 的数据权限校验，越权返回 403，禁止只凭 ID 打印。

### 8.4 默认模版唯一性

- 设默认：事务内 `UPDATE sys_print_template SET is_default=0 WHERE is_default=1`，再置目标为 1。
- 删除/停用默认模版：拒绝，提示先设其他默认。
- 查询默认：`is_default=1 AND status=1 AND deleted=0`，最多一条；无默认时回落到最早启用模版。

### 8.5 配置校验

| 项 | 规则 |
|---|---|
| 标签宽/高 | 40–150mm / 40–200mm，1 位小数 |
| 标签最大张数 | 1–200 |
| 小票纸宽 | 58/76/80 |
| 模版名称 | 必填，≤64，未删除模版内唯一 |
| 底部说明 | ≤1000 字 |
| Logo | PNG/JPG，≤1MB，建议透明底 |
| 账号打印机名 | ≤128 字符，保存前用插件返回的打印机列表校验存在 |
| 端点 URL | 必须是 `http://127.0.0.1` 或 `https://127.0.0.1`，不允许外网地址 |
| 份数 | 标签 1–max，小票 1–20 |

---

## 9. 前端实现设计

### 9.1 文件清单

修改：

- `frontend/src/views/system/config/index.vue`：新增 Tab 与面板挂载。
- `frontend/src/views/operation/create/index.vue`：底部按钮/份数/下拉、保存并打印流程。
- `frontend/src/views/transport/loading/components/TripPrintDialog.vue`：若本期接清单打印，改为后端 PDF + 插件（§11.3 Q2）。

新增：

- `frontend/src/views/system/config/components/PrinterBindingPanel.vue`
- `frontend/src/views/system/config/components/LabelTemplatePanel.vue`
- `frontend/src/views/system/config/components/ReceiptTemplatePanel.vue`
- `frontend/src/components/print/PrintPreviewDialog.vue`
- `frontend/src/api/print.ts`
- `frontend/src/types/print.ts`
- `frontend/src/utils/printAgent.ts`（探测代理、列打印机、发打印任务）
- `frontend/src/utils/printJob.ts`（下载 PDF Blob、按角色分发打印）

### 9.2 关键实现点

1. `printAgent.ts`：
   - `resolveEndpoint()`：`window.location.protocol === 'https:'` → `agentHttpsUrl`，否则 `agentHttpUrl`；
   - `detectAgent()`：GET `/api/health`，超时 1.5s，失败按 §2.2.2 诊断；
   - `pair(code)`：POST `/api/pairing`，成功后把 `agentId/token/端点` 存后端账号配置；
   - `listPrinters()`：GET `/api/printers`，带 `X-Print-Token`；
   - `printPdf({ printer, copies, blob })`：Blob → base64 → POST `/api/print`，带 token；
   - 端点默认 17890/17891，允许账号配置覆盖；**不做跨协议静默回落**。
2. 下载 PDF：`axios.get(url, { responseType: 'blob' })`，复用现有 `utils/request.ts` 的 Token 拦截；失败要区分 401/403/500。
3. 分派打印：
   - `label` → `userConfig.labelPrinter`
   - `receipt` → `userConfig.receiptPrinter`
   - `manifest` → `userConfig.manifestPrinter`
   - 未绑定 → 跳过并在结果中列出；打印机在本机不存在 → 提示重新绑定，不回落默认打印机。
4. 保存并打印状态机：`saving → printing → done/error`；按钮 loading 覆盖整个流程，防止重复提交。
5. 下拉用 `el-dropdown`（`split-button` 或主按钮+箭头），默认项标注「默认模版」；选择项在本次保存周期内保持。
6. 标签份数自动跟随：`labelCopiesTouched` 标记，`watch(quantity)` 内仅在未触碰时更新为 `min(quantity, max)`；`resetForm()` 重置标记。
7. 预览：`PrintPreviewDialog` 接收 PDF Blob URL，`iframe` 展示，**不提供浏览器打印按钮**。
8. 配置页未保存修改：`beforeunload` + Tab 切换确认。
9. 失败诊断组件：把「未启动 / 证书未信任 / PNA 未允许 / 未配对」做成可展开的排查步骤，附证书指纹核对。

### 9.3 样式

- 沿用现有 `page-container/page-content/config-tabs` 与 CSS 变量；
- 打印预览容器固定高度、灰底、白纸居中；
- 打印机状态用 `el-tag`（success/info/danger）；
- 不新增全局样式，组件内 scoped。

---

## 10. 实施阶段与验收

### 10.1 阶段

| 阶段 | 内容 | 产出 |
|---|---|---|
| P0 | DDL + 实体/Mapper + 配置/模版/账号绑定 CRUD + 权限 | 接口可用 |
| P1 | PDF 渲染（标签/小票/样例预览）+ 取值规则 | 预览 PDF 正确 |
| P2 | 系统配置「打印机配置」Tab（含配对/诊断） | 配置页可用 |
| P3 | 开单页「保存并打印」+ 份数 + 下拉 | HTTP 测试环境直打跑通 |
| P4 | 云打印插件：HTTP/HTTPS 双监听、证书、配对、直打 | 测试/生产双环境出纸 |
| P5 | 清单/装车单接入（按 Q2 结论） | A4 激光打印 |

### 10.2 验收标准

1. 配置页能读取本机打印机并按账号保存；换电脑登录时能识别打印机不存在并要求重选。
2. 标签 70×90 竖向/横向预览与实际打印尺寸一致，无裁切。
3. 标签字段与参考图逐项对应；线路/外转判定正确；件数>上限时只打上限张且显示 `n/上限`。
4. 小票多模版可新增/复制/删除/设默认；字段显隐生效；底部说明可改。
5. 开单保存后自动打印标签 N 张、小票 M 张；份数上限生效。
6. 打印机离线/缺纸时提示明确，运单已保存不回滚，可重试。
7. **HTTP 测试环境**：零证书安装，页面直接调 `http://127.0.0.1:17890` 出纸。
8. **HTTPS 生产环境**：证书信任 + 配对后调 `https://127.0.0.1:17891` 出纸；证书未信任/PNA 未允许时有明确诊断，不弹浏览器打印。
9. 任何打印失败路径都不出现浏览器打印对话框。
10. 越权用户不能打印他人运单；无编辑权限不能改配置；不能读取他人账号的打印机配置。

### 10.3 测试

- 单测：`线路/外转` 判定、脱敏、份数钳制、默认模版唯一性、行折叠、账号配置隔离。
- PDF 测试：页面尺寸、页数=份数、中文字体、条码/二维码可扫。
- 接口测试：配置 CRUD、模版默认切换、越权 403、他人账号打印配置不可读。
- 插件测试：HTTP 17890 零证书出纸；HTTPS 17891 证书信任后出纸；未信任证书/PNA 拒绝/未配对/token 失效的诊断提示；打印机不存在不回落默认。
- 真机测试：至少 1 台标签机（TSC/Zebra/佳博）、1 台小票机（58/80mm）、1 台 A4 激光。

---

## 11. 确认清单（已收敛）

### 11.1 已拍板（不再讨论）

| # | 事项 | 结论 |
|---|---|---|
| D1 | 打印通道 | 本地云打印插件；**绝不使用浏览器打印对话框** |
| D2 | 生产访问协议 | HTTPS；测试环境 HTTP，零证书 |
| D3 | 打印机配置粒度 | 按账号一份（`sys_print_user_config`），不按电脑 |
| D4 | 标签份数 | `min(件数, 上限)`；超上限只打上限；分母=实际打印张数；上限可配 |
| D11 | 按钮文案 | 「保存并继续开单」改为「保存并打印」 |

### 11.2 已按最佳实践直接定稿

| # | 事项 | 定稿值 | 理由 |
|---|---|---|---|
| D5 | 脱敏 | 标签：电话+姓名脱敏、地址完整；小票：全部完整 | 分拣/送货需要完整地址；客户联无需脱敏 |
| D6 | 「转」角标 | 仅外转显示，线路不显示 | 与「线路/外转」语义一致 |
| D7 | 标签备注 | 显示 `remark`，空时灰字「备注」 | 有值可用，无值不突兀 |
| D8 | 右下角公司名 | `company_name` 原样 | 避免简称规则歧义 |
| D9 | 二维码内容 | 运单号 | 扫码枪/小程序最通用 |
| D12 | 打印后动作 | 成功即重置，继续开单 | 保持原「继续开单」效率 |
| D14 | 补打入口 | 开单页 + 运单详情「打印」按钮 | 不做补打入口会导致失败后无法补 |
| D15 | Logo 存储 | 复用车辆证件文件存储模式 | 项目已有落盘/下载能力 |
| D16 | 小票默认纸宽 | 80mm | 参考图与主流热敏机一致 |
| D17 | 生产 HTTP 口 | 生产安装包默认关闭 17890，测试包保留 | 减少本地被任意页面调用的面 |
| D18 | 换浏览器 token | 后端解密下发，免重复配对；换电脑重新配对 | 同账号体验优先，换机必须重配 |

> 上表如无异议，开发按此执行，不再逐条确认。

### 11.3 仍需家伟拍板（3 项）

| # | 事项 | 选项 | 我的建议 |
|---|---|---|---|
| **Q1** | HTTPS 本地证书方案 | P1 本地 HTTPS + 自签证书一次性信任 / P3 云端打印中继 | **P1**：改动最小、符合本地插件定位；若开单电脑多、IT 不接受装证书，再改 P3 |
| **Q2** | 运输清单/装车单范围 | 本期只做打印配置与预留 role / 本期同时把装车单改 PDF+插件 | **本期只做配置**，装车单下一期接入，避免本期范围失控 |
| **Q3** | 小票「到付合计」口径 | `collect_fee + cod_amount` / 仅 `collect_fee` | **`collect_fee + cod_amount`**，与提货「应收合计」同口径 |

> 这 3 项确认后即可进入开发；其余按 §11.1/§11.2 执行。

---

## 12. 附录：小票模版 `content_json` 示例

```json
{
  "header": {
    "showTitle": true,
    "showHotline": true,
    "showLogo": true
  },
  "show": {
    "relatedNo": true,
    "dest": true,
    "destHub": true,
    "destHubPhone": true,
    "originHub": true,
    "originHubPhone": true,
    "senderName": true,
    "senderPhone": true,
    "receiverName": true,
    "receiverPhone": true,
    "receiverAddress": true,
    "goodsName": true,
    "package": true,
    "quantity": true,
    "weight": true,
    "volume": true,
    "deliveryMethod": true,
    "declaredValue": true,
    "payMethod": true,
    "totalFee": true,
    "codAmount": true,
    "collectTotal": true,
    "waitNotice": true,
    "receiptCount": true,
    "remark": true,
    "qrCode": true,
    "signature": true
  },
  "labels": {
    "dest": "目的地",
    "destHub": "运达网点",
    "originHub": "始发网点",
    "collectTotal": "到付合计"
  }
}
```

`labels` 可选：不传时用内置文案；传了可改字段名，满足不同客户联叫法。

---

## 13. 现有代码影响点索引

- 系统配置页：`frontend/src/views/system/config/index.vue`
- 开单页底部按钮：`frontend/src/views/operation/create/index.vue`（501–508 行）
- 开单保存：同文件 `save()`（1134–1153 行）、`buildPayload()`（约 1080–1132 行）
- 运单详情/数据权限：`backend/.../operation/service/WaybillService.java#detail`
- 路由节点快照：`backend/.../operation/entity/BizWaybillRouteNode.java`
- 库区/线路电话：`backend/.../system/route/entity/SysRoute.java`
- 网点电话：`backend/.../system/dept/entity/SysDept.java`
- 数据权限豁免：`backend/.../common/datascope/DataScopeTables.java`
- 现有 `window.print()` 实现参考（仅作对照，不再沿用）：`frontend/src/views/transport/loading/components/TripPrintDialog.vue`
