# canvas-editor 补丁清单（权威登记）

> **唯一入口**：`apps/web-ele/vite.canvas-editor-patch.ts`（Vite `pre` transform，改 `@hufe921/canvas-editor` 压缩产物）。  
> **改补丁前必读**：本清单 + `.cursor/skills/emr-canvas-editor-patch/SKILL.md` + `.cursor/rules/emr-canvas-patch-gate.mdc`。  
> 库版本锁定：`@hufe921/canvas-editor@1.2.0`（needle 按此压缩变量；升版本须全量重验）。

---

## 0. 分层：什么算「补丁」、什么不算

| 层 | 落点 | 允许做什么 |
|----|------|------------|
| **A. 库源码字符串补丁** | `vite.canvas-editor-patch.ts` | 仅库无配置/无 API 时改压缩代码；每族一个入口函数 |
| **B. 业务包装** | `src/emr-canvas/**`（Vue/utils） | 命令编排、右键菜单、粘贴 override、样式 CSS |
| **C. 官方配置** | `Editor` options / `override` / `eventBus` | **优先**；能配置就禁止写 A 层 |

**禁止**：同一问题先写 CSS/DOM 事后关掉 → 再 capture 监听 → 再 rAF → 再补 A 层（叠补丁且常不生效）。

---

## 0.5 人话版：每段补丁在解决什么问题

不管技术细节，先看「医生/模板编辑时哪里不对 → 我们补了什么」。

| 族 | 不补会怎样 | 补了之后 |
|----|------------|----------|
| **FILL** 填写槽样子 | 填写格没有清楚认槽、悬停/编辑没区分；必填看不出空没空；打印还带着底色；光标卡在看不见的边界上；悬停补光标会把视口拽回光标页；大段元数据按字命中，行缝里会整块闪底；长段编辑时每行两端都立竖线、下划线过抢；方向键看起来出槽其实还在里面，再左回就写不到槽外 | 纸质填空：空槽/已填淡蓝底+淡下划线；悬停与编辑无底色；**悬停/写只在整段槽头/槽尾加深小竖线**（不要每行两端、不要叠两条）；idle 槽底 `highlightAlpha`；必填空=红点、有字=绿点；打印去掉底与线；**五档一次一档**（点末字/右栅栏上仍写元数据，越过右栅栏才写正文）；前后缀纸面 4px 不进框、填写槽去 minWidth；悬停补光标 `isFocus:false`，不抢滚动；同行字框合并并补行缝 |
| **BORDER** 表格线宽 | 工具栏改了表格边框粗细，保存再打开又变回去（库导出时把线宽字段丢掉了） | 线宽能跟着文档存住、再打开还在 |
| **TABLE** 表格行高/字号 | 表里行距太大拖不小；正文 1.5 倍行间比 Word 还松（19px vs 17px）；按 ink+15 排时字面空白会被量成 ~21px；表内点 1.5 倍看起来没变化（行盒被夹回当前行高）；整表选中时工具条字号显示成默认「小四」、再点小四没反应；表外正文和表之间会空一截（Word 是贴着表框的） | 表内没写行距按单倍、工具栏显式 1.5 倍按 1.5 排并撑高格子；正文 1.5 倍行盒钉在「字号+15」（小四 31px），扣掉 ink 高出字号的垫高，字到字空白才是 15px；行高有合理下限；光标能落进格子；整表改字号时指示器读的是格里的字，点了真能改；表格块不套正文行距；表下默认只加半份 8px（正文上半份不动，合起来 15px）；表格菜单可改表后距；禁止改表格后面正文行高；表上细缝 4px；表下紧挨横线时不加 |
| **CHOICE** 单选/复选 | 选项文字不能改；点选项中间空位光标乱跑；没点进控件就回车/删除会把整块元数据干掉；填写槽拖选多行只能一个字一个字删 | 选项文可直接改并写回；空位落点合理；先激活再删/回车，不会整控件消失；拖选能一次删掉 |
| **TYPE** 打字卡顿 | 每排一个字就新建一块测量画布，病程一长越打越卡 | 测量画布复用，打字轻一点（历史合并那套升 1.2 后已不用了） |
| **SHARP** 字发虚 | 画布宋体没有系统 ClearType，基线又常落半像素，看起来发灰发糊 | fillText 坐标钉在设备像素上；纸面至少 2 倍像素再缩小（B 层 `setPagePixelRatio`） |
| **CLIP** 右键粘贴 | 医院常用 HTTP，右键「粘贴」直接报错崩（浏览器不给 clipboard） | 没有 clipboard 能力时安静返回，不炸页面（真正粘贴内容还走业务自己的粘贴逻辑） |
| **MENU** 右键菜单手感 | 鼠标路过「单元格边框」一类父项，子菜单立刻弹开，容易误触 | 停一小会儿再展开子菜单，路过不误开 |
| **SELECT** 下拉与右键打架 | 右键元数据想改「下拉/复选」时，下拉框也会闪一下甚至抢走交互；改展示方式还可能把元数据弄没 | **只有左键**才展开下拉；右键只出菜单；换展示走「定位→按选区删→再插入」，元数据还在 |
| **SEP** 横线不能拖 | 实线/虚线只能插入；页眉线点不中、也不能按像素挪位置 | 悬停出上下箭头，按住拖动改与上方间距；点线型立刻套到当前线 |

