"""
根据菜单 + 前端 views/api + 后端 Java 控制器，填充 PRD 与用户手册 Markdown，并同步 Word。

  python scripts/enrich_product_docs.py
  python scripts/enrich_product_docs.py --skip-docx
"""
from __future__ import annotations

import argparse
import importlib.util
import re
import subprocess
from datetime import date
from pathlib import Path

SCRIPT_DIR = Path(__file__).resolve().parent
WEB_ELE = SCRIPT_DIR.parent
SRC = WEB_ELE / "src"
PRODUCT_ROOT = Path(r"D:/workspace/product")
ZXPLAT = PRODUCT_ROOT / "ZXPlat"

PRD_ROOT = WEB_ELE / "docs" / "prd"
PRD_PAGES = PRD_ROOT / "pages"
MANUAL_MD = WEB_ELE / "docs" / "manual" / "md"
MANUAL_WORD = WEB_ELE / "docs" / "manual" / "word"
PRODUCT_HUB = WEB_ELE / "docs" / "product"

DOMAIN_DOC_LINKS: dict[str, str] = {
    "/outpatient/charge/register": "ZXPlat/docs/领域/专题/需求/门诊挂号-业务需求文档.md",
    "/outpatient/doctor-station": "ZXPlat/docs/领域/专题/需求/001中西医处方开立-分方规则（门诊-住院）.md",
    "/inpatient/doctor-station": "ZXPlat/docs/领域/专题/需求/001中西医处方开立-分方规则（门诊-住院）.md",
    "/medical-tech/workstation": "ZXPlat/docs/领域/专题/设计决策/DD-医技工作站-模块索引-2026-09.md",
}

INTRO_COPY: dict[str, str] = {
    "登录": "使用院方分配的账号密码登录；登录成功后按角色加载侧栏菜单与数据权限。",
    "界面与页签": "顶栏为全局操作区；左侧为业务菜单；中部为多页签工作区，可同时打开多个业务页面。",
    "个人中心": "查看与维护个人信息、修改登录密码（若院方开放）。",
}


def load_generate_manual():
    spec = importlib.util.spec_from_file_location(
        "gen_manual", SCRIPT_DIR / "generate_user_manual.py"
    )
    mod = importlib.util.module_from_spec(spec)
    assert spec.loader
    spec.loader.exec_module(mod)
    return mod


def component_to_vue(component: str) -> Path | None:
    if not component:
        return None
    c = component.strip().lstrip("/")
    if c.startswith("_core/"):
        p = SRC / "views" / "_core" / c[len("_core/") :]
    elif c.startswith("chs/") or component.startswith("/chs"):
        rel = c.replace("chs/", "") if c.startswith("chs/") else c
        p = SRC / "chs" / rel
    else:
        p = SRC / "views" / c
    if not p.suffix:
        p = Path(str(p) + ".vue")
    if p.exists():
        return p
    if p.name == "index.vue" and p.parent.exists():
        return p
    alt = SRC / "views" / (c + ".vue")
    return alt if alt.exists() else None


def scan_api_imports(root: Path, max_depth: int = 5) -> set[str]:
    mods: set[str] = set()
    if not root or not root.exists():
        return mods
    base = root.parent if root.is_file() else root
    for f in base.rglob("*"):
        if f.suffix not in (".vue", ".ts", ".tsx"):
            continue
        try:
            rel = f.relative_to(base)
        except ValueError:
            continue
        if len(rel.parts) > max_depth:
            continue
        try:
            text = f.read_text(encoding="utf-8")
        except OSError:
            continue
        for m in re.finditer(r"from\s+['\"]#/api/([^'\"]+)['\"]", text):
            mods.add(m.group(1).replace(".ts", ""))
    return mods


def api_file_path(mod: str) -> Path | None:
    mod = mod.replace(".ts", "")
    candidates = [
        SRC / "api" / f"{mod}.ts",
        SRC / "api" / mod / "index.ts",
    ]
    parts = mod.split("/")
    if len(parts) > 1:
        candidates.append(SRC / "api" / f"{parts[0]}/{parts[-1]}.ts")
    for c in candidates:
        if c.exists():
            return c
    return None


