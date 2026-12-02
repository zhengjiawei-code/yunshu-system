# 开单打印功能设计方案 v1.4（C-Lodop · 按电脑保存 · 机器识别后端自动）

> 目标工程：`/Users/apple/Desktop/君达文件/yunshu-system`（Spring Boot 3 + MyBatis-Plus + Vue3 + Element Plus）
> 日期：2026-12-02
> 状态：**已开发完成**。V48 已预检、备份并通过 Flyway 执行；后端 package、前端 build（含 vue-tsc）通过；接口与页面实测通过。
> 参考图：标签 `3779aa94-...image.png`；小票 `fd4855a6-...image.png`（含底部红框说明）；小票底部 `6f1beaec-...image.png`；打印机设置 `d265b879-...image.png`。
>
> **v1.4 变更（相对 v1.3）**
> - 打印机设置页**移除全部本机信息**（machine_key、指纹、本机编号、检测结果、候选确认）；机器识别、指纹匹配、歧义处理全部收进后端，页面只保留打印机选择。
> - 页面只在「C-Lodop 未启动/无打印机」和「已绑定的打印机不在本机」两种情况下给一句最简提示。
> - Q1：清单本期只做配置与权限预留；Q2：到付合计=`collect_fee + cod_amount`；Q3：开单员默认 `print:setting:view/edit`，管理员用 `manage-others` 代配。
>
> **v1.3 变更（相对 v1.2）**
> - 打印机配置粒度由「按账号」改为 **按电脑**：同一台电脑所有账号共用一份；本机标识、指纹找回、配置检测转入后端自动处理。
> - 小票底部说明改为 **模版内可编辑的多行自定义文案**，可显隐、随模版保存，换模版即换文案。
> - 功能归属调整：新增个人级 **「打印机设置」菜单**（本机绑定 + 个人小票模版）；**系统配置只保留全局项**（标签参数、全局小票模版、全局默认），不再放个人绑定和个人模版。
> - 运单管理新增 **「补打标签 / 补打小票」** 批量补打，含份数规则、模版选择、部分失败重试与补打留痕。
>
> **v1.2 变更（相对 v1.1）**
> - 打印通道改为 **C-Lodop**，废弃自研本地代理、双端口自签证书、配对 token 方案。
> - **标签和小票不做任何打印预览**，页面不出现预览区、预览弹窗、预览接口。
> - 交互固定为 **先保存成功，再打印**；保存失败绝不发送打印任务。
> - 打印结果按「成功 / 部分失败 / 保存失败」反馈，并支持重试失败项。

---

## 1. 目标与范围

### 1.1 本期目标

1. 新增个人级 **「打印机设置」菜单**：只保留打印机选择（标签/小票/清单）、个人小票模版、打印测试；**不展示任何本机信息**，机器识别由后端自动完成。
2. **系统配置瘦身**为管理员全局项：标签尺寸/方向/最大打印张数/公司名称/热线/Logo、全局小票模版与全局默认、清单纸张。不再包含个人打印机绑定和个人小票模版。
3. 开单页把「保存并继续开单」改为「保存并打印」，右侧下拉选择本次小票模版；默认模版按「个人默认 → 全局默认 → 内置兜底」取用。
4. 底部新增标签打印数量、小票打印数量；标签默认 `min(件数, 上限)`，超过上限只打上限张。
5. 点击保存并打印：**保存成功后才调用 C-Lodop 打印**；保存失败不打印；未检测到打印机只保存不打印。
6. 打印结果用状态弹窗反馈：全部成功、部分失败、保存失败、未检测到打印机；失败项可重试。
7. 运输清单等 A4 单据可走清单打印机（激光），本期是否接入见 §11 Q1。

### 1.2 功能归属：个人级 vs 全局级

| 功能 | 归属 | 入口 | 数据归属 | 权限 |
|---|---|---|---|---|
| 打印机绑定（机器识别后端自动） | 个人级（机器维度，不展示机器信息） | 打印机设置 | `sys_print_machine_config`（按 `machine_key`） | `print:setting:view` / `edit` |
| 标签/小票/清单打印机绑定 | 个人级入口、**机器归属** | 打印机设置 | `sys_print_machine_config` | `print:setting:edit` |
| 个人小票模版 CRUD、个人默认 | 个人级 | 打印机设置 | `sys_print_template`（`scope=PERSONAL`，`owner_user_id`） | `print:setting:edit` |
| 从全局模版复制为个人模版 | 个人级 | 打印机设置 | 复制生成 `PERSONAL` 记录 | `print:setting:edit` |
| 打印测试 | 个人级 | 打印机设置 | 无 | `print:setting:view` |
| 标签尺寸/方向/最大打印张数/公司/热线/Logo | 全局级 | 系统配置 → 打印配置 | `sys_print_config` | `system:config:print:edit` |
| 全局小票模版 + 全局默认 | 全局级 | 系统配置 → 打印配置 | `sys_print_template`（`scope=GLOBAL`） | `system:config:print:edit` |
| 清单/A4 纸张 | 全局级 | 系统配置 → 打印配置 | `sys_print_config` | `system:config:print:edit` |

关键区分：

- **打印机绑定按机器、不按人**：虽然入口在个人菜单，但配置归属是「这台电脑」，同机多人共用；不能因为入口是个人级就按 `user_id` 存。
- **个人小票模版按人**：`owner_user_id` 唯一归属，换电脑登录仍跟着人走（服务端存）。
- **全局小票模版由管理员维护**，个人只能只读引用或复制成自己的模版。

### 1.3 菜单挂载与权限种子

- 挂载位置：**系统管理（`parent_id=1001`）→ 打印机设置**，`menu_type=2`，`route_path=/print/setting`，`component=print/setting/index`，`sort_order=85`（系统配置 80 之后、区划管理 90 之前），图标 `Printer`。
- 之所以放在系统管理下：沿用现有菜单树，且权限码与「系统配置」完全分离——**拥有打印机设置权限 ≠ 拥有系统配置权限**。如果现场希望挂在顶栏个人入口，只需改 `parent_id` 和路由，后端权限码不变。
- 权限码：

| ID | 名称 | 类型 | 父级 | 权限码 | 说明 |
|---|---|---|---|---|---|
| 3427 | 打印机设置查看 | 按钮 | 1110 | `print:setting:view` | 进入页面、查看已保存打印机与个人模版 |
| 3428 | 打印机设置编辑 | 按钮 | 1110 | `print:setting:edit` | 保存打印机、维护个人模版/默认 |
| 3429 | 代配他人打印配置 | 按钮 | 1110 | `print:setting:manage-others` | 管理员代看/代配他人个人模版（可选授予） |
| 3430 | 全局打印配置查看 | 按钮 | 1108 | `system:config:print:view` | 系统配置全局打印项 |
| 3431 | 全局打印配置编辑 | 按钮 | 1108 | `system:config:print:edit` | 全局标签参数/全局模版 |

菜单种子（设计稿，不执行）：

```sql
-- 菜单：系统管理 → 打印机设置
INSERT INTO sys_menu
  (id,parent_id,menu_name,menu_type,route_path,component,redirect,perms,icon,terminal_type,sort_order,visible,status,keep_alive,affix,remark)
VALUES
  (1110,1001,'打印机设置',2,'/print/setting','print/setting/index',NULL,NULL,'Printer','PC',85,1,1,1,0,'个人级：打印机选择 + 个人小票模版（不展示机器信息）')
ON DUPLICATE KEY UPDATE
  parent_id=VALUES(parent_id),menu_name=VALUES(menu_name),menu_type=VALUES(menu_type),
  route_path=VALUES(route_path),component=VALUES(component),icon=VALUES(icon),
  sort_order=VALUES(sort_order),visible=VALUES(visible),status=VALUES(status),
  keep_alive=VALUES(keep_alive),remark=VALUES(remark),deleted=0;

-- 打印机设置按钮权限
INSERT INTO sys_menu
  (id,parent_id,menu_name,menu_type,route_path,component,redirect,perms,icon,terminal_type,sort_order,visible,status,keep_alive,affix,remark)
VALUES
  (3427,1110,'打印机设置查看',3,NULL,NULL,NULL,'print:setting:view',NULL,'PC',10,1,1,0,0,'按钮权限：打印机设置-查看'),
  (3428,1110,'打印机设置编辑',3,NULL,NULL,NULL,'print:setting:edit',NULL,'PC',20,1,1,0,0,'按钮权限：打印机保存/个人模版保存'),
  (3429,1110,'代配他人打印配置',3,NULL,NULL,NULL,'print:setting:manage-others',NULL,'PC',30,1,1,0,0,'按钮权限：管理员代看/代配他人个人模版')
ON DUPLICATE KEY UPDATE
  parent_id=VALUES(parent_id),menu_name=VALUES(menu_name),menu_type=VALUES(menu_type),
  perms=VALUES(perms),sort_order=VALUES(sort_order),visible=VALUES(visible),
  status=VALUES(status),remark=VALUES(remark),deleted=0;

-- 全局打印配置按钮权限（挂在系统配置 1108 下）
INSERT INTO sys_menu
  (id,parent_id,menu_name,menu_type,route_path,component,redirect,perms,icon,terminal_type,sort_order,visible,status,keep_alive,affix,remark)
VALUES
  (3430,1108,'全局打印配置查看',3,NULL,NULL,NULL,'system:config:print:view',NULL,'PC',70,1,1,0,0,'按钮权限：系统配置-全局打印项查看'),
  (3431,1108,'全局打印配置编辑',3,NULL,NULL,NULL,'system:config:print:edit',NULL,'PC',80,1,1,0,0,'按钮权限：系统配置-全局打印项保存')
ON DUPLICATE KEY UPDATE
  parent_id=VALUES(parent_id),menu_name=VALUES(menu_name),menu_type=VALUES(menu_type),
  perms=VALUES(perms),sort_order=VALUES(sort_order),visible=VALUES(visible),
  status=VALUES(status),remark=VALUES(remark),deleted=0;
```

