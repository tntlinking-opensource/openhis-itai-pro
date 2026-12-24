"""
从 Flyway 菜单种子批量生成用户手册：一主菜单页一个 Word 文件 + 总索引。

用法:
  pip install -r scripts/requirements-manual.txt
  python scripts/generate_user_manual.py
  python scripts/generate_user_manual.py --only-new   # 不覆盖已有 docx
  python scripts/generate_user_manual.py --md-only    # 仅生成 Markdown 骨架
"""
from __future__ import annotations

import argparse
import importlib.util
import re
from datetime import date
from pathlib import Path

SCRIPT_DIR = Path(__file__).resolve().parent
WEB_ELE = SCRIPT_DIR.parent
MANUAL_ROOT = WEB_ELE / "docs" / "manual"
WORD_ROOT = MANUAL_ROOT / "word"
MD_ROOT = MANUAL_ROOT / "md"

# 侧栏目录（种子 display_name）→ 手册分册文件夹
DOMAIN_FOLDERS: dict[str, str] = {
    "一级功能（无上级目录）": "01-临床工作站",
    "系统管理": "12-系统管理",
    "基础数据": "07-基础数据",
    "收费工作站": "04-收费",
    "发药管理": "05-药房",
    "药库单据管理": "06-药库",
    "药房单据管理": "06-药库",
    "科室单据管理": "06-药库",
    "报表管理": "08-报表",
    "报表中心": "08-报表",
    "医保管理": "09-医保",
    "财务管理": "11-财务",
    "病案管理": "10-病案",
    "配置管理": "07-基础数据",
    "统一预约": "plugins/booking",
    "健康体检": "plugins/peis",
}

BUNDLE_FOLDER: dict[str, str] = {
    "PEIS": "plugins/peis",
    "预约 Booking": "plugins/booking",
    "电子发票": "plugins/einvoice",
    "码上放心": "plugins/msfx",
    "Campus": "plugins/campus",
    "银联": "plugins/unionpay",
}

INTRO_PAGES = [
    {
        "display": "登录",
        "path": "/auth/login",
        "folder": "00-入门",
        "menu_path": "认证 > 登录",
        "roles": "全体用户",
        "bundle": "入门",
    },
    {
        "display": "界面与页签",
        "path": "/",
        "folder": "00-入门",
        "menu_path": "（登录后全局）",
        "roles": "全体用户",
        "bundle": "入门",
    },
    {
        "display": "个人中心",
        "path": "/profile",
        "folder": "00-入门",
        "menu_path": "用户菜单 > 个人中心",
        "roles": "全体用户",
        "bundle": "入门",
    },
]

SUPPLEMENT_PAGES = [
    {
        "display": "病案详情",
        "path": "/mrms/homepage/detail",
        "folder": "10-病案",
        "menu_path": "病案首页 > 列表进入",
        "roles": "病案、医生",
        "bundle": "附属",
    },
    {
        "display": "结算清单预览",
        "path": "/mrms/settle-list",
        "folder": "10-病案",
        "menu_path": "病案相关入口",
        "roles": "病案、收费",
        "bundle": "附属",
    },
    {
        "display": "叫号大屏",
        "path": "/booking/queue-display",
        "folder": "plugins/booking",
        "menu_path": "（独立全屏地址）",
        "roles": "预约、导诊",
        "bundle": "附属",
    },
]


def load_menu_seeds_module():
    spec = importlib.util.spec_from_file_location(
        "zxplat_menu_seeds", SCRIPT_DIR / "_extract_menu_toc.py"
    )
    mod = importlib.util.module_from_spec(spec)
    assert spec.loader
    spec.loader.exec_module(mod)
    return mod


def safe_filename(title: str, max_len: int = 60) -> str:
    name = re.sub(r'[<>:"/\\|?*]', "_", title.strip())
    name = re.sub(r"\s+", " ", name)
    return name[:max_len] or "未命名"


def folder_for_entry(entry: dict, seeds_mod, by_id: dict[str, dict]) -> str:
    bundle = entry.get("bundle", "HIS 核心")
    if bundle in ("入门", "附属"):
        return entry["folder"]
    if bundle != "HIS 核心":
        return BUNDLE_FOLDER.get(bundle, "plugins/other")
    if entry.get("folder"):
        return entry["folder"]
    rd = seeds_mod.root_directory(entry, by_id)
    if rd and rd["display"] in DOMAIN_FOLDERS:
        return DOMAIN_FOLDERS[rd["display"]]
    if rd:
        return f"90-{safe_filename(rd['display'], 30)}"
    return DOMAIN_FOLDERS["一级功能（无上级目录）"]