**和补丁配套、但不算「改库」的几件事**（业务代码里）：

- 右键切换下拉/复选：必须先定位再删再插（不能按 id 硬删，否则元数据会消失）。
- 下拉外观（贴着槽、顶上色条）：只是 CSS 好看，**不用 CSS 去关右键弹出**。
- 填写槽颜色常量：和 FILL 补丁用同一套色，改色要两边一起改。idle 空槽/已填 `#f0f8ff`（Word 填空 aliceblue，α=1 才是纸面色，半透明会冲白、更深会盖字）。悬停/编辑竖线 `#2563eb`，下划线用淡蓝，不要再加粗下划线抢正文。
- 字发虚：纸面 `setPagePixelRatio(≥2)`（B 层）+ fillText 钉设备像素（SHARP）。不要换宋体、不要切 SVG backend、不要 CSS `image-rendering`。

---

## 0.6 人话版：优化点（按族）

> 8 段**功能都不能砍**。细节表见 §6.5。  
> **2026-11-29 已落地**：①～⑤（修 bug + 删 TYPE 废代码 + 砍 FILL V3～V11 阶梯）。改 patch 后请**冷启** Vite。

### 已完成

| # | 族 | 做了什么 |
|---|-----|----------|
| 1 | FILL | `ctT` → `ctx`（竖线 / 必填点能画） |
| 2 | TABLE | 行高测量 `ctT` → `ctx` |
| 3 | CHOICE | `checkboT` → `checkbox?.gap` |
| 4 | TYPE | 删掉 history 合并废常量 |
| 5 | FILL | 删 V3～V11 / 旧 paint / 迁移分支；冷启只打现行（现 V13 浅冷灰蓝认槽） |

### 还没做（下一波，行为不变）

| # | 族 | 问题（人话） | 怎么优 |
|---|-----|--------------|--------|
| 6 | FILL | 底色名单仍偏长 | 对照旧模板后收窄 |
| 7 | FILL | 色在业务常量与补丁双份 | 单源或强制对表 |
| 8 | SELECT | 记鼠标键可能双写 | 收成一处；四处闸门留下 |
| 9 | CHOICE | 填写槽拖选删混在单选复选里 | 拆开登记/文件 |
| 10 | TABLE | 排版与整表字号捆一起 | 拆文档或文件 |

### 已经够瘦 / 长期

| 族 | 现状 |
|----|------|
| **BORDER / CLIP / MENU** | 已最瘦；BORDER/SELECT 等官方能力再整段删 |
| **TYPE** | 只剩测量画布复用 |

### 明确不要做

- 不要用 CSS / 事后关弹层修右键闪下拉；不要收 SELECT 闸门只留一处；不要用官方底色顶替 FILL；不要再叠新 V 阶梯。
- 不要用 CSS `image-rendering` / 换雅黑 / 切 SVG backend 修字发虚；2x 纸面 + SHARP 钉像素即可。

---

## 0.7 人话版：走偏项（2026-11-29 已按「功能不变」落地）

原则：**手感一律保留**（悬停、零宽槽、点文字不勾选、表行高、HTTP 粘贴不崩）。只整理结构，不拿官方半成品顶替。

| 项 | 落地 | 没动的原因（会改手感） |
|----|------|------------------------|
| FILL 悬停 / 槽底 / 必填点 | 悬停一个函数；竖线只认 `_emrDrawEdgeLeft/Right`（**悬停/编辑**才画，只标整段头尾）。槽底贴字形 `d+ascent`，零宽前后缀不进高亮框。必填红/绿点只在 POSTFIX 调 `drawEmrRequiredMark`（去竖线时曾误删，已补回）。补光标 `drawCursor({ isFocus: false })`（`__EMR_FILL_HOVER_NOFOCUS__`）。命中框 `pushEmrFillHitRect` 同行合并+补行缝（`__EMR_FILL_HIT_GAP__`），大段现病史划过不闪 | 不去 hover；不改用官方底色；禁止再挂 `drawEmrFillEdge`；禁止默认 isFocus（会 moveCursorToVisible 拽页）；禁止再按字命中、禁止另写一套 hover |
| FILL 零宽 / 自绘底 | 前后缀打印仍零宽；纸面 PREFIX/POSTFIX 各 4px 但**不进高亮框**（`__EMR_FILL_PAD_IN_BOX_V7__`），只把首/末内容盒外扩 4px，右竖线在后缀外沿。进框会因 ascent 不同拆成两段、槽两侧叠两条竖线。五档一次一档。**禁止**给 VALUE 加 `FILL_EDGE_PAD` / idle 竖线；填写槽抹掉 `minWidth` | 改成可见括号会变打印；禁止再把「末字贴边」当成已出槽；禁止给每个字加宽 |
| CHOICE 点文字不勾 | 维持 + 注释写死产品口径 | 还给官方会改操作 |
| CHOICE 回车/删激活 | **一个函数** `emrEnsureActiveControl`，三条路径共用 | 库没有单一 keydown 总入口 |
| 填写槽拖选删 | 独立 `patchFillTextDragDelete` | — |
| CLIP | **A 层保留** | 库菜单仍可能 `readText` |
| TABLE 行高 | 拆 `patchTableLayout`；公式/地板/光标盒都留。行高地板替换须保留 `e/r/o` 声明 + `let minH`（冲掉会插表报 `minH is not defined`）。额外行间 `__EMR_LINE_GAP_15__`：小四 1.5 倍行盒 = 字号+15px（扣 ink 垫高，避免字面空白 21px）。表内显式行距 `__EMR_TABLE_CELL_GROW__`：不再用当前行高当 maxLineHeight 夹死 1.5 倍 | 只留 minHeight 会改观感；禁止去掉 15px 校准；禁止再把格子行盒夹回 minHeight |
| TABLE 字号 + frozenStyle | 拆 `patchTableToolbarEcho`；冻结留下 | 点下拉仍会被库刷指示器 |
| BORDER | **白名单留下** | 1.2.0 未见可用的 `extraPickAttrs` |
| MENU | 延迟抽 `CONTEXT_SUBMENU_DELAY_MS = 160` | — |
| SELECT 记键 | **只写一处**（`function di`）；四处闸门留下 | — |
| 换展示 `{ id }` 删 | **已删**；失败则提示、不插 | — |

