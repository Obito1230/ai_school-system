# AI 赋能的校园互助服务平台（v1.0 · Java + Vue）

面向在校学生与退休教职工的校园互助系统：语音/文字/拍照发布求助 → AI 语义解析 → 风险分级与人机协同审核 →
任务广场接单 → 完成评价 → 信用积分闭环；管理端提供复核、规则配置、官方任务、用户与审计管理。

> **2026-12 重构**：后端由 Python/FastAPI 迁移为 **Java 8 + Spring Boot 2.7 + SQLite**，
> 前端由三个单文件 HTML 迁移为 **Vue 3 + Vite** 单应用三入口。
> 原系统功能、页面入口（`/app/`、`/elder/`、`/admin/`）与 API 契约保持不变；
> 旧数据库 `data/app.db`、旧账号密码与 JWT 均可继续使用（PBKDF2 / HS256 格式兼容）。
>
> 仓库只保留当前 Java + Vue 源码、构建脚本与本 README；旧 Python/HTML 版本未上传。
> 对外分发的「完整可运行包」额外包含已构建 jar、`docs/`、验证截图和架构/计划说明，解压后可直接启动。

---

## 1. 快速启动

### 环境要求

| 组件 | 版本 | 说明 |
|---|---|---|
| JDK | 8+（已在 1.8.0_181 验证） | Spring Boot 2.7 兼容 JDK 8~17 |
| Maven | 3.6+ | 默认使用本机 Maven 仓库；国内网络可自行配置阿里云镜像 |
| Node.js | 18+（已在 22 验证） | 仅构建前端需要 |

### 仅运行（使用已打包 jar，无需 Maven / Node）

环境只要求 **Java 8+**。解压后双击项目根目录的 `start.bat`，等待日志出现
`Started CampusMutualApplication`，再打开 `http://127.0.0.1:8000/`。
首次启动会在项目根 `data/` 下自动创建 SQLite 数据库并写入演示数据，无需手动初始化。

### 一键构建

```powershell
cd frontend
npm install
npm run build          # 产物输出到 server/src/main/resources/static

cd ..\server
mvn -DskipTests package
java -jar target\campus-mutual-aid.jar
```

也可以直接双击项目根目录的 `build.bat` 构建、`start.bat` 启动（启动窗口需保持打开）。

启动后：

| 入口 | 地址 | 演示账号 |
|---|---|---|
| 三端入口 | http://127.0.0.1:8000/ | —（选端后进各自登录页） |
| 学生端 | http://127.0.0.1:8000/app/ | `stu01 / 123456`、`stu02 / 123456`（仅 student） |
| 适老端 | http://127.0.0.1:8000/elder/ | `elder01 / 123456`（仅 senior） |
| 管理端 | http://127.0.0.1:8000/admin/ | `admin / admin123`（仅 admin） |
| 健康检查 | http://127.0.0.1:8000/api/health | 含数据库、AI、前端 bundle 版本 |
| AI 配置与测试 | 管理端「AI 与匹配配置」 | 需管理员 |

> 三端登录态**相互独立**（`aic_token_app` / `aic_token_elder` / `aic_token_admin`）：
> 同一浏览器可以同时登录学生、退休教职工、管理员三个账号，互不顶替。
> 用管理员账号打开 `/app/` 不会再进入学生广场，而是停在学生端登录页。

> 前端重新构建后，如浏览器仍显示旧页面，按 `Ctrl + F5` 强刷。
> 入口 HTML 已配置 `Cache-Control: no-store`，正常情况下不会再复用旧路由代码。

> 如果 `JAVA_HOME` 未指向 JDK，先指向已安装的 JDK 8+ 目录（不是 JRE），例如：
> `$env:JAVA_HOME="C:\Program Files\Java\jdk1.8.0_181"`。

### 开发模式（前后端分离）

```powershell
# 终端 1：后端 8000
cd server
mvn spring-boot:run

# 终端 2：前端 5173（/api 代理到 8000）
cd frontend
npm run dev
```

---

## 2. AI 配置（重点）