def menu_path_label(entry: dict, seeds_mod, by_id: dict[str, dict]) -> str:
    parts: list[str] = []
    cur = entry
    chain: list[str] = []
    while cur:
        if cur.get("display"):
            chain.append(cur["display"])
        pid = cur.get("parent")
        if not pid:
            break
        cur = by_id.get(pid)
    for name in reversed(chain):
        parts.append(name)
    if entry.get("menu_path"):
        return entry["menu_path"]
    return " > ".join(parts) if parts else "（见侧栏菜单）"


def build_page_docx(doc, entry: dict, menu_path: str):
    from docx.enum.text import WD_PARAGRAPH_ALIGNMENT
    from docx.shared import Pt, RGBColor

    title = entry["display"]
    p = doc.add_paragraph()
    run = p.add_run(title)
    run.bold = True
    run.font.size = Pt(22)

    meta = doc.add_paragraph()
    meta_run = meta.add_run(
        f"路由：{entry['path']}\n"
        f"菜单：{menu_path}\n"
        f"适用角色：{entry.get('roles', '（待填写）')}\n"
        f"模块：{entry.get('bundle', '')}\n"
        f"状态：draft · 生成日期：{date.today().isoformat()}"
    )
    meta_run.font.size = Pt(9)
    meta_run.font.color.rgb = RGBColor(0x66, 0x66, 0x66)

    sections = [
        "适用场景",
        "入口",
        "界面说明",
        "操作步骤",
        "规则与提示",
        "常见问题",
        "相关页面",
    ]
    for sec in sections:
        doc.add_heading(sec, level=1)
        doc.add_paragraph("（请在此填写内容；可插入截图。）")

    footer = doc.sections[0].footer.paragraphs[0]
    footer.text = f"ZXPlat 用户手册 · {title}"
    footer.alignment = WD_PARAGRAPH_ALIGNMENT.CENTER


def build_index_docx(rows: list[dict], out_path: Path):
    from docx import Document
    from docx.enum.text import WD_PARAGRAPH_ALIGNMENT

    doc = Document()
    doc.add_heading("ZXPlat web-ele 用户手册索引", level=0)
    doc.add_paragraph(
        f"共 {len(rows)} 个页面文件。单页手册位于 word/ 目录，按业务分文件夹存放。"
        f"重新生成骨架请运行：python scripts/generate_user_manual.py --only-new"
    )

    table = doc.add_table(rows=1, cols=5)
    table.style = "Table Grid"
    hdr = table.rows[0].cells
    hdr[0].text = "序号"
    hdr[1].text = "模块"
    hdr[2].text = "页面名称"
    hdr[3].text = "路由"
    hdr[4].text = "Word 文件"

    for i, row in enumerate(rows, 1):
        cells = table.add_row().cells
        cells[0].text = str(i)
        cells[1].text = row["folder"]
        cells[2].text = row["display"]
        cells[3].text = row["path"]
        cells[4].text = row["rel_docx"]

    doc.add_paragraph("")
    doc.add_paragraph("修订记录").runs[0].bold = True
    t2 = doc.add_table(rows=2, cols=4)
    t2.style = "Table Grid"
    h = t2.rows[0].cells
    h[0].text, h[1].text, h[2].text, h[3].text = "版本", "日期", "修订人", "说明"
    t2.rows[1].cells[0].text = "0.1"

    doc.sections[0].footer.paragraphs[0].text = "ZXPlat 用户手册 · 总索引"
    doc.sections[0].footer.paragraphs[0].alignment = WD_PARAGRAPH_ALIGNMENT.CENTER
    doc.save(out_path)


def write_md_skeleton(path: Path, entry: dict, menu_path: str):
    path.parent.mkdir(parents=True, exist_ok=True)
    content = f"""---
title: {entry['display']}
route: {entry['path']}
roles: （待填写）
bundle: {entry.get('bundle', '')}
status: draft
---

# {entry['display']}

> 路由：`{entry['path']}` · 菜单：{menu_path}

## 适用场景

（请填写）

## 入口

## 界面说明

## 操作步骤

## 规则与提示

## 常见问题

| 现象 | 处理 |
|------|------|

## 相关页面

"""
    path.write_text(content, encoding="utf-8")


