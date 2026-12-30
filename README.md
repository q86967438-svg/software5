# software5 · 社区智慧养老健康监测平台

第 5 组，选题 10。前端使用 Vue 3、Element Plus、Vue Router 和 ECharts，后端使用 Spring Boot 3 和 MyBatis-Plus。支持 H2 本机联调和 MySQL 8，使用 JaCoCo 统计测试覆盖率。请仅在本机使用虚构数据。

## 第三阶段工程目录与协作

| 目录 | 用途 |
| --- | --- |
| `backend/src/main/java/com/eldercare/` | 四个业务模块和公共包 `common` |
| `backend/src/main/resources/db/` | 按模块编号组织的建表脚本 |
| `backend/src/test/java/com/eldercare/` | 模块单元测试和跨模块集成测试 |
| `frontend/src/views/` | 按业务模块组织的页面 |
| `database/` | 数据库初始化与升级脚本 |
| `docs/` | 个人实现材料放在各自的 `03-系统实现/` 目录，团队材料放在 `docs/team/` |

按下表在各自的固定分支开发。修改公共配置或跨模块接口前，先在 Issue 中约定负责人和验证范围。提交前检查暂存区，排除本机凭据、上传文件、构建产物和原始压测日志。

按[协作规范](CONTRIBUTING.md)向 `develop` 发起 PR，标题使用 `[P3][成员] 工作内容`。在 [PR 模板](.github/pull_request_template.md)中填写实际改动、验证结果和关联 Issue，注明 AI 辅助范围。

## 第一次启动

安装 Git、JDK 17 或 21、Node.js 22.12+ 或 24。Windows 建议设置 JAVA_HOME 指向 JDK 根目录。首次构建需要联网，Windows 脚本优先使用本机 Maven，否则下载并校验 Maven 3.9.11。macOS 和 Linux 请安装 Maven 3.9，在 backend 下用 mvn 替代 mvnw.cmd。

接受仓库邀请后，在终端运行以下命令。将最后一行换成自己对应的分支。

```bash
git clone -b develop https://github.com/q86967438-svg/software5.git
cd software5
git switch --track origin/feature/a-user
```

| 成员 | 分支 | 模块目录 | API 前缀 | SQL 文件 | 审查人 |
| --- | --- | --- | --- | --- | --- |
| A | feature/a-user | user | /api/user | 01_user.sql | D |
| B | feature/b-health | health | /api/health | 02_health.sql | A |
| C | feature/c-message | message | /api/message | 03_message.sql | B |
| D | feature/d-analysis | analysis | /api/analysis | 04_analysis.sql | C |

在项目根目录打开两个 PowerShell 终端，分别启动后端和前端。

```powershell
.\backend\mvnw.cmd spring-boot:run
```

```powershell
npm.cmd --prefix frontend ci
npm.cmd --prefix frontend run dev
```

打开 [开发工作台](http://127.0.0.1:5173)，确认显示“后端与数据库已连接”。也可以直接访问 [连通性接口](http://127.0.0.1:8095/api/system/status)。重启时无需重复安装依赖，锁文件有变化时再运行 ci。两个终端分别按 Ctrl+C 停止。

## 模块约定

- 前端在 frontend/src/views/模块目录/index.vue 开始，按需新建子组件，调用 frontend/src/api/request.js。例如 `request('/system/status')` 会访问 /api/system/status 并返回 data。Element Plus 按需导入。
- 后端在 backend/src/main/java/com/eldercare/模块目录 下添加 Controller、Service、Mapper 等。Mapper 接口标注 @Mapper。成功返回 ApiResponse.ok(data)，错误同时使用对应 HTTP 状态码。测试放到 backend/src/test/java/com/eldercare 下对应子包。
- A 提供关系与访问校验，B 提供指标及异常标识，C 提供消息通道，D 实现趋势与报告并维护公共配置。接口字段、权限和样例先在 Issue 中约定。公共上传、权限和消息接口尚待实现。
- 每个人只改自己的模块、SQL 和 docs 下对应的材料。公共配置、依赖和跨模块改动先与其他人确认。禁止提交本地密码、个人隐私和真实健康数据。

## 数据库

默认 dev 使用 H2 内存库，重启清空。启动时按编号执行 backend/src/main/resources/db 的四份 SQL。目前只做连通性检查，暂无业务表。请按模块提交兼容 MySQL 和 H2 的建表语句，变更已有表时附升级步骤。

MySQL 8 联调时，在项目根目录打开 mysql 客户端，用有建库权限的本地账户执行 `SOURCE database/init.sql`。已有 eldercare 库时先确认是本项目的开发库。为应用准备只对该库有权限的账户，应用不会自动执行建表脚本。

在后端 PowerShell 终端内设置以下变量。自定义端口可将 3306 改为本机端口。重启终端可恢复默认配置。

```powershell
$env:SPRING_PROFILES_ACTIVE = 'mysql'
$env:DB_PORT = '3306'
$env:DB_USER = Read-Host 'MySQL 用户名'
$env:DB_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'MySQL 密码' -AsSecureString)).Password
.\backend\mvnw.cmd spring-boot:run
```

## 提交与合并

全组使用 [六个固定分支](CONTRIBUTING.md)。每人五个阶段都在自己的分支上工作，用目录和 PR 标题标记阶段。合并后保留个人分支，下次开始前先同步 develop。

在个人分支完成一项任务后，先检查改动、暂存相关文件并提交，再同步 develop。不要将个人分支直接合并到 main。

```bash
git status
git add -p
# 新文件使用 git add 文件路径 单独加入
git diff --cached
git commit -m "feat(user): 实现用户信息查询"
git fetch origin
git merge origin/develop
```

如有冲突，和对应模块负责人确认后解决，重新运行检查。以下命令从根目录执行。

```powershell
.\backend\mvnw.cmd clean verify
npm.cmd --prefix frontend run build
git push
```

覆盖率报告位于 backend/target/site/jacoco/index.html。课程要求核心模块行覆盖率至少 50%，需在完成业务后单独核验。通过 GitHub 发起 Pull Request，base 选择 develop，请表中的审查人评审。建议使用合并提交并保留个人分支。集成验证后再由 D 发起 develop 到 main 的发布请求。