改 patch 后请**冷启** Vite。禁止再加 CSS/关 DOM。

### 已归档的「曾经走偏」样板

| 问题 | 曾经走偏 | 现在 |
|------|----------|------|
| 右键元数据也弹出下拉 | CSS / capture / rAF | mousedown 只认左键 |

---

## 1. A 层：当前补丁族（必须全部登记）

| 族 ID | 入口函数 | 标记 / 探针 | 做什么 | 状态 | 为何必须打库（不能配置） |
|-------|----------|-------------|--------|------|--------------------------|
| **FILL** | `patchFillControlHoverEdge` + `NEEDLE`→`REPLACEMENT` | `__EMR_FILL_*`、`__EMR_REQUIRED_MARK_*`、`__EMR_FILL_STYLE_V17__`、`__EMR_FILL_ACTIVE_NONE__`、`__EMR_FILL_EDGE_ENDS__`、`__EMR_FILL_HOVER_EDGE__`、`__EMR_FILL_IDLE_ALPHA__`、`__EMR_FILL_SLOT_EDGE_V6__`、`__EMR_FILL_BOUNDARY_GAP_V6__`、`__EMR_FILL_PAD_IN_BOX_V7__`、`__EMR_FILL_EDITING_ID_V6__`、`__EMR_FILL_SKIP_BOUNDARY_V6__`、`__EMR_FILL_MOVE_CURSOR_V6__`、`__EMR_FILL_CURSOR_OFFSET_V6__`、`__EMR_FILL_CLICK_SNAP_V6__` | 纸质填空 idle/已填 `#f0f8ff` α1+**淡下划线**；**悬停/编辑无底色**；**悬停/编辑竖线只在整段头尾**（内收 1px，色 `#2563eb`）；命中框、必填红绿点、**五档一次一档**、前后缀纸面 4px 不进框（内容盒外扩）、填写槽去 minWidth、打印去底；悬停补光标 `isFocus:false`；命中框同行合并+补行缝 | **现行** | 绘制在库 `_drawHighlight` / 事件循环内，无对外 hook |
| **BORDER** | `BORDER_ATTR_NEEDLE` | （无 marker，串替换） | 序列化白名单补 `borderWidth` / `borderExternalWidth` | **现行** | 白名单硬编码 |
| **TABLE** | `patchTableRowMetrics` | `__EMR_LINE_GAP_15__`、`__EMR_TABLE_BLOCK_GAP_0__`、`__EMR_TABLE_FLUSH__`、`__EMR_TABLE_CELL_GROW__`、`__EMR_TABLE_RANGE_MARGIN__`、needle 匹配 | 正文/表内行距（小四 1.5 倍行盒 = 字号+15px，扣 ink 垫高，字面空白 15px；其它字号/倍数同比）、行高地板、表内显式行距撑高格子（不再用当前行高夹行盒）、光标盒、整表字号/行距指示器；表格块不套正文行距；表下默认半份 8px（`spacingAfter` 可手改）；**只动表自己的行和表上一行，禁止改表后正文**；表上细缝 4px；表下紧挨横线时不加 | **现行** | 排版公式在库内 |
| **CHOICE** | `patchChoiceControls` | `choiceBoxIndex`、`emrEnsureActiveControl` | 复选/单选：可编辑选项文、空格落点、拖选删除、回车/删前激活 | **现行** | CheckboxControl 行为硬编码 |
| **FILL-text-drag** | `patchFillTextDragDelete` | TextControl keydown / canInput | 填写槽拖选一次删除（从 CHOICE 拆出） | **现行** | TextControl 先 shrink 再删 |
| **TYPE** | `patchTypingCost` | `t._rowMeasureCtx` | 测量 canvas 复用（layoutEngine `w` ctx） | **现行** | 每字 new canvas |
| **TYPE-history** | （已移除） | `_pendingHistoryIndex` | 400ms 历史合并 | **1.2.0 丢弃** | 库 `submitHistory` 增量快照重写，旧 needle 不兼容 |
| **CLIP** | `patchClipboardPaste` | `typeof navigator.clipboard.readText` | HTTP 下右键粘贴不炸 | **现行** | 库直接 `await clipboard.readText` |
| **MENU** | `patchContextMenuFeel` | `_submenuTimer` | 子菜单延迟展开、右侧放不下不误翻盖住父项 | **现行** | 菜单 DOM 在库内绑 |
| **SELECT** | `patchSelectSkipAwakeOnRightClick` | `__EMR_SELECT_LEFT_ONLY__`、`window.__EMR_LAST_POINTER_BUTTON__` | **仅左键**展开 SELECT 下拉；右键不建 popup | **现行** | `initControl`→`awake()` 在 mousedown 同步路径 |
| **SEP** | `patchSeparatorSpacing` | `__EMR_SEP_SPACING__` | 横线行认 `spacingBefore`，纸面可拖/上移下移调与上方内容的间距 | **现行** | 库只给段首零宽加段前距，分割线行忽略 |
| **SHARP** | `patchTextSharpness` | `__EMR_TEXT_SHARP__` | `TextParticle._setCurXY` 把 fillText 钉到当前纸面像素比的设备像素，避免半像素基线把宋体描成灰边 | **现行** | 绘制在库 TextParticle 内，无对外 hook。2x 纸面走 B 层官方 `setPagePixelRatio`，禁止再用 CSS `image-rendering` 硬锐化 |

