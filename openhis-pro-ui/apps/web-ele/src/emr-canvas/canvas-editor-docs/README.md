# canvas-editor 官方文档（本地副本）

病历画布编辑器改配置、命令、控件或渲染之前，先看本目录，再改代码。

这些文件是上游原文，不要在里面记本项目的改动。本项目依赖 `@hufe921/canvas-editor` `1.2.0`（2026-11 升级自 1.0.5）。副本取自 GitHub `main` 分支 `docs/guide`，下载日期 2026-10-14；1.1+ 起 `incrementalCompute` 为顶层 option（非 `lab`）。若和 `node_modules/@hufe921/canvas-editor` 里的类型不一致，以当前安装的包为准，并对照上游更新本目录。

- 主文档：https://hufe.club/canvas-editor-docs
- 仓库：https://github.com/Hufe921/canvas-editor/tree/main/docs/guide
- 演示：https://hufe.club/canvas-editor

| 文件 | 用途 |
| --- | --- |
| [option.md](option.md) | 全部初始化配置，含 `renderMode` |
| [start.md](start.md) | 安装与快速开始 |
| [schema.md](schema.md) | 文档数据结构 |
| [command-execute.md](command-execute.md) | `instance.command.execute*` |
| [command-get.md](command-get.md) | `instance.command.get*` |
| [api-instance.md](api-instance.md) | 编辑器实例 API |
| [api-common.md](api-common.md) | 公共 API |
| [listener.md](listener.md) | 监听器 |
| [eventbus.md](eventbus.md) | 事件总线 |
| [features.md](features.md) | 功能说明 |
| [contextmenu-internal.md](contextmenu-internal.md) | 内置右键菜单 |
| [contextmenu-custom.md](contextmenu-custom.md) | 自定义右键菜单 |
| [shortcut-internal.md](shortcut-internal.md) | 内置快捷键 |
| [shortcut-custom.md](shortcut-custom.md) | 自定义快捷键 |
| [override.md](override.md) | 覆盖内部方法 |
| [control/option.md](control/option.md) | 控件配置 |
| [control/command.md](control/command.md) | 控件命令 |
| [control/cascade.md](control/cascade.md) | 控件联动 |
| [control/validate.md](control/validate.md) | 控件校验 |
