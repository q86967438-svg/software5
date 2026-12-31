# B 模块 · 03-系统实现 目录索引

**项目 / 选题**：基于多源数据融合的社区智慧养老健康监测平台（选题 10）
**成员 / 模块**：B · 健康档案与监测（`health`，后端 `com.eldercare.health`，前端 `frontend/src/views/health`，API 前缀 `/api/health`，SQL 文件 `02_health.sql`）
**阶段**：03-系统实现（P3）
**实现核对基线**：`origin/develop` 提交 `14fdbb9`（`origin/develop` 短哈希，2026-12-30，已合并 PR #55 `[P3][B] 实现健康数据采集与异常预警功能` 及 A/C/D 的 P3 工作）；个人分支 `feature/b-health` 本地克隆 HEAD `74b2905`（短哈希，只读，未改动）
**文档版本 / 日期**：v0.2 / 2026-12-30（在 v0.1 基础上，结合 `origin/develop` 当前全仓内容与本地重写后的 `02-系统设计` 复核更新）
**目录状态**：修改前原 03 五个文件已先备份至 `software5/backups/docs_B_03_backup_20261230_163108/`（旧备份保留）。本轮**仅修改本地** `docs/B/03-系统实现/` 下 5 份文档，未改源码、SQL、配置、脚本、`docs/team`、01/02 与 `software5-repo`，未提交/推送 GitHub。**正式评审未开展、成员 B 人工复核未完成（保留【待本人复核后填写】）、前端构建与浏览器走查未开展、MySQL 8 实库与升级/演示脚本未验证、无独立静态检查报告。**

## 1 文件清单

| 文件 | 内容 | 状态 / 说明 |
|---|---|---|
| [`README.md`](./README.md) | 本目录索引、P3 交付对照、核心实现摘要、验证边界、阅读顺序与修改范围说明 | v0.2，当前文件 |
| [`系统实现说明书.md`](./系统实现说明书.md) | B 模块实际实现说明：28 个后端主代码文件与分层、6 张表实际 DDL/约束/种子及与设计 SQL 差异、枚举与 DTO、16 个 REST 端点逐项业务规则与错误消息、跨模块 `HealthQueryService` 接口、前端页面与路由、需求追踪、与当前 02 设计的 16 项差异（D-01～D-16）、已知限制与文件索引 | v0.2 按当前 develop 与 02 设计复核；差异待组内确认；未声称评审通过 |
| [`部署与运行说明.md`](./部署与运行说明.md) | 环境要求、配置文件说明、dev H2 快速启动、MySQL 8 初始化/升级/演示设备脚本步骤、管理员/档案初始化、设备上报接口示例、构建测试命令与报告位置、验证状态、已知实现边界、常见问题与安全清单 | v0.2；后端 H2 验证来自同日快照实际执行；前端/MySQL 8/升级与演示脚本未执行，已注明 |
| [`测试与验证记录.md`](./测试与验证记录.md) | `origin/develop` 临时快照上实际执行 `clean verify` 的命令、14 项测试通过结果、Surefire 分类统计、JaCoCo 全项目与 B 包覆盖率、B 核心服务覆盖率、方法级未覆盖缺口、已覆盖行为证据、未开展事项与复现步骤 | v0.2；数据仍来自同日 develop 快照实际运行产物，本轮只读核对未重跑 Maven；人工复核栏保留【待本人复核后填写】 |
| [`AI使用说明.md`](./AI使用说明.md) | AI 工具（QoderCN，界面未显示版本号）在 03 文档核对/整理/本地只读检查中的使用记录、未开展事项、自动只读检查记录、隐私合规、反思与提交前检查清单 | v0.2；记录 v0.1 及本轮实际辅助；未编造 P3 代码实现的 AI 使用历史；人工复核栏保留【待本人复核后填写】 |

> 本轮修改范围仅限上述 5 个文件；`docs/B/01-需求分析`、`docs/B/02-系统设计` 已在之前本地轮次重写，**本轮未改**；`docs/team`、其他模块文档与 `software5-repo` 工作树未改。

## 2 P3 计划交付物对照（诚实状态）

对照《项目开发计划书》第三阶段交付要求（可运行系统与源代码、单测覆盖率报告、静态检查报告、部署方案、AI 使用说明）：