角色授权：

- 超级管理员 `admin` 直通全量，无需写 `sys_role_menu`。
- 开单员/操作员角色由管理员在「角色管理」勾选 1110 + 3427 + 3428；是否需要 3429 由管理员决定。
- 不建议在迁移脚本里写死业务角色 ID（当前只有内置 admin，业务角色是现场建的）。

### 1.4 默认小票模版取用规则

```
开单页未手动选择模版时：
1) 当前用户 PERSONAL 模版中 is_default=1 的一套
2) 否则 GLOBAL 模版中 is_default=1 的一套
3) 否则系统内置兜底模版（代码只读，保证永远能打）
```

- **个人默认优先**：个人模版是使用者按自己习惯配的，应该压过全局默认；全局默认只作为兜底。
- **只认「默认」标记，不自动拿第一套**：用户有个人模版但没设默认时，仍走全局默认，避免「随手建了一套就被自动使用」。
- 开单页下拉里，「默认模版（我的：XX）」或「默认模版（全局：YY）」要显示实际来源，避免使用者误以为是同一个。
- 下拉里临时选其他模版只影响本单，不回写个人默认。
- 个人默认被删 → 自动回退全局默认；全局默认不可为空，删除/停用前必须在事务内指定新的全局默认。

### 1.5 管理员查看 / 代配边界

| 对象 | 默认可见性 | 代配 |
|---|---|---|
| 机器打印机绑定 | 机器资源，页面不展示；排障时由管理员查日志/后台，不做机器列表页 | 不做代配界面；现场自行选择 |
| 个人小票模版 | **默认不可见**；仅 `print:setting:manage-others` 可按用户查看 | 可代看/复制；代改需审计（`update_by`=管理员，备注写「代 XX 配置」） |
| 全局小票模版 | 所有登录用户只读；管理员可改 | — |

> 个人模版属于个人使用习惯，默认不暴露给其他账号；管理员需要排障时用 3429 权限临时授予，权限可回收。

### 1.6 不在本期范围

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
  - 标签：每张标签的 `n/N` 与运单号后缀 `-n` 不同，用多页方式：每张标签 `ADD_PRINT_HTM` 后 `NewPage()`，`SET_PRINT_COPIES(1)`，一次 `PRINT()` 打出 N 张。
- 打印内容：
  - 标签/小票正文：`ADD_PRINT_HTM(top, left, width, height, html)`，HTML 用简单表格/绝对定位，避免复杂 CSS。
  - 一维码：`ADD_PRINT_BARCODE(top, left, width, height, "Code128", waybillNo + "-" + n)`。
  - 二维码：`ADD_PRINT_BARCODE(top, left, width, height, "QRCode", waybillNo + "-" + n)`。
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
- **分发**：安装包和版本由 IT 统一登记；系统内置官方下载入口，按访问端系统自动给出 Windows / macOS 对应安装包，识别不出时两者都列；只跳转官方下载，不自动安装。
- **官方安装包登记（2026-12-02 核对）**：

| 系统 | 安装包 | 版本说明 | 官方地址 | SHA-256 |
|---|---|---|---|---|
| Windows | `Lodop6.226_Clodop6.647.zip` | Lodop 6.226 + C-Lodop 6.647，含 32/64 位 Windows 安装包 | https://www.lodop.net/download/Lodop6.226_Clodop6.647.zip | `628663f1bcbd7450a2617a0e266ee4d077eb3f900e94b4a338af644264733fcd` |
| macOS | `Lodop7.142_MacOS_X64_CN.zip` | Lodop7 1.142 macOS X64 中文版（Intel；Apple 芯片需 Rosetta） | https://www.lodop.net/download/Lodop7.142_MacOS_X64_CN.zip | `94662ada1f9ef363c1b5d9995f446672bbb963770fce0194c93d3724b48ca3dd` |

  - 校验：Windows 用 `certutil -hashfile <包> SHA256`，macOS 用 `shasum -a 256 <包>`，与上表不一致不得安装。
  - 来源：Lodop 官网下载中心 https://www.lodop.net/download.html ；版本升级时同步更新本表与前端常量 `LODOP_INSTALLERS`。
  - macOS 版为 Lodop7 本地 Web 打印服务，接口与 C-Lodop 一致；若现场只用 Windows 开单电脑，以 Windows 包为准。

### 2.9 失败诊断与提示

| 现象 | 判断 | 提示/处理 |
|---|---|---|
| `getLodop()` 返回 null | C-Lodop 未安装/未启动 | 「未检测到 C-Lodop 打印插件」+ 按系统给出 Windows/macOS 官方下载按钮 + 「重新检测」；提示安装后保持服务运行 |
| HTTP 8000/18000 都连不上 | 服务未启动/端口被占/防火墙 | 检查服务状态与端口；给出实际端口配置说明 |
| HTTPS 8443 连不上 | 服务未启动/证书过期/浏览器拦截 | 升级 C-Lodop、检查 8443、放行本地网络权限 |
| 打印机名为空或不存在 | 本机配置的打印机不在当前打印机列表 | 重新选择打印机；不回落默认打印机 |
| 纸张尺寸不支持 | 驱动无自定义纸张 | 在驱动中预建 `Label70x90` 等纸张，或改用支持的尺寸 |
| 打印状态 32/64 | 脱机/缺纸 | 提示检查打印机，支持重试 |
| 保存失败 | 运单接口返回错误 | **不调用任何打印指令**；弹窗展示保存错误，返回修改/重试保存 |

### 2.10 测试环境

- 测试页面为 HTTP，直接走 `http://localhost:8000`（或 18000）。
- **不需要任何证书、不需要改浏览器设置、不需要配对**。
- 只要求 C-Lodop 已安装并启动；未安装时按 §2.9 提示。
- 测试环境与生产环境使用同一套前端代码，仅页面协议不同，由 `getLodop()` 自动适配。

### 2.11 机器识别（后端自动，页面不展示）

#### 2.11.1 原则

打印机是电脑外设，配置必须按电脑保存：同机换账号不用重绑，换电脑不会拿到旧打印机名。

但「哪台电脑」由后端识别，**页面不展示 `machine_key`、指纹、本机编号、检测结果，也不让用户确认候选**。个人在「打印机设置」只做一件事：从本机打印机列表里选标签机/小票机，保存。

#### 2.11.2 后端识别顺序

```
请求带登录态 + 打印机清单 + fingerprint + lodopVersion
 → 有 X-Print-Machine-Key 且记录存在 → 直接用
 → 无 key / 记录不存在 → 按 fingerprint 查
     ├ 唯一命中且清单能覆盖其打印机 → 绑定成功，回写 key
     ├ 多条命中 → 取 last_seen_time 最新、且清单能覆盖其打印机的一条
     │            都不满足 → 新建一条（不弹候选、不阻断）
     └ 无命中 → 新建一条
 → 返回打印机配置（页面只拿打印机名，不拿机器标识）
```

- `machine_code` 仅作为 IT 批量导入/运维定位字段，不在页面采集、不在页面展示。
- 识别与新建在同一事务内完成；前端只拿到「能用 / 不能用」的结果。
- 指纹冲突时不静默套用一台打印机不全的旧配置；宁可新建一条，让用户重选一次。

#### 2.11.3 数据字段（仅后端）

