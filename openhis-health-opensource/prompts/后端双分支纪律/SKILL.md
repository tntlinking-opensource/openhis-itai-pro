---
name: zxplat-backend-dual-branch
description: >-
  zxplat 后端双产品线分支纪律：院点只改对应分支且禁止同步；产品改动交付前必须询问对侧。
  人说了需求或 Bug 以人说的为准；人没说由 AI 判断。需求建议不同步，Bug 建议同步。改 Java、院点 project-H*、Flyway、
  main/legacy-hq-gj、红旗/国基/博德、产品同步时必读。
  触发：@后端双分支纪律、main/legacy-hq-gj、国基/红旗/博德院点、分支同步、院点互串。
---

# 后端 main / legacy 分支纪律

与前端 `zxplat-ui` 同名分支 **一一对应**：`main` ↔ `main`，`legacy-hq-gj` ↔ `legacy-hq-gj`。

## 硬规则（用户原意）

1. **我说是某院点的需求** → 只在**对应分支**上增加/修改。院点代码**禁止**同步到对侧，不必问。
2. **产品改动（需求或 Bug）都要问。** 先只改当前分支。交付前**必须询问**要不要同步到对侧，免得忘了还有一条分支。未得到「要 / 同步 / 是」之前禁止改对侧。
3. **人说了是需求还是 Bug，以人说的为准。人没说，由 AI 判断**，不要反过来问人。需求：**建议不同步**。Bug：**建议同步**。问人的只有「要不要同步」，问法里带上判断和建议。
4. **必须保证院点代码两边不互串**。

当前在 `main`，对侧是 `legacy-hq-gj`（国基/红旗）。当前在 `legacy-hq-gj`，对侧是 `main`。

改任何后端相关代码前：先看人有没有说是需求还是 Bug（以人说的为准；没说则 AI 判断），再看当前分支，然后动刀；禁止默认双改，也禁止不问对侧就结束。禁止把「这是需求还是 Bug」抛回去问人。

## 同步策略（定死）

| 变更 | 同步 |
|------|------|
| **院点定制** | **禁止同步**。红旗/国基只留 `legacy-hq-gj`；博德只留 `main`。不必问。 |
| **产品需求** | **必须问，建议不同步**。例如：「这是需求，建议先不同步到 `main`。要同步吗？」**是** → 再改已有对侧根；**否 / 未答** → 停在本分支。 |
| **产品 Bug** | **必须问，建议同步**。例如：「这是 Bug，建议同步到 `legacy-hq-gj`（国基/红旗）。要同步吗？」**是** → 再对已有对侧根做 cherry-pick / 等价补丁；**否 / 未答** → 停在本分支。 |

- 红旗/国基**院点定制**（`zxplat-projects/project-H2201*`、`docs/projects/project-H2201*`）**禁止**同步到 `main`。
- 博德院点定制只在 `main`，禁止同步到 `legacy-hq-gj`。
- 用户本轮已经点名「只要国基/红旗、不同步 main」或「只要 main、不同步 legacy」→ 遵从，不再问。

## 工作区落点（禁止另建第三份）

各人本地目录名/盘符**不同**，Skill **禁止**写死本机路径。以**当前 Cursor 工作区已挂载的后端根（zxplat）**为准：

1. 对每个工作区后端根跑 `git branch --show-current`，认出谁是 `main`、谁是 `legacy-hq-gj`。
2. 未获同步同意时：只在**当前分支对应的已存在根**里改。仅当用户同意同步时，才对另一边已有根做 cherry-pick / 等价外科补丁。
3. **禁止**为同步再建 `git worktree add`、`*-wt`、临时克隆或工作区外第三份后端目录，再声称「已同步」。
4. checkout / worktree 挂接异常 → **修现有根的挂接**或请用户处理；勿自行新建文件夹。

## 分支与院点对照

| 分支 | 承载院点 | 院点代码 | 同伴文档 |
|------|----------|----------|----------|
| `legacy-hq-gj` | 红旗 `H22010402403`、国基 `H22010202493` | `zxplat-projects/project-H22010402403`、`zxplat-projects/project-H22010202493` | `docs/projects/project-H2201*` |
| `main` | 博德 `H15050200021`（及后续新院点默认落 main） | `zxplat-projects/project-H15050200021` | `docs/projects/project-H15050200021` |

- 无「东北师大」院点；禁止再引入 `H22010200596`。
- 两分支都是**产品线不同版本**，不是「main=产品 / legacy=院点」。
- 前端仓同名分支须与后端同院点需求对齐联调；禁止后端在 `main` 做国基/红旗院点改、前端却只在 `legacy-hq-gj` 验收这类错位。