| 计划交付物 | 当前实际状态 | 证据 / 说明 |
|---|---|---|
| 可运行系统与源代码 | B 模块后端、SQL、前端页面已合并到 `origin/develop`（PR #55 等）；同日临时快照上后端构建与测试通过 | 代码位置见 `系统实现说明书`；前端未在本轮构建/走查（环境无 Node/npm）；MySQL 8 与升级/演示脚本未联调；无设备前端模拟页 |
| 单元测试与覆盖率报告 | B 自有 2 个测试类（5 个用例）＋平台集成测试 1 个方法；临时快照实际运行 14 项全部通过；B 包行覆盖率 81.75%（全量套件驱动） | 真实数据见 [`测试与验证记录.md`](./测试与验证记录.md)；报告生成于临时快照 `target/site/jacoco/index.html`，**未提交仓库/未单独归档**，需成员 B 本机复跑确认课程归档方式 |
| 静态检查报告 | **未生成** | 仓库未配置 Checkstyle/SpotBugs/ESLint 等独立静态检查；按团队约定应做但当前尚未执行，本轮未伪造报告；只做了后端编译/测试与文档只读自检 |
| 部署方案 | 已编写并更新 [`部署与运行说明.md`](./部署与运行说明.md) | 覆盖配置说明、dev/H2 启动、MySQL 8 `init.sql`/`upgrade-round2.sql`/`upgrade-round3.sql`/`demo-device.sql`、设备上报准备、构建测试与报告位置、已知边界与排查清单；MySQL/前端步骤标注未实测 |
| AI 使用说明 | 已编写并更新 [`AI使用说明.md`](./AI使用说明.md) | 记录 QoderCN 辅助事实核对、测试执行、本轮全仓复核与文档更新；人工复核栏保留【待本人复核后填写】；未编造此前代码实现的 AI 记录 |
| 第三阶段报告/团队公共材料 | 本目录不生成/不修改团队公共文档 | 团队报告与 `docs/team` 归属组内公共成果；本轮未改动 |

## 3 核心实现摘要