| 层级 | 字段 | 生成方式 | 作用 |
|---|---|---|---|
| 主键 | `machine_key` | 首次识别时后端生成 UUID | 记录唯一标识；服务端写入 HttpOnly cookie（365 天），前端不可读写 |
| 指纹 | `machine_fingerprint` | 前端 SHA-256：排序打印机名 + C-Lodop 版本 + 时区 + 屏幕分辨率 + CPU 核数 + `navigator.platform` | 换浏览器/清缓存后自动找回 |
| 编号 | `machine_code` | IT 批量导入，选填，全局唯一 | 运维定位；不要求用户填写 |

指纹刻意不含浏览器 UA 版本，保证同机换 Chrome/Edge 时尽量命中同一条记录。

#### 2.11.4 页面提示（只有两种）

| 条件 | 页面提示 |
|---|---|
| C-Lodop 未启动 / 打印机列表为空 | 未检测到打印机，请确认打印插件已启动。 |
| 已保存的标签机或小票机不在当前清单 | 已绑定的打印机不在本机：XXX，请重新选择。 |

- 提示放在「打印机绑定」卡片内，一句话；不展开检测过程、不显示机器标识。
- 打印机正常时不显示任何提示。
- 未检测到打印机时仍可保存运单，只是不打印；结果弹窗同样只给这一句，按钮为「去设置打印机」。

#### 2.11.5 安全与边界

- `machine_key` 是**公开标识**，不是密钥；接口仍走登录态与权限校验。
- 指纹只用于匹配，不参与授权判定。
- 不承诺 100% 自动识别：极端情况下可能新建一条机器记录，用户重选一次打印机即可，不影响运单数据。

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
│  - 按电脑绑定  │  │  - 枚举/指定打印机        │
│  - 打印数据    │  │  - 静默打印/份数/状态     │
│  - 权限/数据   │  └───────────┬─────────────┘
└───────┬───────┘              ▼
        ▼              标签机 / 小票机 / 激光打印机
     MySQL（配置 / 模版 / 按电脑打印机绑定）
```

职责：

- **后端**：配置/模版持久化、按运单解析打印数据、本机配置按 `machine_key` 读写与指纹找回、权限校验；不生成 PDF、不做预览。
- **前端**：用 C-Lodop 枚举打印机、计算指纹、组装标签/小票 HTML、调用打印、捕获状态、展示结果与重试；机器识别结果由后端返回，页面不展示。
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
| 8 | 件数序号 | 1/2 | 第 n 张 / 实际打印张数 | 与运单号后缀同源，见 §4.9 |
| 9 | 线路/外转 | 线路 | 路由节点 | 含 `route_scope=1 && route_category=2` → 线路；否则外转 |
| 10 | 送货方式 | 自提 | `delivery_method` 字典 | — |
| 11 | 备注 | 备注 | `remark` | 空值灰字「备注」 |
| 12 | 【收】收货人 | 【收】李*荣 188****9989 地址 | `receiver_name`、`receiver_phone`、省市区+地址 | 姓名/电话脱敏，地址完整 |
| 13 | 关联单号 | 25092200006 | `related_no` | — |
| 14 | 条码 + 条码文本 | Y20261202001-1 | `waybill_no + "-" + n` | Code128；n 为第几张，规则见 §4.9 |
| 15 | 右下公司 | 济南 | `company_name` | 原样 |
| 16 | 开单时间 | 2025-09-22 17:15:00 | `create_time` | — |
| 17 | 顶部 Logo/公司名 | 君达集配 | 打印配置 | — |
| 18 | 服务热线 | 4006065656 | 打印配置 | — |
| — | 二维码 | — | `waybill_no + "-" + n` | QRCode；与条码同值，见 §4.9 |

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
| 底部 | 自定义说明 | 感谢语 + 免责声明（可多段） | — | — | 模版 `footer_text`（多行、可编辑、可显隐） |

### 4.3 可显隐字段

`relatedNo`、`dest`、`destHub`、`destHubPhone`、`originHub`、`originHubPhone`、`senderName`、`senderPhone`、`receiverName`、`receiverPhone`、`receiverAddress`、`goodsName`、`package`、`quantity`、`weight`、`volume`、`deliveryMethod`、`declaredValue`、`payMethod`、`totalFee`、`codAmount`、`collectTotal`、`waitNotice`、`receiptCount`、`remark`、`qrCode`、`signature`；模版级：`showTitle`、`showHotline`、`showLogo`、`showFooter`。

成对行（包装/件数等）：只关一侧时另一侧占满整行；两侧都关则整行折叠。

### 4.4 脱敏规则

- 标签：手机号 `前3 + **** + 后4`；姓名 3 字 `首+*+末`、2 字 `首+*`、4 字以上 `首+***+末`；地址完整。
- 小票：电话/姓名/地址完整（客户联）。

### 4.5 份数与边界

- **开单页**：标签份数 = `min(件数, label_max_copies)`；件数 > 上限只打上限张，界面提示「件数超过上限，仅打印 N 张」；`n/N` 的 N = 实际打印张数。
- **补打入口**：标签份数由用户手动输入，不按件数联动，规则见 §4.8.2。
- 份数输入允许在 `1 ~ 上限` 内修改；开单页件数变化且用户未手动改过时自动跟随；重置后恢复自动。
- 小票份数默认 1，范围 1–20。
- 标签多页：每张内容不同（运单号后缀 `-n`、`n/N`），用 `NewPage()`；小票同内容，用 `SET_PRINT_COPIES`。

### 4.6 条码/二维码

- 标签条码：Code128，值为 `waybill_no + "-" + n`（n 为第几张），`ADD_PRINT_BARCODE(..., "Code128", value)`。
- 标签二维码：值为 `waybill_no + "-" + n`，`ADD_PRINT_BARCODE(..., "QRCode", value)`。
- 小票二维码：仍为原运单号，不加后缀，放在「是否等通知/回单数量/运单备注」右侧。
- 不依赖图片生成库，使用 C-Lodop 原生条码输出。

### 4.7 小票底部自定义说明

参考图红框部分是小票末尾的两段说明，不能在代码里写死，必须**随小票模版配置**。

| 字段 | 类型 | 说明 |
|---|---|---|
| `footer_text` | 多行文本 | 底部说明正文，`\n` 分段；仅属于当前模版 |
| `show_footer` | 布尔 | 是否打印底部说明；关闭后整段不输出、不留空 |

默认文案（新建模版时注入，可改）：

```
感谢您对君达集配的认可。
无包装货物，保丢不保损。本次托运未声明货物价值货物毁损灭失，双方约定按本次运费的3倍赔偿，最高不超过3000元
```

规则：

1. **模版级归属**：每个小票模版各自保存 `footer_text`，切换模版即切换底部文案；复制模版时一并复制。
2. **可编辑**：配置页模版编辑器内提供多行文本域（默认 4 行高），实时保存到 `content_json`；建议上限 500 字，超出给出提示并按上限截断。
3. **可显隐**：`show_footer` 勾选控制；关闭时打印不留空白。
4. **渲染**：前端 `lodopTemplates.ts` 对文本做 HTML 转义后按换行转 `<br>`，用小字号（约 9pt）输出，可加一条细线分隔；不使用富文本，避免 C-Lodop 渲染差异。
5. **与运单备注区分**：「运单备注」是单据字段，随运单变化；「底部说明」是模版固定文案，不随运单变。
6. **历史兼容**：本次上线前的模版由后端补默认文案；`content_json` 中没有 `footer_text` 时按默认文案处理。

### 4.8 运单列表补打规则

补打是**对已存在运单重新出纸**，不重新保存、不改变运单状态、不触发费用/路由逻辑。

#### 4.8.1 按钮与权限

| 位置 | 按钮 | 启用条件 | 权限码 |
|---|---|---|---|
| 运单管理列表顶部工具栏 | 补打标签 | 已勾选 ≥ 1 票 | `operation:waybill:reprint-label` |
| 运单管理列表顶部工具栏 | 补打小票 | 已勾选 ≥ 1 票 | `operation:waybill:reprint-receipt` |

- 菜单：仍挂在运单管理 1204 下，新增按钮权限 3432/3433。
- 也可在行操作里放单票快捷入口，权限复用同一码；原型只做工具栏批量入口。
- 未勾选时按钮置灰；无权限不显示。
- 未配置本机打印机时，点击先提示「去打印机设置配置本机打印机」，不进入补打。
- 按钮权限种子（挂在运单管理 `1204` 下）：

```sql
INSERT INTO sys_menu
  (id,parent_id,menu_name,menu_type,route_path,component,redirect,perms,icon,terminal_type,sort_order,visible,status,keep_alive,affix,remark)