### FILL 子标记（现行有效）

| 标记 | 含义 |
|------|------|
| `__EMR_FILL_STYLE_V17__` / `__EMR_FILL_ACTIVE_NONE__` | 现行：idle Word 填空底 `#f0f8ff`；悬停/编辑 `transparent` 不铺底；旧试色仍进白名单 |
| `__EMR_FILL_IDLE_ALPHA__` | idle 铺底 alpha 1，纸面才是 `#f0f8ff`；半透明会被冲白，更深会盖字 |
| `__EMR_FILL_EDGE_ENDS__` | 竖线只标整段槽头/槽尾，不再每行两端都立柱；竖线加深、下划线减淡 |
| `__EMR_FILL_HOVER_EDGE__` | 现行：悬停与编辑才画头尾竖线（idle 不画） |
| `__EMR_FILL_EDITING_ID_V6__` | 折叠光标在 PLACEHOLDER/VALUE 才算 editing（**含槽内末**；PREFIX/POSTFIX 不算） |
| `__EMR_FILL_SKIP_BOUNDARY_V6__` | 方向键只合并连续前后缀，一次一档；禁止把末字当成已出槽、禁止跳到倒数第二字 |
| `__EMR_FILL_SLOT_EDGE_V6__` | 五档 classify；算法副本 `emr-fill-slot-edge.ts`；尺子页 `/demo/emr-fill-slot-edge` |
| `__EMR_FILL_BOUNDARY_GAP_V6__` | 只给 PREFIX/POSTFIX 各 4px（打印 0）；填写槽跳过库 minWidth 空位 |
| `__EMR_FILL_PAD_IN_BOX_V7__` | 前后缀不进高亮框；首/末内容盒外扩 4px，竖线画在垫宽外沿。V6 进框会叠两条竖线 |
| `__EMR_FILL_HOVER_*` / `__EMR_FILL_HIT_CLEAR__` / `__EMR_FILL_HOVER_NOFOCUS__` | 悬停命中与光标恢复；补光标禁止默认 isFocus（否则 moveCursorToVisible 拽回光标页） |
| `__EMR_FILL_HIT_GAP__` | `pushEmrFillHitRect`：同行字框并一条，并补上下行缝；当前悬停再加 10px 容差。否则 1.5 倍行缝会被判离开，整段现病史灰底+光标全页重绘闪烁 |
| `__EMR_FILL_MOVE_CURSOR_V6__` / `__EMR_FILL_ARROW_*` | 点击 PREFIX=槽内起、POSTFIX=槽外右；方向键走 skip V6 |
| `__EMR_FILL_CURSOR_OFFSET_V6__` | 槽内起/槽内末光标往里收 2px；槽外右靠后缀 4px 宽，不再 +2px 硬挪 |
| `__EMR_FILL_CLICK_SNAP_V6__` | 点在内容盒内（含右栅栏像素）= 槽内；越过右栅栏进后缀垫 = 槽外右写正文 |
| `__EMR_REQUIRED_MARK_V2__` | 必填点认展开 VALUE |
| `__EMR_REQUIRED_MARK_DRAW__` | POSTFIX 上画红/绿点（1.2.0：`D+w`/`I.test`/`k.POSTFIX`） |

`V3`～`V11` 升级阶梯已于 2026-11-29 **删除**；现行冷启打 V17（悬停/编辑无底）。禁止再叠新阶梯；改色/改 patch 后冷启 Vite。

---

## 2. B 层：业务侧「同类约定」（禁止再叠 A 层重复）