- **后端规模**：`backend/src/main/java/com/eldercare/health/` 共 28 个主代码文件——`controller` 6 个、`service` 5 个（4 个实现类 + 跨模块接口 `HealthQueryService`）、`mapper` 5 个、`entity` 5 个、`enums` 4 个、`dto` 1 个（`HealthDtos`）、`api` 1 个（`HealthApi`）、`package-info.java` 1 个。B 测试源码 2 个测试类。
- **REST 接口**：`/api/health` 下共 16 个端点（档案 2、家属绑定老人列表 1、记录 3、阈值 3、设备上报 1、预警 5、医生工作台 1）。成功统一 `ApiResponse.ok(data)`（`code=0`）；业务异常 400/401/403/404/409；分页静默归一化（默认 10、上限 100）；业务时间 `Asia/Shanghai`；数据权限通过 A 的 `AccessService`、`@RequireRole` 拦截器共同保证，管理员访问老人数据被拒（403）。
- **数据模型**：实际 `backend/src/main/resources/db/02_health.sql` 为 6 表（`health_indicator`、`health_profile`、`health_device`、`health_record`、`health_threshold`、`health_alert`），含指标字典 5 行种子与 `elderly_id=0` 默认阈值 6 行种子（血压 90/140、60/90；血糖 3.9～6.1；心率 60～100；体重 30～150；血氧 95～100）。实际异常详情字段为额外增加的 `abnormal_details VARCHAR(255)`；当前重写后的 02 设计仅保存 `abnormal_components`，不含该列（D-04）；`health_indicator` 当前无实体/Mapper 读取，业务规则在 `IndicatorType` 枚举中（D-02）。实际 SQL 有 4 条物理外键、`idx_health_record_time`，缺少设计 SQL 中若干 CHECK 约束（D-15）。
- **关键业务**：录入/设备上报时按生效阈值判定异常（等于边界正常，任一分量越界整条异常），异常记录与 `PENDING` 预警同事务写入；`abnormal_details` 保存当时方向和阈值文本，修改阈值不重算历史。预警状态机 `PENDING → VIEWED → HANDLED/IGNORED`，处理/忽略要求 `VIEWED` 且用条件更新防并发；阈值个性化保存返回全部生效阈值并支持恢复默认（均返回 `List<ThresholdVO>`）；设备上报用请求体 `deviceId`+`deviceToken`（非 Header，D-03）与设备行锁+先查重+唯一键兜底，串行重复返回 `duplicate=true`，首次上报要求档案已存在否则 404；测量时间允许未来 5 分钟宽限（D-16）。
- **前端**：`frontend/src/views/health/` 有 5 个可用页面（`DoctorWorkbench.vue`、`HealthAlerts.vue`、`HealthProfile.vue`、`HealthRecords.vue`、`HealthThresholds.vue`）和 1 个未被路由引用的占位 `index.vue`；实际路由为 6 条，页面通过共享组件 `ElderPicker` 选老人并读取 `route.query.elderlyId`；当前 02 设计 P-B01～P-B10 中多个页面/路由（含两个设备模拟测试页）未实现，无独立 `api/health.js`；档案手机号原样显示未掩码；前端代码本轮只读核对，未运行。`style.css` 有 `:root.senior` 大字规则与响应式断点，但仍有固定 12px 样式与 `size="small"` 控件，未做浏览器走查/适老化验收。
- **跨模块**：B 通过 `HealthQueryService`（`HealthApi` 的 `RecordFilter`、`RecordDTO`、`ThresholdRule` 等）供 D 的 `AnalysisQueryService` 只读查询记录和生效阈值；这些内部查询方法内部**不**再次调用 `AccessService`，权限由调用方 D 负责；A 的 `AccessService` 已提供 `listElderlyIdsOfFamily` 供 B 的家属列表接口使用。B 还依赖 A 的 `CurrentUserContext`、`TokenService.sha256`、`Validation`，不直接访问 A 的表。
- **实现与设计差异**：控制器/服务拆分、`health_indicator` 未接入 Java、设备凭证位置与普通 `String.equals`、额外 `abnormal_details`、默认阈值数值、记录/阈值 API 契约、档案手机号未掩码/校验与并发边界、阈值无档案检查/无行锁、设备并发未捕获重查、`HealthQueryService` 权限、前端路由缺口、预警交互/工作台字段与文案、档案初始化、DDL 约束差异、测量时间 +5 分钟宽限，共 **16 项**（D-01～D-16）详见 [`系统实现说明书.md`](./系统实现说明书.md) 第 8 章；本轮未改 02 设计稿与团队文档，需组内确认同步。

## 4 验证与未验证摘要

| 项目 | 状态 | 关键事实 |
|---|---|---|
| 后端 `clean verify`（H2，develop `14fdbb9` 临时快照） | **已实际执行（同日快照）** | BUILD SUCCESS，耗时 57.993 s，完成于 2026-12-30T15:16:26+08:00；14 项测试全部通过（Failures 0, Errors 0, Skipped 0）；本轮文档复核未重跑 Maven |
| B 包 JaCoCo 覆盖率 | **已实际测得（同日快照）** | 全量套件驱动：`com.eldercare.health.*` 共 41 个 JaCoCo 统计类，行覆盖 645/789 = 81.75%，分支 254/446 = 56.95%，方法 214/232 = 92.24%，指令 3641/4446 = 81.89%；核心服务行覆盖 73.68%～89.25%；缺口见测试记录 |
| 本轮文档只读自检 | **已执行** | 核对 5 份 Markdown 表格列数、相对链接目标、JSON 示例、旧口径清除、隐私与令牌明文检查；仅代表格式/口径检查，不代表功能或评审通过 |
| 前端 `npm test` / `npm run build` / 浏览器走查 | **未执行** | 当前环境无 Node/npm；未生成前端构建/走查/截图证据，不声称通过 |
| MySQL 8 初始化、升级脚本、演示设备脚本与联调 | **未执行** | 仅 H2 MODE=MySQL；`database/init.sql`、`upgrade-round2.sql`、`upgrade-round3.sql`、`demo-device.sql` 未在 MySQL 8 实跑 |
| 并发/性能/安全专项、设备 curl 单独实测、四方向临时专项 | **未执行/未纳入** | 无并发/压测/安全测试记录；设备串行路径由集成测试覆盖，并发冲突未测；四方向临时实测资料不在 develop 仓库树中，不作为 03 证据 |
| 独立静态检查报告 | **未生成** | 仓库未配置静态检查插件/脚本，按团队约定应做但尚未执行 |
| 正式评审、成员 B 人工复核、GitHub 提交/PR | **未开展** | 不编造评审、走查、复核或提交链接；人工复核栏保留【待本人复核后填写】 |