def parse_api_file(path: Path) -> tuple[str, list[tuple[str, str, str]]]:
    text = path.read_text(encoding="utf-8", errors="ignore")
    header_m = re.search(r"^/\*\*(.+?)\*/", text, re.DOTALL)
    header = re.sub(r"\s*\n\s*\*", " ", header_m.group(1)).strip() if header_m else ""
    endpoints: list[tuple[str, str, str]] = []
    pattern = re.compile(
        r"/\*\*(.+?)\*/\s*export\s+(?:async\s+)?function\s+(\w+)\s*\([^)]*\)[^{]*?"
        r"\.(?:post|get|put|delete)(?:<[^>]*>)?\(\s*['\"]([^'\"]+)['\"]",
        re.DOTALL,
    )
    for m in pattern.finditer(text):
        desc = m.group(1).strip().split("\n")[0].strip().lstrip("* ").strip()
        endpoints.append((desc, m.group(2), m.group(3)))
    if not endpoints:
        for m in re.finditer(
            r"\.(?:post|get|put|delete)(?:<[^>]*>)?\(\s*['\"]([^'\"]+)['\"]",
            text,
        ):
            endpoints.append(("", "", m.group(1)))
    return header, endpoints


def backend_search(api_path: str, limit: int = 8) -> list[str]:
    """在 ZXPlat Java 代码中查找 API 路径或段名。"""
    seg = api_path.strip("/").split("/")[0] if api_path else ""
    if not seg or not ZXPLAT.exists():
        return []
    try:
        r = subprocess.run(
            [
                "rg",
                "-l",
                seg,
                "--glob",
                "*.java",
                str(ZXPLAT / "zxplat-core"),
                str(ZXPLAT / "zxplat-plugin"),
            ],
            capture_output=True,
            text=True,
            timeout=30,
            encoding="utf-8",
            errors="ignore",
        )
    except (FileNotFoundError, subprocess.TimeoutExpired):
        return []
    lines = [ln.strip() for ln in r.stdout.splitlines() if ln.strip()]
    return lines[:limit]


def list_vue_tree(entry: Path) -> list[str]:
    base = entry.parent if entry.is_file() else entry
    files: list[str] = []
    for f in sorted(base.rglob("*.vue"))[:40]:
        try:
            files.append(str(f.relative_to(SRC)).replace("\\", "/"))
        except ValueError:
            pass
    if entry.is_file() and str(entry.relative_to(SRC)).replace("\\", "/") not in files:
        files.insert(0, str(entry.relative_to(SRC)).replace("\\", "/"))
    return files[:25]


def build_page_doc(
    entry: dict, manual_mod, seeds_mod, by_id: dict, with_backend: bool
) -> str:
    title = entry["display"]
    path = entry["path"]
    component = entry.get("component", "")
    menu_path = manual_mod.menu_path_label(entry, seeds_mod, by_id)
    folder = manual_mod.folder_for_entry(entry, seeds_mod, by_id)

    vue = component_to_vue(component) if component else None
    if not vue and path.startswith("/auth"):
        vue = SRC / "views" / "_core" / "authentication" / "login.vue"
    if not vue and path == "/profile":
        vue = SRC / "views" / "_core" / "profile" / "index.vue"

    api_mods = scan_api_imports(vue) if vue else set()
    api_sections: list[str] = []
    all_endpoints: list[tuple[str, str, str, str]] = []
    for mod in sorted(api_mods):
        af = api_file_path(mod)
        if not af:
            continue
        header, eps = parse_api_file(af)
        api_sections.append(f"- `{mod}` — {header or af.name}")
        for desc, fn, url in eps:
            all_endpoints.append((mod, desc, fn, url))

    backend_hits: list[str] = []
    if with_backend and all_endpoints:
        url = all_endpoints[0][3]
        backend_hits = backend_search(url)

    vue_files = list_vue_tree(vue) if vue else []
    scenario = INTRO_COPY.get(title, "")
    if not scenario and entry.get("bundle") == "HIS 核心":
        scenario = f"本页对应菜单「{title}」，供授权角色在「{menu_path}」下开展日常业务。"
    if not scenario:
        scenario = f"完成「{title}」相关业务处理（详见下方接口与界面文件）。"

    domain_link = DOMAIN_DOC_LINKS.get(path.rstrip("/").split(":")[0])
    if path.endswith("/"):
        domain_link = DOMAIN_DOC_LINKS.get(path.rstrip("/"))

    lines = [
        "---",
        f"title: {title}",
        f"route: {path}",
        f"folder: {folder}",
        f"status: auto-generated",
        f"generated: {date.today().isoformat()}",
        "---",
        "",
        f"# {title}",
        "",
        f"> **路由** `{path}` · **菜单** {menu_path} · **组件** `{component or '—'}`",
        "",
        "## 适用场景",
        "",
        scenario,
        "",
        "## 入口",
        "",
        f"- 侧栏菜单：{menu_path}",
        f"- 系统路径：`{path}`",
        "",
        "## 界面与前端实现",
        "",
    ]
    if vue_files:
        lines.append("主要前端文件（节选）：")
        lines.append("")
        for vf in vue_files:
            lines.append(f"- `src/{vf}`")
    else:
        lines.append("（未解析到入口 Vue，请检查菜单 `component` 配置。）")
    lines.append("")
    if api_sections:
        lines.append("引用的 API 模块：")
        lines.append("")
        lines.extend(api_sections)
        lines.append("")

    lines.extend(["## 操作步骤（待业务补充）", ""])
    if title == "登录":
        lines.extend(
            [
                "1. 打开系统地址，进入登录页。",
                "2. 输入用户名、密码，点击登录。",
                "3. 若院方启用 UKey/二次验证，按界面提示完成。",
                "",
            ]
        )
    else:
        lines.append("1. 从菜单进入本页。")
        lines.append("2. 按界面查询条件检索业务数据。")
        lines.append("3. 在列表或表单中执行新增/修改/提交/打印等操作（以界面按钮为准）。")
        lines.append("")

    lines.extend(["## 规则与提示", "", "（请由产品/实施根据院方制度补充医保、打印、审批等规则。）", ""])

    if all_endpoints:
        lines.extend(["## 接口清单（前端 → 后端）", ""])
        lines.append("| 说明 | 前端方法 | HTTP 路径 | API 模块 |")
        lines.append("|------|----------|-----------|----------|")
        for mod, desc, fn, url in all_endpoints[:60]:
            d = desc or "—"
            lines.append(f"| {d} | `{fn or '—'}` | `{url}` | `{mod}` |")
        if len(all_endpoints) > 60:
            lines.append(f"| … | 共 {len(all_endpoints)} 条，已截断 | | |")
        lines.append("")

    if backend_hits:
        lines.extend(["## 后端实现（检索命中，节选）", ""])
        for hit in backend_hits[:8]:
            rel = Path(hit).as_posix()
            if "ZXPlat" in rel:
                rel = rel.split("ZXPlat/", 1)[-1]
            lines.append(f"- `ZXPlat/{rel}`")
        lines.append("")

    lines.extend(["## 常见问题", "", "| 现象 | 处理 |", "|------|------|", "| 无菜单入口 | 联系信息科分配角色权限 |", "| 操作按钮灰色 | 检查数据状态或审批流程 |", ""])

    lines.extend(["## 相关文档", ""])
    if domain_link:
        rel = f"../../../../ZXPlat/{domain_link.replace('ZXPlat/', '')}"
        lines.append(f"- [{Path(domain_link).name}]({rel})")
    lines.append(f"- [PRD 总目录](../PRD-目录.md)")
    lines.append(f"- [用户手册索引](../manual/README.md)")
    lines.append("")

    return "\n".join(lines)