| 位置 | 约定 | 说明 |
|------|------|------|
| `CanvasEmrEditor.vue` → `replaceMetaChoiceDisplay` | 换展示：先 `executeLocationControl` → **无参** `executeRemoveControl` → `executeInsertControl` | **禁止**首选 `executeRemoveControl({ id })`（不回写光标，元数据会消失） |
| `CanvasEmrEditor.vue` → `__EMR_LAST_POINTER_BUTTON__` | 切换展示时置 `2`，插入后再置 `0` | 与 SELECT 族同一契约，禁止另写 CSS 关 popup |
| `CanvasEmrEditor.vue` → `override.paste` + contextmenu 记选区 | 默认匹配当前格式（外系统抽纯文本+光标样式）；本页 `ce-clipboard` 对得上则放行库；Ctrl+Shift+V / 右键「粘贴并保留源格式」放行库 HTML；只有图走贴图 | 与 CLIP 族互补：库不炸 + 业务能读剪贴板。禁止再叠 A 层改粘贴 |
| `canvas-word-toolbar.vue` → `frozenStyle` | 点字号下拉前冻住指示器 | 库 `recoveryRangeStyle` 会刷成 defaultSize |
| `canvas-word-toolbar.vue` → 表后距 | 写 `table.spacingAfter`；未写时 A 层默认 8px（半份 1.5 倍） | 与 TABLE `__EMR_TABLE_FLUSH__` 配套；禁止再改正文行高 / 叠第二套表下距 |
| `canvas-word-toolbar.vue` → 段落 | 官方 `executeIndentFirstLine` / `IndentLeft` / `IndentRight` / `SpacingBefore` / `SpacingAfter`；首行开关、增减缩进对齐段首 Tab / Shift+Tab | 缩进是段落属性不是空格；禁止叠 A 层改 Tab；取消用命令写 0，不要选行首空白再删 |
| `canvas-emr-editor.css` → `.ce-select-control-popup` | **仅视觉**（贴槽、色条） | 禁止用 display/visibility 当「右键别展开」手段 |
| `canvas-controls.ts` → `FILL_CONTROL_CHROME` | 填写槽色与 FILL 族一致 | 改色必须两边同步 |
| `insert-canvas-import-text.ts` | 弹层抢焦后带 range 回焦；匹配当前格式时把光标 font/size 铺到元素上，禁止写死宋体 16 | 业务层，不进 A |
| `CanvasEmrEditor.vue` → `paintFillControlHover` | 悬停补光标 `drawCursor({ isFocus: false })` | 与 FILL `__EMR_FILL_HOVER_NOFOCUS__` 同契约；禁止默认 isFocus |
| `CanvasEmrEditor.vue` → `resolveFillHoverIdFromEvent` | 命中走 `draw.hitEmrFillControl`（行缝/容差与 A 层同一闸门） | 禁止再复制一份按字矩形循环 |
| `CanvasEmrEditor.vue` → `onHostPointerDown/Release` | 按住滚动条期间不把 scrollTop=0 当成库清零 | 拖到顶部不松手不再和原生拖拽对打闪烁 |
| `separator-drag.ts` + `separator-layout.ts` | 横线命中放宽、拖动写 `spacingBefore`、点线型立刻套用；拖到顶/上移会清表后空行和表格段后距 | 与 SEP 族配套；禁止再叠第二套拖线 |
| `CanvasEmrEditor.vue` → `applyEmrCanvasPixelRatio` | 初始化后 `setPagePixelRatio(max(2, dpr))`；包装 `getDataURL`，打印/导出快照结束后立刻加回 | 库打印会 `setPagePixelRatio(printPixelRatio)` 再 `null`，关掉打印弹窗后纸面掉回 1x 发虚。禁止再叠 A 层改 getDataURL |
| `views/demo/emr-fill-slot-edge` + `emr-fill-slot-edge.ts` | 五档尺子页与算法副本；改 skip/classify 必须两边一起改 | 禁止在 demo 里再叠一套方向键/点击逻辑 |

---

## 3. 验收（改 A 层后必做）

1. **冷启**：改 `vite.canvas-editor-patch.ts` 后重启 Vite（或确认 watcher invalidate 生效）。  
2. **探针**：DevTools 搜标记（如 `__EMR_SELECT_LEFT_ONLY__`）确认已打进 bundle。  
3. **行为**：只验本族验收点；禁止用「关掉已弹出的 DOM」冒充根因修复。  
4. **分支**：服从 `frontend-main-legacy-branch`（`main` 默认不同步；改 `legacy-hq-gj` 时先问是否同步 `main`）。禁止默认两边都改本清单与 patch。

### SELECT 族验收

- 左键点元数据下拉 → 展开。  
- 右键同控件 → **从不**闪一下 popup，只出右键菜单。  
- 右键改 checkbox → 元数据仍在纸面（走 B 层 Location→无参 Remove→Insert）。

---

## 4. 新增 / 改补丁流程（硬）

1. 先查本清单：同问题是否已有族？有则改该族，禁止平行第二套。  
2. 先查官方 `option` / `override` / `eventBus`（`canvas-editor-docs/`）能否解决。  
3. 能 B 层编排命令解决 → **禁止**进 A。  
4. 必须进 A：在本清单加一行；在 patch 文件对应入口加注释；标记名 `__EMR_<族>_<语义>__`；**一个根因一个闸门**（例：展开只认 `button===0`）。  
5. 禁止：CSS 卫兵、capture 事后 destroy、多层 rAF「补救闪一下」。

---

## 5. 官方能力对照（查最新文档 / main / CHANGELOG，2026-11-29）