VALUES
  (3432,1204,'补打标签',3,NULL,NULL,NULL,'operation:waybill:reprint-label',NULL,'PC',90,1,1,0,0,'按钮权限：运单列表批量补打标签'),
  (3433,1204,'补打小票',3,NULL,NULL,NULL,'operation:waybill:reprint-receipt',NULL,'PC',100,1,1,0,0,'按钮权限：运单列表批量补打小票')
ON DUPLICATE KEY UPDATE
  parent_id=VALUES(parent_id),menu_name=VALUES(menu_name),menu_type=VALUES(menu_type),
  perms=VALUES(perms),sort_order=VALUES(sort_order),visible=VALUES(visible),
  status=VALUES(status),remark=VALUES(remark),deleted=0;
```

#### 4.8.2 标签份数规则（补打）

补打标签**不再按件数自动带出、也不与件数联动**，只由使用者手动输入每票份数，交互与补打小票一致：

| 项 | 规则 |
|---|---|
| 输入项 | 「每票份数」一个数字框，默认 1 |
| 适用范围 | 所选每票都打同样的张数 |
| 取值范围 | `1 ≤ N ≤ label_max_copies`（全局上限） |
| 上限处理 | 超过上限时输入框自动夹到上限；多票合计不受上限，上限只约束单票 |
| 件数关系 | 与运单件数无关；件数为 0 也按输入份数打印 |
| 预估 | 弹窗实时显示 `票数 × N = 总张数` |

> 开单页保存并打印的标签份数仍默认取货物件数（那是开单场景的便利默认），本次只改「补打」入口。

#### 4.8.3 小票模版与份数

- 份数：每票统一 `receiptCopies`，默认 1，范围 1–20（多票不做逐票不同份数）。
- 模版：默认取当前用户的**个人默认模版**（无则全局默认）；弹窗内提供下拉可临时改选，可选项为「我的模版 + 全局模版」，与开单页同一套解析逻辑。
- 小票底部文案随所选模版走；改选模版即换底部说明。

#### 4.8.4 批量执行与部分失败

- 按「每票每类型一个 C-Lodop 任务」提交，便于逐票归因；同一台电脑所有票的目标打印机来自同一份本机配置。
- 结果弹窗逐票展示：运单号 / 单据类型 / 打印机 / 份数 / 状态 / 失败原因。
- 部分失败：提供「重试失败项」，只重打失败票，不重复成功票；重试生成新的 `batch_no`，并通过 `retry_of_batch_no` 关联原批次。
- 全成功：显示总票数、总张数。

#### 4.8.5 补打留痕

- 每次补打写 `sys_print_reprint_log`，一票一类型一行，`batch_no` 分组。
- 记录：谁（`operator_id/operator_name`）、何时（`create_time`）、哪台机器（`machine_key`）、哪些运单（`waybill_id/waybill_no`）、单据类型、模版、打印机、份数、结果、失败原因。
- 补打日志只增不改；重试写新批次并关联原批次。
- 管理端可按时间/操作人/运单号查询；普通用户只能看自己的补打记录（服务层过滤）。

### 4.9 标签份数序号规则

每张标签上的**运单号后面追加份数序号**，用于区分同一票的多张标签：

```
Y20261202001-1、Y20261202001-2 … Y20261202001-N
```

| 项 | 规则 |
|---|---|
| 起始 | 每票从 `-1` 开始 |
| 结束 | `-N`，`N` = 该票**本次实际打印张数**（已按上限裁剪后的值） |
| 补零 | **不补零**：`-1`、`-9`、`-10`、`-11`；便于人工识读和扫码解析 |
| 分隔符 | 固定使用半角 `-`，紧跟在原运单号后 |
| 与小票 | **仅标签使用**；小票运单号保持原样，不加后缀 |
| 跨票 | 每票独立从 1 开始，多票之间不连续编号 |
| 跨批次 | 每次打印（含补打/重试）都从 `-1` 重新开始，不接着上一次累加 |
| 超上限 | 分母 `N` 是实际打印张数。例：件数 100、上限 50 → 只出 `-1`～`-50`，不会出现 `-51` |
| 与 `n/N` 字段 | 标签版式里的 `n/N` 与后缀同源：`n` = 后缀数字，`N` = 实际张数；两者必须一致 |

**条码与二维码**：

- Code128 条码值、二维码内容**都使用带后缀的完整编号**（如 `Y20261202001-2`），保证扫码能区分第几张。
- 扫码回查运单时，按「最后一个 `-` + 纯数字」剥离后缀得到原运单号；若原运单号本身以 `-数字` 结尾，**先按完整号匹配运单，匹配不到再剥离后缀重试**。
- 兼容性提示：已有下游扫码流程若强校验「条码必须等于运单号」，需要同步调整解析规则；上线前要用真实扫码枪验证 `-1`、`-10` 两种情况。

---

## 5. 页面设计（无预览）

### 5.1 打印机设置（个人级新菜单）

```
打印机设置
┌ 打印机设置 · 当前用户：家伟 ─────────────────────────────────┐
│ ┌ 一、打印机绑定 ───────────────────────────────────────────┐
│ │ ● 已连接 · 检测到 4 台打印机                  [重新检测]   │
│ │ 标签打印机 [TSC TE244 ▾]  小票打印机 [POS-80C ▾]          │
│ │ 清单打印机 [HP LaserJet Pro M404dn ▾]（选填）              │
│ │ （异常时）⚠ 未检测到打印机，请确认打印插件已启动。          │
│ │ （异常时）⚠ 已绑定的打印机不在本机：TSC TE244，请重新选择。 │
│ │                                  [保存打印机] [测试打印]   │
│ └──────────────────────────────────────────────────────────┘
│ ┌ 二、我的小票模版 ─────────────────────────────────────────┐
│ │ [从全局模版复制 ▾]  [+ 新建]                              │
│ │ 模版列表            │ 编辑区（名称/纸宽/标题/字段显隐）     │
│ │ ● 我的客户联(我的默认)│ ☑ 单号 ☑ 关联单号 ☑ 目的地 …        │
│ │ ○ 精简联            │ 底部说明 ☑显示  [多行文本域]          │
│ │                     │ 小票版式示意（静态说明，不参与预览）   │
│ │                     │ [保存模版] [设为我的默认] [复制] [删除]│
│ └──────────────────────────────────────────────────────────┘
│ ┌ 三、打印测试 ─────────────────────────────────────────────┐
│ │ [测试标签] [测试小票] [测试清单]   最近一次：…             │
│ └──────────────────────────────────────────────────────────┘
└──────────────────────────────────────────────────────────────┘
```

- **页面不展示** `machine_key`、指纹、本机编号、检测结果，也不出现「请选择这台电脑」候选确认；机器识别、指纹匹配、歧义处理全部后端自动完成（见 §2.11）。
- 只在两种情况下给一句提示：C-Lodop 未启动/无打印机；已保存的打印机不在当前电脑。
- 个人小票模版：只有「我的默认」一套；可新建、复制、删除、编辑底部文案；「从全局模版复制」把全局模版复制成个人模版。
- 全局模版在个人页只读，只用于复制；不能在这里修改。
- 打印机下拉由 C-Lodop `GET_PRINTER_COUNT/GET_PRINTER_NAME` 填充；未连接时禁用并提示启动插件。
- 打印机绑定：标签 / 小票 / 清单三类**至少选择一种**即可保存，未选择的类型允许为空；开单打印或补打实际用到未配置的类型时，明确提示「本机未配置 X 打印机，请到打印机设置选择后重试/补打」，不静默失败，也不阻断运单保存。
- 页面固定一屏：打印机设置页不出现整页/内容区滚动条；字段多列压缩，底部说明改为弹窗编辑，模版列表分页展示，超出内容就地收纳。绑定标识由前端 `localStorage` 稳定保存（`machine_key` 后端持久化），刷新、重开浏览器、切换页面后都能读回同一份绑定。
- 测试打印：直接调用 `PRINT()` 打一张测试页，用结果 toast/弹窗反馈。
- **无预览区**：小票模版里的「版式示意」只是静态结构说明，不渲染真实打印内容。
- 权限：`print:setting:view` / `print:setting:edit`。

### 5.2 系统配置（管理员全局）

```
系统配置
┌ 基础配置 ┬ 打印配置（全局） ┐
│ ┌ 一、标签模版（全局） ─────────────────────────────────────┐
│ │ 宽 [70] mm  高 [90] mm  方向 (•竖向 ○横向)                 │
│ │ 最大打印张数 [50]  公司名称 [君达集配]  热线 [4006065656]  │
│ │ Logo [上传]                                                │
│ │ 版式说明：A01 库区 / 广州 运达网点 / …（文字说明，不预览）  │
│ └──────────────────────────────────────────────────────────┘
│ ┌ 二、全局小票模版 ─────────────────────────────────────────┐
│ │ 模版列表            │ 编辑区（名称/纸宽/标题/字段显隐）     │
│ │ ● 默认客户联(全局默认)│ ☑ 单号 ☑ 关联单号 ☑ 目的地 …        │
│ │ ○ 简约客户联        │ 底部说明 ☑显示  [多行文本域]          │
│ │                     │ [保存模版] [设为全局默认] [复制] [删除]│
│ └──────────────────────────────────────────────────────────┘
│ ┌ 三、清单纸张 ─────────────────────────────────────────────┐
│ │ A4 210 × 297mm（激光打印机）                              │
│ └──────────────────────────────────────────────────────────┘
│                                          [保存全局配置]      │
└──────────────────────────────────────────────────────────────┘
```

- **不再出现**：机器识别信息、打印机绑定、个人小票模版、打印测试——绑定与个人模版移到「打印机设置」，机器识别完全不出现在页面。
- 全局小票模版由管理员维护，至少保留一套「全局默认」；所有登录用户只读引用。
- 权限：`system:config:print:view` / `system:config:print:edit`。

### 5.3 开单页

```
底部：
标签打印 [2] 张（默认=件数，最多50）  小票打印 [1] 张
                         [重置] [保存] [保存并打印 ▾]
                                         ├ 默认模版（我的：我的客户联）
                                         ├ ── 我的模版 ──
                                         │  我的客户联（我的默认）/ 精简联
                                         └ ── 全局模版 ──
                                            默认客户联（全局默认）/ 简约客户联