配置读取优先级：**管理端保存的数据库配置 > `.env` / 系统环境变量 > 代码默认值**。

- `.env`（项目根，已被 gitignore）示例见 `.env.example`：
  `AIC_GLM_API_KEY`、`AIC_GLM_BASE_URL`、`AIC_GLM_MODEL`、`AIC_GLM_TIMEOUT`
- 管理端「AI 与匹配配置」可在线修改 Key / BaseURL / 模型 / 超时 / 重试 / 代理，**保存即生效，无需重启**；
  Key 仅返回脱敏值。
- **只有点击「测试连接」并返回 `ok=true` 才代表配置可用**。
  `/api/health/env-check` 仅表示"Key 字符串已加载"，不能证明上游可调用（旧版正是因此误判）。

真实连通性测试（管理员）：

```bash
curl -X POST http://127.0.0.1:8000/api/v1/system/ai-config/test \
  -H "Authorization: Bearer <ADMIN_TOKEN>" -H "Content-Type: application/json" -d '{}'
```

返回 `ok / http_status / latency_ms / model / error_code / diagnosis / suggestion`，
错误码覆盖 `NO_KEY / INVALID_API_KEY / MODEL_NOT_FOUND / RATE_LIMITED / INSUFFICIENT_QUOTA /
TIMEOUT / CONNECT_ERROR / DNS_ERROR / SSL_ERROR / UPSTREAM_ERROR`。

`/api/v1/ai/parse` 等 AI 接口的响应都带 `ai` 元信息：

```json
{"mode":"llm","model":"glm-4-flash","latency_ms":1192,"fallback_reason":null}
```

若降级为规则引擎，`mode=rule_fallback` 且 `fallback_reason` 给出原因；前端显示「规则降级」徽标，
不再出现"配了 Key 但静默不生效"的情况。

---

## 3. 验证

```powershell
# 后端集成测试（20 个用例：鉴权 / 状态机 / 并发接单 / L3 拦截 / 复核 / 积分与申诉 /
# 匹配 / 广场时间窗 / 超时收口 / CSV 导出 / 风险试跑 / AI 配置 / 规则 DSL）
cd server
mvn test
```

浏览器端到端脚本、验证截图与接口/架构文档属于本地验证资料，未纳入仓库，避免把测试产物和校园数据一起传上去。
`docs/` 下仍保留完整版文档，只在本地使用。

> 构建前确认 `JAVA_HOME` 指向 JDK 而非 JRE，并把 `%JAVA_HOME%\bin` 加入 `PATH`。
> jar 正在运行时打包会被文件锁挡住，先停掉 java 进程再 package。

---

## 4. 目录结构

```
ai_school-system/
├── server/                         # Java 后端（Spring Boot 2.7）
│   ├── src/main/java/com/jnu/campus/mutual/
│   │   ├── common/                 # JWT / 密码 / 鉴权拦截 / 统一异常 / 时间与 JSON 工具
│   │   ├── config/                 # 数据源 / Web / .env 加载 / 建表与种子
│   │   ├── domain/                 # 实体
│   │   ├── repository/             # JdbcTemplate DAO（筛选下推 SQL）
│   │   ├── service/                # 业务与 AI 编排
│   │   └── web/                    # REST Controller
│   ├── src/main/resources/
│   │   ├── schema.sql              # 建表（IF NOT EXISTS，兼容旧库）
│   │   ├── kb-docs.json            # RAG 校园知识库语料
│   │   ├── application.yml
│   │   └── static/                 # Vue 构建产物（npm run build 生成，不入库）
│   └── src/test/                   # JUnit 5 集成测试
├── frontend/                       # Vue 3 + Vite
│   ├── src/{api,store,router,layouts,views,components,styles}
│   └── vite.config.js              # 构建输出到 server static；dev 代理 /api
├── data/app.db                     # SQLite（运行时生成，含演示数据，不入库）
├── .env.example                    # 环境变量模板（真实 Key 放 .env，不入库）
├── build.bat / start.bat           # 一键构建 / 启动
├── .gitignore
└── README.md
```