def build_prd_page(entry: dict, body: str) -> str:
    title = entry["display"]
    path = entry["path"]
    prd = [
        f"# PRD：{title}",
        "",
        f"> 路由 `{path}` · 自动生成于 {date.today().isoformat()}",
        "",
        "## 1. 背景与目标",
        "",
        f"为 **{title}** 提供可验收的产品行为说明；技术实现见下文与代码引用。",
        "",
        "## 2. 用户与权限",
        "",
        "- **目标用户**：（待填写角色）",
        f"- **菜单入口**：`{path}`",
        "",
        "## 3. 功能范围",
        "",
        "### 3.1 必须实现（从代码归纳）",
        "",
        "以下接口为当前前端页面已引用的能力，产品验收时应覆盖主流程：",
        "",
    ]
    in_api = False
    for line in body.splitlines():
        if line.startswith("## 接口清单"):
            in_api = True
            continue
        if in_api and line.startswith("## "):
            break
        if in_api and line.startswith("|") and "HTTP 路径" not in line and "---" not in line:
            prd.append(line)
    prd.extend(
        [
            "",
            "### 3.2 不在范围 / 待确认",
            "",
            "- （产品补充）",
            "",
            "## 4. 交互与流程",
            "",
            "（从用户手册「操作步骤」同步完善）",
            "",
            "## 5. 非功能需求",
            "",
            "- 审计、权限、性能、打印、医保等院点差异项",
            "",
            "## 6. 验收标准",
            "",
            "- [ ] 授权用户可访问菜单并完成主流程",
            "- [ ] 主流程接口调用成功且与列表/单据状态一致",
            "- [ ] 异常提示符合产品文案",
            "",
            "## 7. 实现映射",
            "",
        ]
    )
    for line in body.splitlines():
        if line.startswith("- `src/"):
            prd.append(line)
    prd.append("")
    return "\n".join(prd)