## 5 建议阅读顺序

1. 先读本页第 1、2、4 节，明确交付物清单、实际完成边界与未开展项；
2. 读 [`系统实现说明书.md`](./系统实现说明书.md) 第 1～2 章掌握基线与分层，第 3～5 章核对数据表、枚举/DTO/跨模块接口与 16 个端点的实际业务规则和错误响应；
3. 读 [`系统实现说明书.md`](./系统实现说明书.md) 第 6～8 章核对前端页面、需求追踪及与当前 02 设计的 D-01～D-16 差异；再按第 9 章了解限制与后续事项；
4. 按 [`部署与运行说明.md`](./部署与运行说明.md) 在本机复现后端启动与验证，关注第 8 节已执行/未执行边界与已知实现边界；
5. 读 [`测试与验证记录.md`](./测试与验证记录.md) 核对真实测试数、覆盖率、断言证据与未测缺口，并按复现步骤重跑；
6. 最后读 [`AI使用说明.md`](./AI使用说明.md) 了解 AI 辅助范围、自动只读检查结果与待本人复核清单。

## 6 修改范围与边界声明

1. **本轮仅修改** `docs/B/03-系统实现/` 下 5 个 Markdown 文件；修改前原 03 五个文件已完整备份至 `software5/backups/docs_B_03_backup_20261230_163108/`，旧备份保留。`docs/B/01-需求分析` 与 `docs/B/02-系统设计` 已在之前的本地轮次重写，本轮未改；`docs/team`、`docs/A`、`docs/C`、`docs/D` 未修改。
2. **未修改仓库工作树** `software5-repo`（分支 `feature/b-health`，HEAD `74b2905`，工作区保持干净）；验证只在临时只读快照进行，未向仓库写入测试产物；未删除任何备份、临时目录或已有文件；未安装软件、未改系统环境/Git 配置。
3. **未执行** `git commit`、`git push`、PR、Issue 或任何 GitHub 写入操作；本地文档修改尚未进入 GitHub，后续需由成员 B 本人明确操作后再同步。
4. **隐私与真实数据**：本目录所有示例仅使用虚构编号/占位符（如虚构老人编号 `1001`、演示设备 `demo-band-01`、本地演示令牌占位 `<本地演示设备令牌占位>`），未抄录 `database/demo-device.sql` 中的虚构演示令牌明文，未写入真实姓名、学号、手机号、真实健康数据、真实账号密码或真实设备令牌；未写入本机绝对路径或系统用户名；成员仅以字母 B 标识。
5. **诚实边界**：未编造访谈、问卷、走查、正式评审、会议、并发/性能测试、静态检查、覆盖率或提交记录；AI 自动检查不代表人工复核，人工复核栏保留【待本人复核后填写】。

## 7 相关文档

- 上一阶段材料：[`../02-系统设计/README.md`](../02-系统设计/README.md) ｜ [`../02-系统设计/系统设计说明书.md`](../02-系统设计/系统设计说明书.md) ｜ [`../02-系统设计/AI使用说明.md`](../02-系统设计/AI使用说明.md) ｜ [`../02-系统设计/sql/02_health.sql`](../02-系统设计/sql/02_health.sql)
- 需求阶段材料：[`../01-需求分析/需求分析.md`](../01-需求分析/需求分析.md) ｜ [`../01-需求分析/界面原型/界面原型说明.md`](../01-需求分析/界面原型/界面原型说明.md)
- 代码与脚本（仓库 `origin/develop` 路径，不在本地 docs 目录内）：`backend/src/main/java/com/eldercare/health/`、`backend/src/main/resources/db/02_health.sql`、`backend/src/main/resources/application*.yml`、`frontend/src/views/health/`、`backend/src/test/java/com/eldercare/health/`、`backend/src/test/java/com/eldercare/PlatformIntegrationTest.java`、`database/init.sql`、`database/upgrade-round2.sql`、`database/upgrade-round3.sql`、`database/demo-device.sql`、仓库根 `README.md`