**基线**：本仓锁 `@hufe921/canvas-editor@1.2.0`（2026-11-13 升级）。  
**官方文档**：https://hufe.club/canvas-editor-docs ；源码/CHANGELOG：https://github.com/Hufe921/canvas-editor  
**本地副本**：`src/emr-canvas/canvas-editor-docs/` 取自 2026-10-14，**落后于 1.1～1.2**，对照以线上 option / control / override / CHANGELOG 为准。

| 族 | 官方是否已有等价能力 | 结论 |
|----|----------------------|------|
| **SELECT** | 无。`setRange`→`initControl`→`SelectControl.awake()` 不区分鼠标键；`override` 仅 paste/copy/drop；无「仅左键展开」option | **必须保留 A 层**；向官方提 PR 最干净 |
| **FILL** | 有全局/控件级 `active/exist/noValue/disabledBackgroundColor`、`highlight`、打印 `modeRule.print`；**无** idle/hover/edit 三态、命中框、竖线、必填红绿点、槽边界五档/方向键一次一档、按 chrome 色打印去底 | **大部分必须保留**；勿改用官方底色替代方案 B（业务已主动把官方底色置空，走 `FILL_CONTROL_CHROME`） |
| **BORDER** | 表有 `borderWidth`/`borderExternalWidth` API（≥1.0.6）；但 main 的 `EDITOR_ELEMENT_ZIP_ATTR` **仍无**这两项，`getValue` 会丢 | **A 层仍必要**；或业务一律 `extraPickAttrs`（易漏），不如保留白名单补丁 |
| **MENU** | 1.2 `_placeContextMenu` 自带贴边 flip；**无**子菜单延迟 | **仅保留** `_submenuTimer` 延迟展开；父菜单防盖住 flip **1.2.0 已删**（无 parent 入参） |
| **CLIP** | 有 `override.paste`（B 层已用）；库内右键仍可能 `clipboard.readText` 无守卫 | **A 层守卫仍要**（防 Uncaught）；粘贴内容走 B 层 override |
| **TYPE** | 1.2 `submitHistory` 增量快照已内置；**无** layoutEngine 测量 ctx 复用 | **仅保留** `t._rowMeasureCtx`；**已删** 400ms 历史合并 |
| **TABLE** | 有 `table.defaultTrMinHeight` 等；**无** Word 行盒/表内单倍行距/小四收行/整表字号指示器修正 | **保留** |
| **CHOICE** | 有 checkbox/radio 配置与 `max`；**无**选项文可编、空格落点、拖选删前 initControl 等 | **保留** |

### 升级官方后「可再评估」项（未升包前禁止删补丁）

1. **1.1.0+**：`#1514` 菜单定位 → 只影响 MENU 族边缘，不替代子菜单延迟。  
2. **1.0.6+**：表格线宽 API → 不替代 ZIP 白名单。  
3. **1.1～1.2**：增量排版 / 大文档 → 可能减轻 TYPE 压力，需病程长稿压测。  
4. **SELECT**：直至上游支持按键过滤或 `override.mousedown`，否则不删。

### 官方已用、禁止再叠 A 层的能力

- `override.paste` / `override.drop`（粘贴、元数据拖入）  
- `register.contextMenuList`（纸面右键改展示）  
- `control.*BackgroundColor` 已置空 → 填写槽视觉只走 FILL + `FILL_CONTROL_CHROME`  
- `renderMode`、`lab.incrementalCompute` / 顶层 `incrementalCompute`  
- `executeIndentFirstLine` / `executeIndentLeft` / `executeIndentRight` / `executeSpacingBefore` / `executeSpacingAfter`（工具栏段落；段首 Tab / Shift+Tab 是库行为）

---

## 6. 精简审计（2026-11-29，升 1.2.0 后；有计划再动）

**结论先行**：8 族**都不能整族删**；优化空间在「族内去脂 / 修缺陷 / 结构」——详见 **§6.5 各族优化点**。官方 option/override 仍盖不住现有业务需求（见 §5）。

**体量**：`vite.canvas-editor-patch.ts` ≈ **1132 行 / ~67KB**（精简前约 1414 / 85KB）。P0+P1 已落地；色白名单 / 拆文件见 §0.6「还没做」。

### 6.1 总览（能否砍族）

| 族 | 能否整族删 | 一句话优化方向 | 建议优先级 |
|----|------------|----------------|------------|
| **FILL** | ❌ | 删 V3～V11 阶梯 + 收色白名单 + **修 `ctT` 笔误** | **P0/P1** |
| **TYPE** | ❌ | 删 history 死常量；只留 `_rowMeasureCtx` | **P0** |
| **SELECT** | ❌ | 闸门保留；去双写 mousedown、注释标明刻意多层 | **P2** |
| **MENU** | ❌ | 已最瘦；可选抽常量 / 验收 160ms | **P3** |
| **CLIP** | ❌ | 已最瘦；禁止并进 B 层误删 A | 维持 |
| **BORDER** | ❌ | 一行已最简；长期上游 ZIP | 维持 |
| **TABLE** | ❌ | 拆「排版 / 工具条」文档或文件；**修行距里 `ctT`** | **P1/P2** |
| **CHOICE** | ❌ | 修 `checkboT`；TEXT 拖选是否拆子族；搬家不改语义 | **P1/P2** |