def md_to_docx_simple(md_text: str, docx_path: Path):
    from docx import Document
    from docx.shared import Pt

    doc = Document()
    in_yaml = False
    for line in md_text.splitlines():
        if line.strip() == "---":
            in_yaml = not in_yaml
            continue
        if in_yaml:
            continue
        if line.startswith("# "):
            p = doc.add_heading(line[2:].strip(), level=0)
            continue
        if line.startswith("## "):
            doc.add_heading(line[3:].strip(), level=1)
            continue
        if line.startswith("### "):
            doc.add_heading(line[4:].strip(), level=2)
            continue
        if line.startswith("|") and "---" in line:
            continue
        if line.startswith("|"):
            doc.add_paragraph(line)
            continue
        if line.startswith("> "):
            p = doc.add_paragraph(line[2:])
            p.runs[0].italic = True
            continue
        if line.strip() == "":
            continue
        if line.startswith("- "):
            doc.add_paragraph(line[2:], style="List Bullet")
            continue
        if re.match(r"^\d+\.\s", line):
            doc.add_paragraph(re.sub(r"^\d+\.\s", "", line), style="List Number")
            continue
        doc.add_paragraph(line)

    docx_path.parent.mkdir(parents=True, exist_ok=True)
    doc.save(docx_path)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--skip-docx", action="store_true")
    parser.add_argument(
        "--with-backend",
        action="store_true",
        help="检索 ZXPlat Java 命中（较慢）",
    )
    parser.add_argument("--limit", type=int, default=0, help="仅处理前 N 页（调试）")
    args = parser.parse_args()

    manual_mod = load_generate_manual()
    spec = importlib.util.spec_from_file_location("s", SCRIPT_DIR / "_extract_menu_toc.py")
    seeds_mod = importlib.util.module_from_spec(spec)
    assert spec.loader
    spec.loader.exec_module(seeds_mod)

    catalog, by_id = manual_mod.collect_catalog(seeds_mod)
    if args.limit:
        catalog = catalog[: args.limit]

    PRD_PAGES.mkdir(parents=True, exist_ok=True)
    PRODUCT_HUB.mkdir(parents=True, exist_ok=True)

    prd_index: list[str] = ["# PRD 分页面文档", "", f"生成日期：{date.today().isoformat()}", ""]
    n = 0
    for entry in catalog:
        n += 1
        body = build_page_doc(entry, manual_mod, seeds_mod, by_id, args.with_backend)
        folder = manual_mod.folder_for_entry(entry, seeds_mod, by_id)
        fname = manual_mod.safe_filename(entry["display"])

        md_manual = MANUAL_MD / folder / f"{fname}.md"
        md_manual.parent.mkdir(parents=True, exist_ok=True)
        md_manual.write_text(body, encoding="utf-8")

        prd_folder = PRD_PAGES / folder
        prd_folder.mkdir(parents=True, exist_ok=True)
        prd_path = prd_folder / f"{fname}.md"
        prd_path.write_text(build_prd_page(entry, body), encoding="utf-8")

        rel = prd_path.relative_to(PRD_ROOT).as_posix()
        prd_index.append(f"- [{entry['display']}](pages/{rel}) — `{entry['path']}`")

        if not args.skip_docx:
            docx_path = MANUAL_WORD / folder / f"{fname}.docx"
            md_to_docx_simple(body, docx_path)

    prd_index_path = PRD_ROOT / "README.md"
    prd_index_path.write_text("\n".join(prd_index), encoding="utf-8")

    PRODUCT_HUB.joinpath("README.md").write_text(
        f"""# ZXPlat web-ele 产品文档中心

| 文档 | 路径 | 说明 |
|------|------|------|
| PRD 目录（纲要） | [PRD-目录.md](../PRD-目录.md) | 产品需求结构纲要 |
| PRD 分页 | [prd/README.md](../prd/README.md) | **{n}** 个页面，含接口与代码映射 |
| 用户手册 Word | [manual/word/](../manual/word/) | 与 `manual/md` 同步，院方可改 docx |
| 用户手册说明 | [manual/README.md](../manual/README.md) | 生成与维护命令 |
| 领域/后端详设 | `ZXPlat/docs/领域/` | 专题需求与设计决策 |

## 重新生成（研发）

```bash
cd apps/web-ele
pip install -r scripts/requirements-manual.txt
python scripts/enrich_product_docs.py
```

加 `--skip-docx` 仅更新 Markdown。菜单变更后先 `python scripts/generate_user_manual.py --only-new` 再 enrich。

## 说明

- 正文由代码扫描自动生成：**API 路径、Vue 入口、Java 命中文件**；业务规则、文案、截图需产品/实施在 Word 或 md 中补充。
- 带有专题需求文档的页面已在「相关文档」中链接至 `ZXPlat/docs`。
""",
        encoding="utf-8",
    )

    print(f"Enriched {n} pages -> {MANUAL_MD}, {PRD_PAGES}")
    if not args.skip_docx:
        print(f"Synced docx under {MANUAL_WORD}")


if __name__ == "__main__":
    main()
