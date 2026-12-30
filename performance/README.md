# 第三阶段本机演示与复跑

## 现成演示

在本机独立工程 p3-review 下使用 PowerShell 执行以下命令。当前环境已有 Windows 版 MySQL 8.4.10、数据目录、JDK、Python 和前后端构建产物。

```powershell
python -X utf8 performance/start_demo.py
```

出现就绪提示后打开 [邻安演示](http://127.0.0.1:18096/)。按 Ctrl+C 停止。只做启停检查时追加 `--check`，会验证首页、医生登录和报告读取，并自动关闭。启动器使用当前工程的 frontend/dist 和 backend/target/eldercare-0.1.0.jar，不需要启动 Vite。若执行过 clean，先重新构建。启动器需要空闲的 13306 和 18096 端口，并临时映射一个空闲盘符以兼容 MySQL 的中文路径，结束时自动撤销。

本机上一级目录的演示账号说明仅用于当前这份虚构数据。lab-local.json 和 lab-maintenance.json 为本机专用配置，不属于仓库，请勿分享。仓库代码未内置管理员密码。若复制代码到其他设备，按下方步骤另建空库和虚构数据，不能仅复制仓库就直接运行本机启动器。

| 身份 | 用户名 | 演示动作 |
|---|---|---|
| 医生 | lab_doctor001 | 进入工作台，选演示老人 001，查询 2026-10-01 至 2026-12-29，查看报告 1 和草稿 2 |
| 老人 | lab_elder001 | 查看本人档案、健康记录、报告与沟通消息 |
| 已绑定家属 | lab_family001 或 lab_family201 | 查看收到的报告通知和报告 1 |
| 其他家属 | lab_family002 | 无权查看报告 1 |
| 管理员 | lab_admin001 | 查看账号、绑定及公告管理，不能读取老人健康明细 |

## 从空库复建

以下操作只针对独立本机 MySQL 8 开发实例。准备 Python 3.12、requests、PyMySQL 和 cryptography，后端使用 JDK 21 或 23，JMeter 5.6.3 请使用 JDK 21。在项目根目录运行 MySQL 客户端，创建专用空库并逐份导入。每一轮都使用新库，不清空现有库。示例以压测库为例，演示库名使用 eldercare_lab_demo，集成测试库名使用 eldercare_lab_it 后接可选数字。

```sql
CREATE DATABASE eldercare_lab_perf3 CHARACTER SET utf8mb4;
USE eldercare_lab_perf3;
SOURCE backend/src/main/resources/db/01_user.sql
SOURCE backend/src/main/resources/db/02_health.sql
SOURCE backend/src/main/resources/db/03_message.sql
SOURCE backend/src/main/resources/db/04_analysis.sql
```

旧库先备份并在客户端选定正确数据库。第一轮旧库先执行 database/upgrade-round2.sql，第二轮库执行 [database/upgrade-round3.sql](../database/upgrade-round3.sql)。第三轮迁移增补报告表、扩容统计快照列、检查并补建时间索引。新空库直接导入以上四份即可。

给演示或压测账号仅授予专用库所需的 DML 权限。将 DB_USER、DB_PASSWORD、DEMO_PASSWORD 通过本机环境变量设置，演示口令使用单独的虚构密码，至少 8 位。使用同样环境分别启动后端和测试端，以下示例端口可调整。

```powershell
$env:DB_HOST = '127.0.0.1'
$env:DB_PORT = '13306'
$env:DB_NAME = 'eldercare_lab_perf3'
$env:SPRING_PROFILES_ACTIVE = 'mysql'
$env:SERVER_PORT = '18095'
python -X utf8 performance/seed.py
java -Xms256m -Xmx1536m -jar backend/target/eldercare-0.1.0.jar
```

seed.py 仅接受名称以 eldercare_lab_ 开头的本机空业务库，在运行日向前生成 300 天资料，按老人分批提交。异常中断后请换新库。演示库再执行 `python -X utf8 performance/demo.py` 创建报告、推送和对话。压测库不要执行这一步。两种脚本均需 Python 环境可导入上述依赖。本机依赖另放在工程上一级的 p3-libs，可将该目录加入 PYTHONPATH。

## 执行压测与验收

在第二个终端中确认后端与脚本使用同一压测库和端口，Java 指向 JDK 21。设置 JMETER_HOME 为 Apache JMeter 安装根目录。LAB_RESULTS 指向专用输出目录，默认使用工程内忽略的 .runtime/results。示例的 run01 是唯一标签。

```powershell
python -X utf8 performance/bench.py run01 P04 P05 P07 P02 P01 P03
```

脚本按顺序执行，输出标签、编号、并发数、样本数、平均毫秒、P90 毫秒、TPS、异常数、状态码分布、数据库核验值及判定。JTL 保存原始时长、状态码和校验标签。P03 只有一次 200 且其余 409，版本恰好为 1 时才通过。P02 标签含测量时隙与返回 ID，必须与数据库匹配。P02 拒绝复用已有测试时隙，完整复跑应使用新的压测库。不要在个人库或演示库运行压测。

在独立的集成测试空库中导入四份建表脚本后，设置 LAB_TEST_SCHEMA 为该库名称，提供 DB_USER、DB_PASSWORD、DB_PORT，账号只对该测试库具备创建测试用约束等必要权限。在 backend 中运行 `mvn -Dtest=PlatformIntegrationTest test`。运行后清除 LAB_TEST_SCHEMA，再执行 `mvn clean verify` 进行默认 H2 回归。不要以演示库运行该测试。

[第三阶段联调与并发测试报告](../docs/team/第三阶段MySQL联调与并发测试报告.md) · [30 组实测 CSV](results.csv)