### 6.2 B 层（对照：无叠 A）

| 项 | 状态 |
|----|------|
| `replaceMetaChoiceDisplay` Location→无参 Remove→Insert | 正确；勿改回 `{ id }` |
| `__EMR_LAST_POINTER_BUTTON__` 业务置 2 | 与 SELECT 同契约 |
| `.ce-select-control-popup` CSS | **仅视觉**，无 display 卫兵 |
| `FILL_CONTROL_CHROME` ↔ FILL 色 | 仍双份；精简白名单时必须两边对表 |
| `frozenStyle` / `override.paste` | 业务必要，不算 A 层债务 |

### 6.3 建议落地顺序（确认后再动码）

| 步 | 动作 | 预估 | 验收 |
|----|------|------|------|
| **① P0** | TYPE 删 history 死常量；FILL/TABLE 修 `ctT→ctx`；CHOICE 修 `checkboT→checkbox` | 修缺陷 + ~40 行 | 必填点/竖线可见；表内行距测量不抛；复选 gap 命中不抛 |
| **② P1** | FILL 去 V3～V11 / 旧 paint / 迁移分支，只留冷启→V12 | **~200～350 行** | 探针 V12；三态/必填/方向键/打印去底 |
| **③ P1b** | FILL 色白名单收窄（对表 `FILL_CONTROL_CHROME` + 仍用旧稿色） | 数十行 | 旧 highlight 模板仍认槽 |
| **④ P2** | SELECT 去双写记键；TABLE/CHOICE 按子职责拆文件或清单小节 | 可维护性 | 各族探针仍在；右键不闪 |
| **⑤ 长期** | SELECT/BORDER 上游 PR；合入后删族 | 整族消失 | 官方发版后 |

### 6.4 明确「不要动」

- 不要为精简去叠 CSS / capture / rAF。
- 不要删 SELECT 多层闸门「只留 init」。
- 不要用官方 `*BackgroundColor` 替代 FILL。
- 不要在未冷启验证前删 FILL 阶梯。
- **legacy** 仍 1.0.5 时：精简以 **main@1.2.0** 为准，勿强行同步。

---

### 6.5 各族优化点（族内，非整族删除）

#### FILL（体量最大）

| # | 类型 | 优化点 | 说明 |
|---|------|--------|------|
| F1 | **已纠偏** | 曾修 `ctT` 让 PREFIX/POSTFIX 再描竖线；hover 与 edit 同色时高亮层也描 → 槽两侧叠两条线；V6 把前后缀推进高亮框，零宽符与汉字 ascent 不同会拆成两段再各描一次（一部分槽两条、一部分一条）；去竖线时误删 POSTFIX 必填点 | 竖线只由高亮块按 `_emrDrawEdge` 画一次；前后缀不进框，只外扩内容盒（V7）；**必填点只挂 `drawEmrRequiredMark` 于 POSTFIX**（禁止再挂 `drawEmrFillEdge`；勿改回高亮 `_emrReqMark`，下一槽会清掉） |
| F2 | 去脂 | 删除 `FILL_STYLE_TAG_V3`～`V11`、旧 `FILL_PAINT_*`、V1→V2 editing/skip/required 迁移分支 | 冷启只打现行 V12；HMR 半打靠「一次冷启」代替阶梯自愈 |
| F3 | 去脂 | `FILL_CHROME_COLOR_CHECK` 过长（多代 hex + rgb/rgba） | 与 `FILL_CONTROL_CHROME` 对表；保留现行 + 确认仍落库的旧色；砍确定不用的 |
| F4 | 收紧 | `isChromeColor` 兜底：`isFillType && fill && controlId` 过宽 | 任意底色的 text 控件都进 chrome 路径；可改为「白名单 ∪ control.highlight」减少误伤 |
| F5 | 结构 | hover / hit / arrow / required / paint 挤在一个 `patchFillControlHoverEdge` | 可按「绘制 / 命中悬停 / 光标边界」拆子函数，**行为不变** |
| F6 | 契约 | 色值双份：`canvas-controls.ts` ↔ patch 常量 | 精简时强制单源（TS 常量生成进 patch 字符串）或清单强制对表 |
| F7 | 禁止 | 再叠 `__EMR_FILL_*_V13` / CSS 关高亮 | 改行为只改进现行入口 |

#### BORDER（已最简）

| # | 类型 | 优化点 | 说明 |
|---|------|--------|------|
| B1 | 维持 | 单 needle 补 ZIP 白名单 | 无再瘦空间 |
| B2 | 长期 | 上游 `EDITOR_ELEMENT_ZIP_ATTR` 合入 `borderWidth`/`borderExternalWidth` 后删本族 | 或业务全链路 `extraPickAttrs`（易漏，不如留 A） |
| B3 | 验收 | 改线宽 → `getValue` → 再打开仍在 | 升包后必回归 |

#### TABLE（多职责捆一入口）