端口：后端 **8000**（`SERVER_PORT` 可改），Vite 开发 **5173**。
所有依赖缓存、构建产物、日志均位于项目目录，避免占用 C 盘。

---

## 5. 技术栈

| 层 | 选型 |
|---|---|
| 后端 | Java 8、Spring Boot 2.7.18、Spring MVC、JdbcTemplate、SQLite（sqlite-jdbc） |
| 鉴权 | 手写 HS256 JWT + PBKDF2-HMAC-SHA256（与旧版格式一致） |
| 前端 | Vue 3、Vue Router 4、Vite 5，零 UI 框架（复用原「青砚」设计令牌） |
| AI | 智谱 GLM OpenAI 兼容端点，JDK HttpURLConnection 直连，失败可观测降级 |
| 测试 | JUnit 5 + Spring Boot Test；Playwright（独立目录） |

依赖仅包含 Web/Validation/JDBC/SQLite/Lombok 与 Vue/Router/Vite，未引入富文本、UI 组件库等无关依赖。

---

## 6. 本轮增量（2026-12）

后端补齐了「建议」里能落地的缺口，前端三端做了一轮视觉与交互收敛。

**后端**

- 并发接单：`UPDATE ... WHERE status='published'` 原子抢占，多人同点只有 1 人成功，其余 409；管理端/适老账号接单 403。
- 广场时间窗：`GET /orders?days=14`，学生端「近 14 天 / 更早」开关；`GET /orders/{id}/timeline` 返回状态时间线。
- 超时收口：`GET /admin/orders/stale-count` 预检条数 + `POST /admin/orders/close-stale` 批量取消，幂等、逐单审计。
- 信用申诉闭环：`appeal.window.days`（默认 7 天）、`appealable/appeal_deadline` 字段、管理端列表与处理（无申诉 400、重复处理 409）。
- 风险规则试跑：`POST /admin/risk-rules/preview`，只统计非终态工单，最多 200 条。
- 导出留痕：订单/审计 CSV 记录操作人，超 2000 条提示缩小范围（上限 5000），不再静默截断。
- 匹配权重调整必须填理由（≥2 字），审计记录 before/after/reason。
- 可插拔 ASR：默认 mock 演示，可切 OpenAI 兼容端点；失败自动回退手动输入，不阻断发布。

**前端**

- 统一线性图标组件 `AppIcon`，移除全部 emoji 图标；入口页改为品牌方章 + 编号入口 + 演示路径。
- 学生端：广场卡片风险色条、紧急度圆点、官方徽标内联标题；发布页示例句点击回填 + 流程提示；
  我的页申诉按钮按 `appealable` 显示（已过申诉期 / 处理中 / 已恢复 / 驳回）。
- 管理端：看板 KPI 与柱状图重做，表格时间紧凑格式化、操作改文字链接；收口弹窗先显示影响条数；
  权重页新增「调整依据（必填）」。
- 适老端：字母头像、三张横排大按钮、实心主行动、SOS 一键拨号、工单详情朗读与状态变化自动播报。

本轮把建议里能落地的部分补齐，并把三端界面收敛了一轮。接口明细、三端差异与评测口径保留在本地
`docs/`，为避免仓库臃肿没有上传。

---

## 7. 仓库与分发包说明

GitHub 仓库只保留可运行源码、构建脚本和本 README，不包含 `docs/`、验证截图、旧版归档和运行时数据。

对外分发的**完整可运行包**在仓库内容之外还包含：

- `server/target/campus-mutual-aid.jar`：已构建后端，含最新前端静态资源；
- `docs/`：接口文档、三端差异、评测口径、验证截图；
- `架构说明.md`、`开发项目计划.md`、`无法自动完成的事项说明.md`；
- `使用说明.md`：解压后的启动步骤、账号与常见问题。

以下内容不进入分发包：`legacy/`、`.e2e/`、`data/*.db`、`.env`、`logs/`、`node_modules/`、
`.m2repo/`、`演示视频/` 以及构建中间产物。首次启动会自动建库并写入演示数据，
真实 AI Key 请按 `.env.example` 在本地配置。