def collect_catalog(seeds_mod) -> tuple[list[dict], dict[str, dict]]:
    all_rows: list[dict] = []
    by_bundle: dict[str, list[dict]] = {}
    for label, fp in seeds_mod.FILES:
        if not fp.exists():
            continue
        rows = seeds_mod.load_file(label, fp)
        by_bundle[label] = rows
        all_rows.extend(rows)

    by_id: dict[str, dict] = {}
    for r in all_rows:
        by_id[r["id"]] = r

    menus = seeds_mod.unique_menus(
        [r for r in all_rows if r["mtype"] == "menu"]
    )
    for m in menus:
        m.setdefault("roles", "（待填写）")
        m.setdefault("menu_path", "")

    extras = [{**p} for p in INTRO_PAGES + SUPPLEMENT_PAGES]
    catalog = extras + menus
    catalog.sort(key=lambda x: (folder_for_entry(x, seeds_mod, by_id), x["display"]))
    return catalog, by_id


def main():
    parser = argparse.ArgumentParser(description="生成 web-ele 用户手册 Word/Markdown 骨架")
    parser.add_argument(
        "--only-new",
        action="store_true",
        help="已存在的 docx/md 不覆盖",
    )
    parser.add_argument(
        "--md-only",
        action="store_true",
        help="只生成 Markdown，不生成 Word",
    )
    args = parser.parse_args()

    seeds_mod = load_menu_seeds_module()
    catalog, by_id = collect_catalog(seeds_mod)

    try:
        from docx import Document
    except ImportError:
        if not args.md_only:
            raise SystemExit(
                "未安装 python-docx。请执行：pip install -r scripts/requirements-manual.txt\n"
                "或加参数 --md-only 仅生成 Markdown。"
            )
        Document = None  # type: ignore

    index_rows: list[dict] = []
    md_written = md_skipped = docx_written = docx_skipped = 0

    for entry in catalog:
        folder = folder_for_entry(entry, seeds_mod, by_id)
        fname = safe_filename(entry["display"]) + ".docx"
        word_dir = WORD_ROOT / folder
        md_dir = MD_ROOT / folder
        word_path = word_dir / fname
        md_path = md_dir / (safe_filename(entry["display"]) + ".md")
        menu_path = menu_path_label(entry, seeds_mod, by_id)
        rel_docx = str(word_path.relative_to(MANUAL_ROOT)).replace("\\", "/")

        index_rows.append(
            {
                "display": entry["display"],
                "path": entry["path"],
                "folder": folder,
                "rel_docx": rel_docx,
            }
        )

        if args.only_new and md_path.exists():
            md_skipped += 1
        else:
            write_md_skeleton(md_path, entry, menu_path)
            md_written += 1

        if args.md_only:
            continue

        if args.only_new and word_path.exists():
            docx_skipped += 1
            continue

        word_dir.mkdir(parents=True, exist_ok=True)
        doc = Document()
        build_page_docx(doc, entry, menu_path)
        doc.save(word_path)
        docx_written += 1

    if not args.md_only and Document is not None:
        WORD_ROOT.mkdir(parents=True, exist_ok=True)
        build_index_docx(index_rows, WORD_ROOT / "00-用户手册索引.docx")

    readme = MANUAL_ROOT / "README.md"
    readme.write_text(
        f"""# ZXPlat web-ele 用户手册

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
python scripts/generate_user_manual.py --only-new
```

- 不加 `--only-new` 会**覆盖**已有 docx/md 骨架正文（仅保留自动生成段落）。
- 院方在 Word 中改字后，建议以 `word/` 为院点终稿，勿对同一文件再全量覆盖。

## 统计

当前索引页数：**{len(index_rows)}**（含入门 3 页 + 附属页 + 菜单种子去重后菜单页）。

## 院点裁剪

未开通的插件可删除 `word/plugins/` 下对应子目录，或重新生成前在 `_extract_menu_toc.py` 的 `FILES` 中注释插件 SQL。

""",
        encoding="utf-8",
    )

    tpl_dir = MANUAL_ROOT / "_templates"
    tpl_dir.mkdir(parents=True, exist_ok=True)
    (tpl_dir / "单页结构说明.md").write_text(
        """# 单页手册编写约定

1. **适用场景**：1～2 句话。
2. **操作步骤**：按编号写；工作站多 Tab 用二级标题。
3. **截图**：插入 Word 图片，宽度约 14cm；图下注明区域编号。
4. **常见问题**：用表格（现象 | 处理）。
5. **相关页面**：只写链接/文件名，不复制大段正文。

页眉页脚已在生成脚本中设置，可在 Word「样式」中统一改字体。
""",
        encoding="utf-8",
    )

    print(f"Manual root: {MANUAL_ROOT}")
    print(f"Pages indexed: {len(index_rows)}")
    print(f"md: wrote {md_written}, skipped {md_skipped}")
    if not args.md_only:
        print(f"docx: wrote {docx_written}, skipped {docx_skipped}")


if __name__ == "__main__":
    main()