```

- 下拉默认项要标明来源：`默认模版（我的：XX）` 或 `默认模版（全局：YY）`。
- 个人模版与全局模版分组展示；全局模版只读，选中后只影响本单。

点击「保存并打印」：

1. 校验表单；
2. 调保存接口；
3. **保存成功** → 检查本机配置：已配置才调 C-Lodop 打印标签、小票；
4. 保存失败 → 不调用任何打印指令；
5. 本机未配置 → 运单仍保存成功，但不打印，弹窗提示去配置；
6. 打印结果弹窗：
   - 全部成功：绿色「保存并打印成功」，显示标签/小票份数与打印机；
   - 部分失败：琥珀色「运单已保存，部分打印失败」，列出失败项和原因，提供「重试失败项」；
   - 保存失败：红色「保存失败，未发送打印任务」，提供「返回修改 / 重试保存」；
   - 本机未配置：琥珀色「运单已保存，本机未配置打印机」，提供「去配置本机打印机」；
7. 成功后可「完成并继续开单」重置表单；打印失败不回滚运单。

### 5.4 结果弹窗（替代预览）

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
- 未检测到打印机时，运单保存成功、打印步骤显示「未执行」，底部按钮为「去设置打印机 / 关闭」。

### 5.5 运单管理 → 批量补打

```
运单管理
┌ 筛选条件 … ────────────────────────────────────────────────┐
│ [导出] [补打标签] [补打小票]             已选 3 票           │
├──┬──────────┬────────┬──────┬────────┬──────────┬──────────┤
│☑ │ 运单号    │ 目的地  │ 件数 │ 状态   │ 开单时间  │ 操作      │
│☑ │ YD...001 │ 广州    │ 2    │ 已开单 │ 11:20    │ 详情      │
│☑ │ YD...002 │ 深圳    │ 5    │ 已开单 │ 11:25    │ 详情      │
│☑ │ YD...003 │ 东莞    │ 1    │ 已开单 │ 11:31    │ 详情      │
└──┴──────────┴────────┴──────┴────────┴──────────┴──────────┘
```

补打弹窗（以补打标签为例）：

```
┌ 补打标签 · 已选 3 票 ────────────────────────────────────┐
│ 每票份数  [ 1 ] 张（1–50，手动输入，不与件数联动）         │
│ 预估：3 票 × 1 张 = 3 张                                  │
│ 标签编号：YD...001-1、YD...002-1、YD...003-1              │
│ 打印机：TSC TE244                                          │
│                                     [取消] [开始补打]      │
└──────────────────────────────────────────────────────────┘
```

补打小票弹窗：份数统一 `[1]` 张/票 + 模版下拉（默认「我的客户联（我的默认）」，可切全局模版）；小票运单号不加后缀。

结果弹窗逐票展示，部分失败可「重试失败项」：

```
┌ 批量补打结果 · 批次 B20261202-03 ─────────────────────────┐
│ 成功 2 票 / 失败 1 票 / 共 3 张                            │
│ 运单号     类型  打印机      份数  状态   说明              │
│ YD...001   标签  TSC TE244   1     成功   JOB-...          │
│ YD...002   标签  TSC TE244   1     成功   JOB-...          │
│ YD...003   标签  TSC TE244   1     失败   打印机脱机        │
│                          [关闭] [重试失败项]               │
└──────────────────────────────────────────────────────────┘
```

- 补打按钮在列表顶部工具栏，勾选后启用；未勾选置灰。
- 弹窗内不出现标签/小票图像预览。
- 补打不重新保存运单；成功后列表状态不变。

---

## 6. 接口设计

### 6.1 配置与模版

| 方法 | 路径 | 说明 | 权限 |
|---|---|---|---|
| GET | `/print/config` | 全局配置（标签尺寸/方向/上限/公司/热线/清单纸张） | 登录可读 |
| PUT | `/print/config` | 保存全局配置 | `system:config:print:edit` |
| GET | `/print/machine-config` | 后端按 HttpOnly cookie + 指纹自动识别本机，自动建档/找回；只返回打印机名与检测状态，不返回机器标识 | `print:setting:view` |
| PUT | `/print/machine-config` | 保存本机打印机；机器由后端识别，前端不传机器标识 | `print:setting:edit` |
| GET | `/print/templates?scope=PERSONAL` | 当前用户的个人模版列表 | `print:setting:view` |
| GET | `/print/templates?scope=GLOBAL` | 全局模版列表（只读） | 登录可读 |
| GET | `/print/templates/effective` | 返回当前生效的默认模版（个人默认→全局默认→内置） | 登录可读 |
| POST/PUT/DELETE | `/print/templates` | `PERSONAL` 只能操作自己的；`GLOBAL` 需全局编辑权限 | 见下行 |
| PUT | `/print/templates/{id}/default` | 设为默认；个人默认限本人，全局默认需管理员 | `print:setting:edit` / `system:config:print:edit` |
| POST | `/print/templates/{id}/copy-to-personal` | 把全局模版复制为当前用户的个人模版 | `print:setting:edit` |
| POST | `/print/logo` | 上传 Logo（全局） | `system:config:print:edit` |

> 打印机枚举不经过后端：前端直接用 C-Lodop API 取本机打印机。
> `machine_key` 存在 **HttpOnly cookie** 中，JS 不可读；页面不展示、也不传机器标识。
> 指纹冲突由服务端按「最近使用 + 打印机齐全」自动选一条，不再返回候选让用户确认。
> 个人模版查询/更新在服务层强制追加 `owner_user_id = 当前用户`；只有 `print:setting:manage-others` 才能按用户查看/代配。

`GET /print/machine-config` 响应示例：

```json
{
  "labelPrinter": "TSC TE244",
  "receiptPrinter": "POS-80C",
  "manifestPrinter": "HP LaserJet Pro M404dn",
  "detected": true,
  "missingPrinters": []
}
```

> 新机器首次访问时 `detected=true` 但三个打印机字段为空，前端提示选择并保存；C-Lodop 不可用时 `detected=false`，页面只显示「未检测到打印机，请确认打印插件已启动。」

### 6.2 打印数据

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/print/waybills/{id}/task?templateId=&labelCopies=&receiptCopies=` | 返回标签/小票结构化打印数据（无预览、无 PDF）；`templateId` 为空时按「个人默认 → 全局默认 → 内置」解析 |

> `templateId` 必须校验可见性：个人模版只能引用自己的；全局模版人人可引用；越权引用返回 403。

响应示例：

```json
{
  "waybillId": 123,
  "waybillNo": "YD20261202000001",
  "label": {
    "copies": 2,
    "copyIndex": 1,
    "copyTotal": 2,
    "barcodeValue": "YD20261202000001-1",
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
    "footer": {
      "show": true,
      "lines": [
        "感谢您对君达集配的认可。",
        "无包装货物，保丢不保损。本次托运未声明货物价值货物毁损灭失，双方约定按本次运费的3倍赔偿，最高不超过3000元"
      ]
    },
    "rows": [
      { "key": "waybillNo", "label": "单号", "value": "11223344", "span": 3 },
      { "key": "destHub", "label": "运达网点", "value": "广州", "rightLabel": "电话", "rightValue": "18888299989" }
    ],
    "show": { "relatedNo": true, "totalFee": false }
  }
}
```