| # | 类型 | 优化点 | 说明 |
|---|------|--------|------|
| T1 | **缺陷** | `getElementRowMargin` 替换体里 `let ctx = …` 后写 `ctT.save/font/measureText` | 与 FILL 同类笔误；测量路径抛错则退回 `ink=size`，Word 行盒不准 |
| T2 | 结构 | 现入口混了：**排版**（rowMargin / 地板 / 单元格撑高 / 光标盒）+ **工具条**（整表 rangeStyle / 表内行距回显 / size 跳过） | 清单拆两小节或拆 `patchTableLayout` / `patchTableToolbarEcho`，needle 不动语义。表内禁止再传 maxLineHeight 夹行距 |
| T3 | 可评估 | `_wordLineInk` Map + 每字体 measureText | 正确修好 T1 后压测；若收益小可退回简化公式（需产品接受行盒差异）。额外行间必须让小四 1.5 倍行盒 = 字号+15px（扣 ink 垫高） |
| T4 | 可评估 | `_rowMarginInTable` 全局旗 + `fromTable` 传参双通道 | 能收成单一传参更干净，改动面大，单独立项 |
| T5 | 文档 | `SIZE_APPLY` / `TABLE_RANGE_STYLE` 与 `frozenStyle`（B 层）关系 | 清单注明：A=整表选中读字号；B=下拉开前冻结，禁止再叠第三套 |

#### CHOICE（行为耦合紧）

| # | 类型 | 优化点 | 说明 |
|---|------|--------|------|
| C1 | **缺陷** | `choiceGapHit` 使用 `host.options.checkboT.gap` | 应为 `checkbox`；当前复选 gap 访问可能抛错，radio 分支相对正常 |
| C2 | 结构 | helpers 一大坨 + 十余处 needle（setValue/keydown/hit/space/enter/delete/text/canInput） | 可标子职责：`CHOICE-edit`（选项文可编）/ `CHOICE-hit`（落点）/ `CHOICE-activate`（initControl）/ `TEXT-drag-delete` |
| C3 | 边界 | `TEXT_CONTROL_KEYDOWN` + `RANGE_CAN_INPUT*` 挂在 CHOICE 入口 | 实际服务**填写 Text 拖选删除**，与 checkbox 弱相关；宜改挂 FILL 旁或独立小子族，避免改 CHOICE 误伤填写槽 |
| C4 | 去脂 | `CHOICE_LABEL_CLICK` 整段替换成 `else n.render` | 已是「关掉点文字勾选」；确认产品仍要「只能点方框」后保持，注释写清意图 |
| C5 | 禁止 | 为选项编辑再叠 capture/DOM | 只改 `choice*` helpers |

#### TYPE（已瘦，有死肉）

| # | 类型 | 优化点 | 说明 |
|---|------|--------|------|
| Y1 | **死代码** | `SUBMIT_HISTORY*` / `HISTORY_UNDO*` / `HISTORY_DESTROY*` 仍占文件 | 1.2.0 `patchTypingCost` 已不调用；**应删** |
| Y2 | 维持 | 仅 `t._rowMeasureCtx` 复用测量 canvas | 官方无等价；长文仍值得留 |
| Y3 | 压测 | 1.2 `incrementalCompute` + 官方增量 history | 病程长稿再评是否还需额外 TYPE；未压测禁止再加 debounce |

#### CLIP（已最简）

| # | 类型 | 优化点 | 说明 |
|---|------|--------|------|
| L1 | 维持 | `readText` / `read` 两处 typeof + try/catch | 防 HTTP 右键 Uncaught |
| L2 | 边界 | 与 B 层 `override.paste` 分工 | A=库不炸；B=业务粘贴内容；**禁止**以为有 override 就删 A |
| L3 | 可评估 | 用正则捕获 minify 名（已做） | 升包只重验正则，勿写死函数名 |

#### MENU（已最简）

| # | 类型 | 优化点 | 说明 |
|---|------|--------|------|
| M1 | 维持 | 仅 `_submenuTimer` 160ms + 叶项清 timer | 1.2 已删父菜单 flip |
| M2 | 小优 | `160` 抽命名常量并在清单写「手感约定」 | 改延迟有据可查 |
| M3 | 可评估 | 若官方日后支持 submenuDelay option | 有则删 A；现无 |

#### SELECT（闸门刻意多层）

| # | 类型 | 优化点 | 说明 |
|---|------|--------|------|
| S1 | 结构 | 记键可能双写：`function di` 头 + `SELECT_MOUSEDOWN_RECORD` | 收敛为**一处**写 `__EMR_LAST_POINTER_BUTTON__`，其余只读 |
| S2 | 注释 | `awake` / `_createSelectPopupDom` / `init` / 重入 **四处闸门保留** | 清单+代码注明「防闪，禁止收成单点」 |
| S3 | B 契约 | 换展示时业务置 `button=2` | 与 A 同旗；禁止另写 CSS 关 popup |
| S4 | 长期 | 上游 `override.mousedown` 或 SELECT 仅左键 option | 合入后整族可删 |

### 6.6 审计时顺手发现的缺陷（优先于「瘦身」）

| 位置 | 问题 | 建议 |
|------|------|------|
| FILL helper | `ctx` 形参 / `ctT` 调用 | 改为 `ctx` |
| TABLE `ROW_MARGIN_REPLACEMENT` | 同上 `ctT` | 改为 `ctx` |
| CHOICE `choiceGapHit` | `checkboT` | 改为 `checkbox` |

这三项属**正确性**，排在删阶梯之前（§6.3 步①）。
