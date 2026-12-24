# ZXPlat web-ele 产品文档中心

| 文档 | 路径 | 说明 |
|------|------|------|
| PRD 目录（纲要） | [PRD-目录.md](../PRD-目录.md) | 产品需求结构纲要 |
| PRD 分页 | [prd/README.md](../prd/README.md) | **190** 个页面，含接口与代码映射 |
| **UI 产品规范** | [ui-spec/README.md](./ui-spec/README.md) | 总规范 + 样式基线（色彩/字体/布局已定）+ 10 模块分册 |
| 用户手册 Word | [manual/word/](../manual/word/) | 与 `manual/md` 同步，院方可改 docx |
| 用户手册说明 | [manual/README.md](../manual/README.md) | 生成与维护命令 |
| 领域/后端详设 | `ZXPlat/docs/领域/` | 专题需求与设计决策 |

## 重新生成（研发）

```bash
cd apps/web-ele
pip install -r scripts/requirements-manual.txt
pnpm docs:expand              # 用户手册深度扩写（md + word）
pnpm docs:enrich              # 手册轻量填充 + PRD 分页同步
```

手册扩写加 `pnpm docs:expand:md` 仅更新 Markdown。菜单变更后先 `python scripts/generate_user_manual.py --only-new` 再 `docs:expand`。

## 说明

- **深度手册**（`docs:expand`）：扫描界面按钮、查询项、列表列、页签与实现注释，并摘录已配置的领域文档，生成适用场景/操作步骤等章节；接口表见附录（默认前 20 条）。
- **轻量 enrich**（`docs:enrich`）：侧重 API 与代码映射，并刷新 PRD 分页；业务规则、截图仍可在 Word 中补充。
- 带有专题需求文档的页面已在「相关文档」中链接至 `ZXPlat/docs`。