> 后端只给数据，前端 `lodopTemplates.ts` 统一组装 HTML；标签/小票版式只有前端一份实现。
> 标签 `copyIndex/copyTotal` 由前端按张生成：第 n 张的 `barcodeValue = waybillNo + "-" + n`，二维码同值；小票不生成后缀。

### 6.3 保存接口

复用现有 `POST /operation/waybills`。**打印调用必须在其成功返回之后**；保存失败直接结束，不进入打印流程。

### 6.4 补打接口

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/print/reprint/task` | 入参 `{ waybillIds, types, labelCopies, receiptCopies, templateId }`；校验权限与数据权限，解析每票份数/模版，生成 `batch_no` 并写 `PENDING` 日志，返回逐票打印数据 |
| POST | `/print/reprint/result` | 前端打印后回传逐票结果 `{ batchNo, items:[{logId,status,failReason}] }`，服务端更新日志 |
| GET | `/print/reprint/logs` | 管理端按时间/操作人/运单号分页查询补打日志 |

请求示例：

```json
{
  "waybillIds": [101, 102, 103],
  "types": ["LABEL"],
  "labelCopies": 2,
  "receiptCopies": 1,
  "templateId": null
}
```

响应示例（节选）：

```json
{
  "batchNo": "B202612020003",
  "items": [
    { "logId": 9001, "waybillId": 101, "waybillNo": "YD20261202000001",
      "type": "LABEL", "copies": 2, "barcodeValues": ["YD20261202000001-1","YD20261202000001-2"], "printer": "TSC TE244", "task": { } },
    { "logId": 9002, "waybillId": 102, "waybillNo": "YD20261202000002",
      "type": "LABEL", "copies": 2, "barcodeValues": ["YD20261202000002-1","YD20261202000002-2"], "printer": "TSC TE244", "task": { } }
  ]
}
```

规则：

- `waybillIds` 去重，最多 100 票/次（可配）；逐票校验数据权限，越权返回 403 并整批拒绝。
- `templateId` 为空按个人默认→全局默认→内置解析；指定时必须可见。
- `labelCopies` 为手动输入的统一每票份数，`types` 含 `LABEL` 时必填，范围 `1 ~ label_max_copies`。
- 标签每张生成 `barcodeValues`：`waybillNo-1 … waybillNo-N`，不补零；小票不生成。
- 服务端按全局 `label_max_copies` 再兜底裁剪一次，防止前端绕过。
- 补打不调用运单保存接口，不改运单状态。

---

## 7. 数据库设计（待审批，不执行）

### 7.1 `sys_print_config`（全局单行）

全局单行：标签宽高/方向/上限、公司名、热线、Logo、清单纸张。**不再保存默认模版 ID**——全局默认由 `sys_print_template` 中 `scope=GLOBAL` 且 `is_default=1` 的行表达，避免两处维护。

### 7.2 `sys_print_template`（小票模版：全局 + 个人共用一张表）

```sql
-- 在 v1.1 表结构上增加两列（示意，不执行）
ALTER TABLE `sys_print_template`
  ADD COLUMN `scope` VARCHAR(16) NOT NULL DEFAULT 'GLOBAL'
    COMMENT 'GLOBAL=管理员全局模版；PERSONAL=用户个人模版' AFTER `id`,
  ADD COLUMN `owner_user_id` BIGINT UNSIGNED NULL DEFAULT NULL
    COMMENT 'PERSONAL 模版归属用户；GLOBAL 为 NULL' AFTER `scope`,
  ADD KEY `idx_scope_owner` (`scope`, `owner_user_id`),
  ADD KEY `idx_scope_default` (`scope`, `is_default`);
```

归属规则：

| scope | owner_user_id | 谁能看 | 谁能改 | 默认标记 |
|---|---|---|---|---|
| `GLOBAL` | NULL | 所有登录用户（只读） | `system:config:print:edit` | 全局唯一一套 `is_default=1` |
| `PERSONAL` | 用户 ID | 仅本人；`manage-others` 可代看 | 仅本人（`print:setting:edit`） | 每人最多一套 `is_default=1` |

- `content_json` 内保存：字段显隐 `show`、**底部说明 `footer_text`（多行文本）**、**底部显隐 `show_footer`**。
- 个人默认/全局默认都用 `is_default` 表达；默认唯一性在服务层事务内保证（先把同 scope/owner 的其他行置 0，再置 1，`SELECT ... FOR UPDATE` 防并发）。
- 硬删除模版前检查是否被引用；建议逻辑删除，个人默认被删时自动回退全局默认。
- 不拆成两张表：字段与编辑器完全一致，拆表会产生两套 CRUD 和两套默认逻辑；用 `scope + owner_user_id` 一张表更简单。

### 7.3 `sys_print_machine_config`（按电脑存打印机）

```sql
CREATE TABLE `sys_print_machine_config` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `machine_key` CHAR(36) NOT NULL COMMENT '本机标识(UUID)，首次保存生成，公开标识非密钥',
  `machine_code` VARCHAR(64) NULL DEFAULT NULL COMMENT '本机编号(IT资产/门店编号)，选填，全局唯一',
  `machine_name` VARCHAR(64) NULL DEFAULT NULL COMMENT '本机显示名，如 开单台-01',
  `machine_fingerprint` CHAR(64) NULL DEFAULT NULL COMMENT '本机软指纹 SHA-256，用于换浏览器/清缓存找回',
  `label_printer` VARCHAR(128) NULL DEFAULT NULL COMMENT '标签打印机名称',
  `receipt_printer` VARCHAR(128) NULL DEFAULT NULL COMMENT '小票打印机名称',
  `manifest_printer` VARCHAR(128) NULL DEFAULT NULL COMMENT '清单/激光打印机名称',
  `lodop_version` VARCHAR(32) NULL DEFAULT NULL COMMENT '最近一次保存时的C-Lodop版本',
  `first_seen_time` DATETIME NULL DEFAULT NULL COMMENT '首次识别时间',
  `last_seen_time` DATETIME NULL DEFAULT NULL COMMENT '最近一次使用/心跳时间',
  `create_by` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '创建人',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '最后修改人',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_machine_key` (`machine_key`),
  UNIQUE KEY `uk_machine_code` (`machine_code`),
  KEY `idx_fingerprint` (`machine_fingerprint`),
  KEY `idx_last_seen` (`last_seen_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='按电脑保存打印机绑定：同一台电脑所有账号共用一份';
```

变化（相对 v1.2 的 `sys_print_user_config`）：

- 删除 `user_id` 唯一键，改为 `machine_key` 唯一；**不再按账号隔离**。
- 新增 `machine_code`、`machine_name`、`machine_fingerprint`、`first_seen_time`。
- `update_by/update_time` 仅用于审计与排障，不在页面展示。
- 索引 `idx_fingerprint` 支撑自动找回；`idx_last_seen` 支撑同指纹多条时由后端取最近使用的一条。

> 不新增「机器-账号」关联表：配置属于机器，不属于人，账号只带权限。

### 7.4 权限、数据权限、回滚

- 菜单/按钮权限：菜单 1110；按钮 3427 `print:setting:view`、3428 `print:setting:edit`、3429 `print:setting:manage-others`（挂在 1110）；3430 `system:config:print:view`、3431 `system:config:print:edit`（挂在 1108）。
- `DataScopeTables.EXEMPT_TABLES` 增加 `sys_print_config`、`sys_print_template`、`sys_print_machine_config`、`sys_print_reprint_log`。
- 豁免不等于放行，服务层必须自己限制：
  - `sys_print_template`：`GLOBAL` 只读放开；`PERSONAL` 所有查询/更新/删除强制 `owner_user_id = 当前用户`；`manage-others` 才允许按指定用户查询/代配。
  - `sys_print_machine_config`：只允许按 HttpOnly cookie 中的 `machine_key` / 指纹访问本机记录；不提供页面级全量列表。
  - `sys_print_config`：读放开，写需 `system:config:print:edit`。
  - `sys_print_reprint_log`：普通用户只能查自己的（`operator_id = 当前用户`）；管理端查询需 `operation:waybill:reprint-log` 或全局打印查看权限。
- 不暴露全量机器列表；普通用户也不能查看他人个人模版。
- 回滚：删除四张表 + 菜单 1110 + 按钮 3427–3431、3432–3433 + 代码豁免登记。

### 7.5 `sys_print_reprint_log`（补打留痕）

```sql
CREATE TABLE `sys_print_reprint_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `batch_no` VARCHAR(32) NOT NULL COMMENT '补打批次号，同一次提交共用',
  `retry_of_batch_no` VARCHAR(32) NULL DEFAULT NULL COMMENT '重试时关联的原批次号',
  `waybill_id` BIGINT UNSIGNED NOT NULL COMMENT '运单ID',
  `waybill_no` VARCHAR(32) NOT NULL COMMENT '运单号快照',
  `print_type` VARCHAR(16) NOT NULL COMMENT 'LABEL=标签；RECEIPT=小票',
  `template_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '小票模版ID（标签为空）',
  `template_name` VARCHAR(64) NULL DEFAULT NULL COMMENT '模版名称快照',
  `printer_name` VARCHAR(128) NULL DEFAULT NULL COMMENT '目标打印机',
  `copies` INT NOT NULL DEFAULT 1 COMMENT '份数',
  `status` VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/SUCCESS/FAILED/SKIPPED',
  `fail_reason` VARCHAR(255) NULL DEFAULT NULL COMMENT '失败原因',
  `machine_key` CHAR(36) NULL DEFAULT NULL COMMENT '执行补打的机器标识',
  `operator_id` BIGINT UNSIGNED NOT NULL COMMENT '操作人ID',
  `operator_name` VARCHAR(64) NOT NULL COMMENT '操作人姓名快照',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '补打时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '结果更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_batch` (`batch_no`),
  KEY `idx_waybill` (`waybill_id`),
  KEY `idx_operator_time` (`operator_id`, `create_time`),
  KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='补打留痕：一票一类型一行，只增不改（仅更新结果状态）';
```

