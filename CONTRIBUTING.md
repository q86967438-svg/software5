# 第 5 组 GitHub 分支与提交规范

全组固定使用六个分支。**成员看分支，阶段看目录和 PR，具体工作看 Issue 与提交记录。** 从第一阶段起，新规则取代按任务建分支、合并后删除个人分支的旧规则。

## 1. 固定分支

个人分支按 `feature/成员-模块` 命名。成员用小写字母，模块用英文小写，名称固定，不加阶段、日期或任务名。

| 分支 | 用途 | 提交范围 | 建议审查人 |
| --- | --- | --- | --- |
| `main` | 稳定交付 | 接收通过集成验证的 develop | 全组复核 |
| `develop` | 集成与联调 | 接收四个成员分支的 PR | 至少一名其他组员 |
| `feature/a-user` | A 用户与权限 | user、docs/A | D |
| `feature/b-health` | B 健康档案与监测 | health、docs/B | A |
| `feature/c-message` | C 资讯与沟通 | message、docs/C | B |
| `feature/d-analysis` | D 趋势分析与报告 | analysis、docs/D、公共工程 | C |

每名成员在自己的固定分支完成全部五个阶段。文档、功能、修复、测试均复用该分支。不要直接向 main 或 develop 推送个人工作。合并后保留四条个人分支，不点击 Delete branch。

## 2. 阶段与目录

| 阶段 | D 的文档目录 | PR 标题示例 |
| --- | --- | --- |
| P1 项目策划与需求分析 | `docs/D/01-需求分析/` | [P1][D] 健康数据分析与报告需求分析 |
| P2 系统设计 | `docs/D/02-系统设计/` | [P2][D] 设计健康报告模型与系统架构 |
| P3 系统实现 | `docs/D/03-系统实现/` | [P3][D] 实现健康趋势统计 |
| P4 系统测试与优化 | `docs/D/04-系统测试/` | [P4][D] 验证报告推送并发一致性 |
| P5 成果展示与答辩 | `docs/D/05-成果答辩/` | [P5][D] 整理趋势分析答辩材料 |

其他成员替换成员字母和任务描述。源代码仍放在前后端各自的业务模块中。公共配置及跨模块接口改动先在 Issue 中约定负责人。

## 3. 提交与留痕

提交标题用 `类型(模块): 中文动词短语`。冒号后一个空格，描述不超过 20 字，不加句号。每次只提交一件实际完成的事。

- 类型为 `docs` 文档与图、`feat` 功能、`fix` 修复、`test` 测试、`chore` 工程配置。分支前缀固定为 `feature/`，提交类型按实际工作选择。
- 模块为 `user`、`health`、`message`、`analysis` 或 `common`。
- 使用 AI 时在说明正文首行写明辅助内容。用实际 Issue 编号关联任务，不虚构评审、测试或贡献记录。

```text
docs(analysis): 补充报告推送用例

AI辅助：整理备选流程，人工核验情况见阶段记录
Refs #1
```

## 4. 同步、评审与合并

首次克隆可用 `git clone -b feature/d-analysis https://github.com/q86967438-svg/software5.git`。已有仓库的成员先保存当前工作，确认工作区干净后，在自己的个人分支同步。以下以 D 为例。

```bash
git fetch origin
git switch feature/d-analysis
git merge --ff-only origin/feature/d-analysis
git merge origin/develop
```

若无法快进，先核对双方提交并处理分歧。不要强推或覆盖他人的提交。完成任务后只暂存相关文件，检查 `git diff --cached`，提交后执行 `git push`。

1. 一个独立成果对应一个 Issue，可有多次提交。个人分支向 develop 发起 PR，标题用 `[阶段][成员] 任务内容`，关联 Issue、列明验证结果、AI 使用及待确认项。
2. 同一成员分支到 develop 同时只保留一个开放 PR。后续推送会进入该 PR，评审期间只提交本轮修订，下一项独立工作等本轮合并后再推送。
3. 至少一名其他组员批准后，使用 **Create a merge commit** 保留提交哈希。不要使用 Squash 或 Rebase 合并。合并后保留个人分支，把 PR 链接回填至 Issue，核对验收条件后关闭任务。
4. 下一轮开始前重复同步步骤。集成验证通过后，由 D 从 develop 向 main 发起发布 PR。