## 产品 vs 院点（落点）

| 类型 | 落点 | 例 |
|------|------|----|
| **产品** | `zxplat-application` / `zxplat-core` / `zxplat-plugin/*` 默认行为与 SPI；区域医保插件（如 `chs-jilin`、`chs-tongliao`） | 出院门禁产品默认硬拦；院点用 Policy Bean 放开 |
| **院点** | 仅 `zxplat-projects/project-H*/`（含 Flyway、`application.yml`、院点 Aspect/Policy/常量）及 `docs/projects/project-H*/` | 国基 `H22010202493PendingDispenseClinicalBindingPolicy` |

禁止把院点特殊业务写进 `zxplat-application` / `zxplat-domain` 用定点码 / `isXxxHospital` 硬分支；应进对应 `zxplat-projects/project-H*`。

## 树干净性（分支体检）

| 分支 | **禁止存在** | **应存在** |
|------|--------------|------------|
| `main` | `zxplat-projects/project-H2201*`、`docs/projects/project-H2201*` | `zxplat-projects/project-H15050200021`（及后续新院点） |
| `legacy-hq-gj` | `zxplat-projects/project-H150502*`、`docs/projects/project-H150502*` | `zxplat-projects/project-H22010202493`、`project-H22010402403` |

`zxplat-projects/pom.xml` 的 `<modules>` **只挂本分支院点** + `project-openhis`（若保留）。改院点模块列表后须与磁盘目录一致。

**允许两边都有（不算互串）**：

- 产品层注释/文档里出现「国基 / 红旗 / 博德」作为行为说明或历史样例（无定点码硬分支、无对侧 `project-H*` 目录）。
- 区域插件本体（`zxplat-module-chs-jilin`、`chs-tongliao` 等）及模块级文档。
- 运维/查库 Skill 中的院点库地址表（连库用，不是院点业务代码）。

## 开工判定

```
用户是否点名院点（红旗/国基/博德/定点码/「××医院」）？
  ├─ 是 → 院点：checkout 对应分支，只改该院点 zxplat-projects/project-H*（及 docs/projects 同伴）；禁止同步对侧，不必问
  └─ 否 → 产品：人说了需求或 Bug 以人说的为准，没说则 AI 判断；先只改当前分支，交付前必须问对侧
            ├─ 需求 → 建议不同步。未得到肯定答复 → 停
            └─ Bug → 建议同步。未得到肯定答复 → 停
```

含糊是院点还是产品：先问一句。没答之前**只改当前分支**。已点名院点则直接单分支。

人说了需求或 Bug 就按人说的；人没说才由 AI 判断，不要问人是哪一种。询问示例：「这是需求，建议先不同步到 `main`。要同步吗？」「这是 Bug，建议同步到 `legacy-hq-gj`（国基/红旗）。要同步吗？」未得到「要 / 同步 / 是」之前，禁止改对侧。

## 互串禁令

- **`main` 禁止**：红旗/国基 `zxplat-projects/project-H2201*`、`docs/projects/project-H2201*`、按红旗/国基定点码的应用/领域硬分支。
- **`legacy-hq-gj` 禁止**：博德 `zxplat-projects/project-H150502*`、`docs/projects/project-H150502*`、博德业务硬编码。
- **例外（允许两边都有）**：见上文「树干净性」允许项；`project-openhis` 可两边保留。

## 跨分支同步操作（仅用户同意或明示之后）

1. 在当前工作区里的当前分支根改完并自测要点。
2. 仅当策略允许时，同步到工作区里**已有**的对侧根：cherry-pick 或手工等价补丁；**禁止**新建第三目录。
3. 冲突时**保留各自分支院点目录**（勿用对侧 `project-H*` 整树覆盖）。
4. 两边抽查：对侧院点目录不得渗入；`zxplat-projects/pom.xml` 模块列表与磁盘一致。

## 交付自检

- [ ] 需求或 Bug：人说了以人说的为准；人没说才由 AI 判断。没有拿去问人是哪一种。当前分支已确认是 `main` 还是 `legacy-hq-gj`
- [ ] 院点：只在正确分支；对侧无该院点 `zxplat-projects` / `docs/projects` 目录
- [ ] `zxplat-projects/pom.xml` 未挂对侧院点 module
- [ ] 产品需求：已询问且建议不同步；未同意则只改本分支
- [ ] 产品 Bug：已询问且建议同步；未同意则只改本分支
- [ ] **未**新建第三后端目录 / 工作区外「假同步」
- [ ] 未把院点逻辑塞进 application/domain 定点码硬分支
- [ ] 前后端院点分支已对齐（国基/红旗 ↔ `legacy-hq-gj`，博德 ↔ `main`）