- 只增不改：业务内容不回写，只允许从 `PENDING` 更新为最终结果。
- 索引支撑「按批次/按运单/按操作人+时间」查询。
- 保留期建议 ≥ 1 年；清理由运维定时任务，不做页面删除。

---

## 8. 后端实现设计

- 模块：`com.yunshu.modules.print`。
- 实体/Mapper：`SysPrintConfig`、`SysPrintTemplate`、`SysPrintMachineConfig`。
- 服务：
  - `PrintConfigService`：全局配置读写（标签参数/公司/热线/清单纸张）。
  - `PrintTemplateService`：`GLOBAL`/`PERSONAL` 双 scope 的 CRUD；个人模版强制 `owner_user_id` 过滤；默认模版（个人/全局）事务互斥；`effective` 解析（个人默认→全局默认→内置）；全局模版复制为个人；底部文案默认值与长度校验。
  - `PrintMachineConfigService`：按 `machine_key` 新建/更新；按指纹 `resolve`（EXACT/MULTIPLE/NONE）；按编号查找；更新 `last_seen_time`。打印机存在性由前端 C-Lodop 校验，后端只校验非空与长度。
  - `PrintTaskService`：按运单解析标签/小票数据（库区、线路/外转、脱敏、电话优先级、到付合计、模版底部文案）。
  - `PrintReprintService`：批量补打校验（权限、数据权限、票数上限）、份数解析（按件数/统一份数、上限裁剪）、模版解析、批次号生成、逐票日志写入与结果回写、重试批次关联。
- **不引入 PDF 库**、不生成图片、不做预览。
- 校验：标签宽 40–150mm、高 40–200mm、上限 1–200；小票纸宽 58/76/80；同一 `scope + owner_user_id` 下模版名称唯一；同一 `scope + owner_user_id` 下默认模版唯一；全局默认至少保留一套；`footer_text` ≤ 500 字；`machine_code` 全局唯一；`machine_key` 服务端生成、不接受前端指定。
- 权限：打印任务接口复用运单详情的数据权限，越权 403。

---

## 9. 前端实现设计

### 9.1 文件

修改：
- `views/system/config/index.vue`：**瘦身为全局项**——标签参数、全局小票模版与全局默认、清单纸张；移除机器识别信息/打印机绑定/个人模版/打印测试。
- `views/operation/create/index.vue`：底部份数、保存并打印、结果弹窗；模版下拉分「我的模版 / 全局模版」。
- `views/operation/waybill/index.vue`：勾选列、工具栏「补打标签/补打小票」、批量补打弹窗与结果弹窗。
- `views/transport/loading/components/TripPrintDialog.vue`：若接清单，改为 C-Lodop（Q1）。
- 路由：新增 `/print/setting` 与菜单 1110 对应。

新增：
- `views/print/setting/index.vue`：个人级打印机设置页（打印机绑定 + 我的小票模版 + 打印测试），**不展示任何机器识别信息**。
- `components/print/PrintResultDialog.vue`：保存/打印结果、部分失败、未检测到打印机、重试。
- `components/print/ReprintDialog.vue`：批量补打份数/模版选择、预估张数、逐票结果、重试失败项。
- `components/print/PrinterBindingPanel.vue`：打印机下拉 + 两种最简异常提示。
- `components/print/LabelTemplatePanel.vue`：仅全局页使用。
- `components/print/ReceiptTemplatePanel.vue`：接收 `scope=GLOBAL|PERSONAL` 与 `ownerUserId`；含「底部说明」多行编辑与显隐、静态版式示意。
- `api/print.ts`、`types/print.ts`
- `utils/lodop.ts`：加载/获取 C-Lodop、枚举打印机、打印、状态轮询。
- `utils/machine.ts`：只负责计算本机指纹；`machine_key` 由服务端写入 HttpOnly cookie，前端不读写、不展示。
- `utils/lodopTemplates.ts`：标签/小票 HTML 组装（简单表格 + 绝对定位，适配 C-Lodop），底部文案转义与换行处理。
- 静态资源：官方 `LodopFuncs.js`（本地托管，随系统版本发布）。

`utils/machine.ts` 关键点：

```ts
export async function computeFingerprint(printers: string[], lodopVersion: string) {
  const raw = [
    [...printers].sort().join('|'),
    lodopVersion,
    Intl.DateTimeFormat().resolvedOptions().timeZone,
    `${screen.width}x${screen.height}@${window.devicePixelRatio}`,
    navigator.hardwareConcurrency || 0,
    navigator.platform || ''
  ].join('::');
  const buf = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(raw));
  return [...new Uint8Array(buf)].map(b => b.toString(16).padStart(2, '0')).join('');
}
```

> 指纹不含 UA 浏览器版本，目的是同机换浏览器仍能匹配；它只用于后端自动匹配，不作为身份凭证，也不在页面展示。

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
 → 成功：确认打印机
     ├ 未检测到打印机：弹「运单已保存，未检测到打印机，未打印」+ 去设置打印机
     └ 正常：
        → GET /print/waybills/{id}/task（含模版底部文案）
        → 组装标签 HTML（N 页） / 小票 HTML
        → C-Lodop 打印标签（指定标签打印机）
        → C-Lodop 打印小票（指定小票打印机）
        → On_Return / 状态轮询聚合
        → 结果弹窗：成功 / 部分失败
 → 成功：重置表单；失败：保留表单，可重试
```

### 9.4 结果反馈

- 标签、小票分别记录：`pending / printing / success / failed / skipped`。
- 失败原因来自 C-Lodop 状态码/描述、打印机不存在、纸张不支持、保存接口错误、未检测到打印机。
- 「重试失败项」只重打失败的单据，不重新保存运单。
- 「完成并继续开单」仅在保存成功后出现。
- 未检测到打印机时，标签/小票标记 `skipped`，弹窗给「去设置打印机」，设置完成后可手动重试。
- 底部文案来自当前小票模版；`show_footer=false` 时整段不输出。
- 不使用任何 `PREVIEW()` 调用。

### 9.5 批量补打流程

```
运单列表勾选 N 票
 → 点「补打标签/补打小票」（权限 + 打印机检测）
 → 打开补打弹窗：手动输入每票份数（标签/小票一致）、小票模版、预估张数
 → POST /print/reprint/task（服务端二次裁剪上限、校验数据权限、写 PENDING 日志）
 → 前端逐票组装 HTML，按票逐类型调用 C-Lodop
 → 逐票收集状态
 → POST /print/reprint/result 回写结果
 → 结果弹窗：成功/失败逐票明细；失败项可重试
 → 重试：只提交失败票，生成新 batch_no 并关联 retry_of_batch_no
