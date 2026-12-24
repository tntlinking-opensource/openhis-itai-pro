# ZXPlat web-ele 用户手册

一主菜单页一个文件，**Word 便于院方修改**；Markdown 为可选同步源。

## 目录

| 路径 | 说明 |
|------|------|
| `word/` | 交付用 `.docx`（按业务分子文件夹） |
| `word/00-用户手册索引.docx` | 全站页面索引表 |
| `md/` | 与 Word 同结构的 Markdown 骨架 |
| `_templates/` | 单页说明 |

## 生成 / 更新

```bash
cd apps/web-ele
pip install -r scripts/requirements-manual.txt
python scripts/generate_user_manual.py --only-new   # 新菜单补空白页
pnpm docs:expand                                   # 深度扩写手册（推荐交付）
pnpm docs:enrich                                   # 轻量填充 + 同步 PRD
```

- `generate_user_manual` 不加 `--only-new` 会覆盖空白骨架。
- `docs:expand` 会**覆盖** `md/` 与 `word/` 各页正文（扫描按钮/表单/页签/领域文档，生成培训手册式章节）；院方改过的 Word 请先备份或 `pnpm docs:expand:md` 仅更新 Markdown。
- `docs:enrich` 同样会覆盖手册并更新 `docs/prd/`；若只需手册深度正文，优先用 `docs:expand`。
- 产品文档总览见 [docs/product/README.md](../product/README.md)。

## 统计

当前索引页数：**190**（含入门 3 页 + 附属页 + 菜单种子去重后菜单页）。

## 院点裁剪

未开通的插件可删除 `word/plugins/` 下对应子目录，或重新生成前在 `_extract_menu_toc.py` 的 `FILES` 中注释插件 SQL。