```

- 补打与开单打印共用 `utils/lodop.ts`、`utils/lodopTemplates.ts`，不重复实现版式。
- 补打失败不回滚任何运单状态，只影响本次补打结果。

---

## 10. 实施阶段与验收

| 阶段 | 内容 |
|---|---|
| P0 | DDL（含全局/个人模版、按电脑绑定、补打日志）+ 菜单/权限种子 + 指纹找回 |
| P1 | 打印数据接口（标签/小票数据解析，含模版底部文案、默认模版解析） |
| P2 | **打印机设置个人页**：只保留打印机选择 + 个人模版 + 打印测试；机器识别后端自动 |
| P3 | **系统配置瘦身**：只保留全局标签参数 / 全局小票模版 / 清单纸张 |
| P4 | 开单页保存并打印 + 结果弹窗 + 重试 |
| P5 | **运单列表批量补打**：勾选、份数规则、模版选择、结果反馈、补打留痕 |
| P6 | C-Lodop 联调：标签/小票/清单、纸张/份数/状态 |
| P7 | 清单/装车单接入：本期只做配置与权限预留，下一期接入（Q1 已拍板） |

验收：

1. HTTP 测试环境：不装证书，C-Lodop 8000 出纸。
2. HTTPS 生产环境：C-Lodop 8443 出纸，不安装自签证书；证书过期时升级 C-Lodop。
3. 保存失败时，C-Lodop 未被调用（无打印任务）。
4. 保存成功后自动打印标签 N 张、小票 M 张；标签每张 `n/N` 与运单号后缀 `-n` 一致。
5. 标签份数超过上限只打上限张。
6. 小票字段显隐、纸宽、默认模版生效。
7. 打印机不存在/离线/缺纸/纸张不支持时，结果弹窗给出明确原因。
8. 部分失败可只重试失败项；运单不回滚。
9. 页面不存在任何打印预览区和预览弹窗（模版里的「版式示意」为静态说明）。
10. 越权不能打印他人运单；无权限不能改配置。
11. **按电脑保存**：同一台电脑用 A、B 两个账号登录，读到同一份打印机配置；A 修改后 B 刷新生效，页面不展示「最近更新」。
12. **换浏览器**：同一台电脑换浏览器打开，后端按指纹自动找回，不弹候选、不要求用户确认。
13. **清缓存**：仅清缓存仍能直接认到；清除站点数据后自动按指纹找回；极端冲突时后端新建记录，用户重选一次即可。
14. **页面无机器信息**：设置页不出现 `machine_key`、指纹、本机编号、检测结果、候选列表；只有 C-Lodop 未启动或绑定的打印机不在本机时，给一句最简提示。未检测到打印机时保存并打印只保存运单、不打印。
15. **底部文案**：小票模版可编辑多行底部说明，保存后按该模版打印；关闭「底部说明」后不打印；切换模版时文案随之切换。
16. **菜单归属**：普通账号只看到「打印机设置」，看不到「系统配置」；在打印机设置能改本机绑定和个人模版，不能改全局标签参数。
17. **系统配置瘦身**：系统配置 → 打印配置只有标签参数、全局小票模版、清单纸张，没有本机绑定和个人模版。
18. **默认模版取用**：用户有个人默认时开单页默认用它；没有个人默认时用全局默认；两者都没有时用内置兜底；下拉里能看到实际来源。
19. **个人模版隔离**：A 用户看不到 B 的个人模版；`templateId` 越权引用返回 403；管理员未授 `manage-others` 时也看不到他人个人模版。
20. **全局默认保护**：全局至少保留一套默认；删除/停用当前全局默认必须同时指定新的全局默认。
21. **补打按钮**：运单列表勾选后「补打标签/补打小票」启用；未勾选置灰；无权限不显示。
22. **标签份数**：补打标签只手动输入每票份数，不与件数联动；每票份数受上限约束；标签 `n/N` 按每票实际张数。
23. **标签编号后缀**：每张标签运单号为 `原运单号-1 … -N`，不补零；条码/二维码同值；小票不加后缀；超上限时 N 为实际张数。
24. **扫码兼容**：扫码枪能识别 `-1` 与 `-10`；扫码回查能正确剥离后缀得到原运单号。
25. **小票模版**：补打默认用个人默认，弹窗内可切全局/其他个人模版；底部文案随模版。
26. **批量部分失败**：逐票显示结果，失败可只重试失败票；成功票不重复打印；不改变运单状态。
27. **补打留痕**：每票每类型一条日志，记录操作人/时间/机器/运单/类型/模版/打印机/份数/结果；重试批次可关联原批次。

---

## 11. 确认清单

### 11.1 已拍板

| 事项 | 结论 |
|---|---|
| 打印通道 | C-Lodop（官方本地打印服务） |
| 预览 | 标签/小票都不做预览 |
| 保存与打印顺序 | 先保存成功，再打印；保存失败不打印 |
| 打印机配置粒度 | **按电脑**（`machine_key`）；同机多账号共用 |
| 标签份数 | `min(件数, 上限)`；超上限只打上限；分母=实际张数 |
| 按钮文案 | 「保存并继续开单」改为「保存并打印」 |
| 小票底部说明 | 模版内多行自定义文案，可显隐、随模版保存 |
| 补打入口 | 运单管理列表工具栏，勾选多票批量补打 |
| 补打标签份数 | 手动输入每票份数，不与件数联动；每票受上限约束 |
| 标签编号后缀 | 运单号后加 `-n`（不补零）；条码/二维码同值；小票不加 |
| 补打小票模版 | 默认个人默认，弹窗内可改选个人/全局模版 |
| 补打留痕 | `sys_print_reprint_log` 一票一类型一行，可追责 |
| 功能归属 | 新增个人级「打印机设置」菜单；系统配置只保留全局项 |
| 个人模版归属 | `scope=PERSONAL + owner_user_id`，按人隔离 |
| 默认模版 | 个人默认优先，全局默认兜底，内置兜底最终 |
| 管理员边界 | 机器识别后端自动，页面不展示、不代配；他人个人模版默认不可见，`manage-others` 可代看 |

### 11.2 已确认口径

| # | 事项 | 结论 |
|---|---|---|
| Q1 | 运输清单/装车单范围 | 本期只做打印机配置与权限预留，装车单下一期接入 C-Lodop |
| Q2 | 小票「到付合计」 | `collect_fee + cod_amount`，与提货「应收合计」同口径 |
| Q3 | 谁能改这台电脑的打印机 | 默认授予开单员 `print:setting:view + edit`；管理员用 `manage-others` 代配（仅接口/运维，不做机器列表页） |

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
  const code = waybillNo + '-' + (i+1); // 运单号-份数序号，不补零
  l.ADD_PRINT_HTM(0,0,'100%','100%', labelHtml(i+1, N));
  l.ADD_PRINT_BARCODE(0,0,0,0,'Code128', code); // 坐标为实际布局值
  l.ADD_PRINT_BARCODE(0,0,0,0,'QRCode', code);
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

---

## 14. 打印通道取舍（2026-12-02 实施补充）

### 14.1 结论

| 访问端 | 打印通道 | 打印机选择 | 交互 |
|---|---|---|---|
| macOS | 浏览器打印（隐藏 iframe + `@page` + `window.print()`） | 系统打印对话框内选择 | 每次打印弹系统对话框 |
| Windows | C-Lodop 插件（`SET_PRINTER_INDEX` 绑定打印机） | 读取已绑定打印机 | 静默打印，无对话框 |

### 14.2 为什么 macOS 不用 Lodop

本机实测 Lodop7 macOS 7.1.4.2 生成的 PDF 内容流缺少坐标翻转（内容 y 为负、无 `1 0 0 -1 0 H cm`），任务返回成功但整页空白；连 `ADD_PRINT_TEXT` + A4 也空白。属于插件自身缺陷，应用侧参数无法修正，因此 macOS 改走浏览器打印。

### 14.3 macOS 浏览器打印的已知限制

1. 每次打印都会弹出系统打印对话框，需人工确认；
2. 对话框中的打印机由用户选择，应用无法静默指定已绑定的打印机；
3. 批量补打（多票）会逐票弹对话框，暂未合并为一次打印任务；
4. 纸张尺寸由 `@page { size: 70mm 90mm; margin: 0 }` 声明，需打印机驱动支持该自定义纸张，否则可能被驱动缩放到可用纸张。

### 14.4 Windows 侧不变

Windows 继续使用 C-Lodop：`SET_PRINTER_INDEX(绑定打印机)` + `SET_PRINT_PAGESIZE` + `ADD_PRINT_HTM`，静默出纸，不受上述限制。

### 14.5 实现位置

- `frontend/src/utils/browserPrint.ts`：iframe 打印通道，等待图片/字体就绪后调起打印；
- `frontend/src/utils/lodop.ts`：按 `detectClientOs()` 分流，macOS 走浏览器、Windows 走 C-Lodop；
- `frontend/src/utils/printTemplates.ts`：标签/小票 HTML，标签内置 SVG 二维码与 Code128。

### 14.6 验收记录

- 实际任务 `GET /api/v1/print/waybills/162/task` 数据渲染，Chrome `@page` 输出 PDF 页面 198×255.12pt（70×90mm）；
- 2 份时输出 2 页，首页显示 `1/2`、条码值 `...-1`；
- 1 份 PDF 已发送 `HP_Laser_MFP_136w__AA_02_12_`，CUPS 任务 `-109` 完成。
