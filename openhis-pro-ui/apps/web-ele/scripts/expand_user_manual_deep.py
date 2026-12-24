"""
对全量用户手册目录做「深度扩写」：扫描 Vue 界面元素 + 领域文档摘录，生成培训手册式正文。

  python scripts/expand_user_manual_deep.py
  python scripts/expand_user_manual_deep.py --skip-docx
  python scripts/expand_user_manual_deep.py --limit 5
"""
from __future__ import annotations

import argparse
import importlib.util
import re
from dataclasses import dataclass, field
from datetime import date
from pathlib import Path

SCRIPT_DIR = Path(__file__).resolve().parent

# 复用 enrich 中的路径、API、Word 转换
_spec = importlib.util.spec_from_file_location("enrich", SCRIPT_DIR / "enrich_product_docs.py")
_enrich = importlib.util.module_from_spec(_spec)
assert _spec.loader
_spec.loader.exec_module(_enrich)

WEB_ELE = _enrich.WEB_ELE
SRC = _enrich.SRC
ZXPLAT = _enrich.ZXPLAT
MANUAL_MD = _enrich.MANUAL_MD
MANUAL_WORD = _enrich.MANUAL_WORD
DOMAIN_DOC_LINKS = _enrich.DOMAIN_DOC_LINKS
INTRO_COPY = _enrich.INTRO_COPY
component_to_vue = _enrich.component_to_vue
scan_api_imports = _enrich.scan_api_imports
api_file_path = _enrich.api_file_path
parse_api_file = _enrich.parse_api_file
md_to_docx_simple = _enrich.md_to_docx_simple
load_generate_manual = _enrich.load_generate_manual

WORKSTATION_PATH_MARKERS = (
    "doctor-station",
    "nurse-station",
    "charge/register",
    "medical-tech/workstation",
    "pharmacy/workstation",
)
WORKSTATION_TITLE_MARKERS = ("工作站", "诊台", "医生站", "护士站")

API_APPENDIX_LIMIT = 20
DOMAIN_EXCERPT_MAX_CHARS = 1200


@dataclass
class UiSignals:
    buttons: list[str] = field(default_factory=list)
    form_labels: list[str] = field(default_factory=list)
    columns: list[str] = field(default_factory=list)
    tabs: list[str] = field(default_factory=list)
    dialogs: list[str] = field(default_factory=list)
    hints: list[str] = field(default_factory=list)
    rules: list[str] = field(default_factory=list)

    def merge(self, other: UiSignals) -> None:
        for attr in (
            "buttons",
            "form_labels",
            "columns",
            "tabs",
            "dialogs",
            "hints",
            "rules",
        ):
            dst = getattr(self, attr)
            for item in getattr(other, attr):
                if item and item not in dst:
                    dst.append(item)


def _is_ui_label(text: str) -> bool:
    text = text.strip()
    if not text or text in ("操作", "序号"):
        return False
    if re.match(r"^[a-z][a-zA-Z0-9]*$", text):
        return False
    if "{{" in text or "@" in text or "click" in text.lower():
        return False
    if len(text) > 40:
        return False
    return bool(re.search(r"[\u4e00-\u9fff]", text)) or text in (
        "OK",
        "Cancel",
    )


def _dedupe_keep_order(items: list[str], max_n: int = 0) -> list[str]:
    seen: set[str] = set()
    out: list[str] = []
    for x in items:
        x = x.strip()
        if not x or x in seen:
            continue
        seen.add(x)
        out.append(x)
        if max_n and len(out) >= max_n:
            break
    return out


def collect_vue_files(entry: Path | None, max_files: int = 40) -> list[Path]:
    if not entry or not entry.exists():
        return []
    base = entry.parent if entry.is_file() else entry
    files = sorted(base.rglob("*.vue"))
    if entry.is_file() and entry not in files:
        files.insert(0, entry)
    return files[:max_files]


def scan_vue_text(text: str) -> UiSignals:
    sig = UiSignals()
    # 按钮文案
    for m in re.finditer(
        r"<ElButton[^>]*>\s*([^<{\n]+?)\s*</ElButton>",
        text,
        re.IGNORECASE,
    ):
        t = m.group(1).strip()
        if _is_ui_label(t):
            sig.buttons.append(t)
    for m in re.finditer(
        r"<el-button[^>]*>\s*([^<{\n]+?)\s*</el-button>",
        text,
        re.IGNORECASE,
    ):
        t = m.group(1).strip()
        if _is_ui_label(t):
            sig.buttons.append(t)
    for m in re.finditer(r'label:\s*["\']([^"\']+)["\']', text):
        label = m.group(1).strip()
        if not _is_ui_label(label) and label not in ("操作", "序号"):
            continue
        ctx = text[max(0, m.start() - 220) : m.start()]
        if "formItems" in ctx or "FormItemConfig" in ctx or "placeholder" in ctx:
            sig.form_labels.append(label)
        elif label in ("操作", "序号") or "tableColumns" in ctx or "TableColumn" in ctx:
            sig.columns.append(label)
        elif _is_ui_label(label):
            sig.columns.append(label)
    for m in re.finditer(
        r'<el-form-item[^>]*\slabel=["\']([^"\']+)["\']',
        text,
        re.IGNORECASE,
    ):
        sig.form_labels.append(m.group(1).strip())
    for m in re.finditer(
        r'<ElFormItem[^>]*\slabel=["\']([^"\']+)["\']',
        text,
        re.IGNORECASE,
    ):
        sig.form_labels.append(m.group(1).strip())
    for m in re.finditer(
        r'<ElTabPane[^>]*\slabel=["\']([^"\']+)["\']',
        text,
        re.IGNORECASE,
    ):
        sig.tabs.append(m.group(1).strip())
    for m in re.finditer(
        r'<el-tab-pane[^>]*\slabel=["\']([^"\']+)["\']',
        text,
        re.IGNORECASE,
    ):
        sig.tabs.append(m.group(1).strip())
    for m in re.finditer(
        r'(?:title|modalTitle):\s*["\']([^"\']+)["\']',
        text,
    ):
        sig.dialogs.append(m.group(1).strip())
    for m in re.finditer(
        r'useVbenModal\s*\(\s*\{[^}]*title:\s*["\']([^"\']+)["\']',
        text,
        re.DOTALL,
    ):
        sig.dialogs.append(m.group(1).strip())
    for m in re.finditer(
        r"ElMessageBox\.confirm\s*\(\s*['\"]([^'\"]+)['\"]",
        text,
    ):
        sig.rules.append(f"确认提示：{m.group(1)}")
    for m in re.finditer(
        r"ElMessage\.warning\s*\(\s*['\"]([^'\"]+)['\"]",
        text,
    ):
        sig.rules.append(m.group(1))
    for m in re.finditer(
        r"/\*\*\s*([^*]{8,120}?)\s*\*/",
        text,
    ):
        line = re.sub(r"\s*\n\s*\*", " ", m.group(1)).strip()
        if line and not line.startswith("@"):
            sig.hints.append(line)
    sig.buttons = _dedupe_keep_order(sig.buttons, 25)
    sig.form_labels = _dedupe_keep_order(sig.form_labels, 20)
    sig.columns = _dedupe_keep_order([c for c in sig.columns if c != "操作"], 25)
    sig.tabs = _dedupe_keep_order(sig.tabs, 15)
    sig.dialogs = _dedupe_keep_order(sig.dialogs, 10)
    sig.hints = _dedupe_keep_order(sig.hints, 8)
    sig.rules = _dedupe_keep_order(sig.rules, 12)
    return sig


def scan_view_tree(entry: Path | None) -> UiSignals:
    merged = UiSignals()
    for vf in collect_vue_files(entry):
        try:
            text = vf.read_text(encoding="utf-8", errors="ignore")
        except OSError:
            continue
        merged.merge(scan_vue_text(text))
    return merged


def resolve_domain_link(path: str) -> str | None:
    p = path.rstrip("/").split(":")[0]
    if path.endswith("/"):
        p = path.rstrip("/")
    return DOMAIN_DOC_LINKS.get(p) or DOMAIN_DOC_LINKS.get(path.rstrip("/"))


def extract_domain_excerpt(rel_link: str) -> str:
    """从领域 Markdown 摘取业务背景/机会段落（避开表格与代码块）。"""
    doc_path = ZXPLAT / rel_link.replace("ZXPlat/", "")
    if not doc_path.exists():
        return ""
    try:
        raw = doc_path.read_text(encoding="utf-8", errors="ignore")
    except OSError:
        return ""

    def plain_paragraphs(block: str) -> list[str]:
        out: list[str] = []
        for line in block.splitlines():
            line = line.strip()
            if (
                not line
                or line.startswith("|")
                or line.startswith("```")
                or line.startswith("#")
                or line.startswith(">")
            ):
                continue
            line = re.sub(r"\*\*([^*]+)\*\*", r"\1", line)
            if len(line) >= 20:
                out.append(line)
        return out

    for pat in (
        r"###\s*1\.3[^\n]*\n+(.*?)(?=\n##|\n###\s*2)",
        r"###\s*1\.1[^\n]*\n+(.*?)(?=\n###)",
        r"##\s*1\.[^\n]*业务背景[^\n]*\n+(.*?)(?=\n##\s*2)",
    ):
        m = re.search(pat, raw, re.DOTALL)
        if m:
            paras = plain_paragraphs(m.group(1))
            if paras:
                return " ".join(paras[:2])[:DOMAIN_EXCERPT_MAX_CHARS].strip()
    for line in raw.splitlines():
        line = line.strip()
        if line.startswith("通过**") or ("工作站" in line and len(line) > 40):
            return re.sub(r"\*\*([^*]+)\*\*", r"\1", line)[:DOMAIN_EXCERPT_MAX_CHARS]
    return ""


def is_workstation(entry: dict, path: str, ui: UiSignals) -> bool:
    if any(m in path for m in WORKSTATION_PATH_MARKERS):
        return True
    title = entry.get("display", "")
    if any(m in title for m in WORKSTATION_TITLE_MARKERS):
        return True
    return len(ui.tabs) >= 2


def scenario_paragraph(
    entry: dict, menu_path: str, ui: UiSignals, domain_excerpt: str
) -> str:
    title = entry["display"]
    if title in INTRO_COPY:
        return INTRO_COPY[title]
    parts: list[str] = []
    bundle = entry.get("bundle", "")
    roles = entry.get("roles", "")
    workstation = is_workstation(entry, entry["path"], ui)
    if workstation:
        parts.append(
            f"「{title}」面向临床/业务一线人员，在单一界面通过页签与子面板完成接诊、录入与提交；使用前请确认已分配菜单与数据权限。"
        )
        if domain_excerpt and title[:2] in domain_excerpt:
            parts.append(domain_excerpt)
    elif domain_excerpt:
        parts.append(domain_excerpt)
    if not parts:
        if workstation:
            pass  # already set
        elif bundle and bundle not in ("HIS 核心", "入门", "附属"):
            parts.append(
                f"「{title}」属于 {bundle} 插件能力，供院方在开通模块后由授权人员在「{menu_path}」开展业务。"
            )
        else:
            parts.append(
                f"「{title}」用于日常业务处理，授权用户通过侧栏「{menu_path}」进入本页，完成查询、维护与提交。"
            )
    if roles and roles != "（待填写）":
        parts.append(f"典型使用角色：{roles}。")
    return "".join(parts)


def build_ui_section(ui: UiSignals, title: str, workstation: bool) -> list[str]:
    lines: list[str] = ["## 界面说明", ""]
    n = 1
    if ui.form_labels:
        lines.append(
            f"{n}. **查询/筛选区**：可按「{'」「'.join(ui.form_labels[:8])}」等条件检索；支持清空后重新查询。"
        )
        n += 1
    if ui.columns:
        cols = "、".join(ui.columns[:12])
        if len(ui.columns) > 12:
            cols += " 等"
        lines.append(f"{n}. **数据列表**：列表展示 {cols}；可翻页浏览，部分页面支持多选批量操作。")
        n += 1
    toolbar = [b for b in ui.buttons if b not in ("编辑", "删除", "查看", "详情")]
    row_actions = [b for b in ui.buttons if b in ("编辑", "删除", "查看", "详情", "打印", "导出")]
    if toolbar:
        lines.append(
            f"{n}. **工具栏**：常用操作包括「{'」「'.join(toolbar[:10])}」等（以界面实际显示为准）。"
        )
        n += 1
    if row_actions:
        lines.append(f"{n}. **行内操作**：列表每行可提供「{'」「'.join(row_actions)}」等快捷按钮。")
        n += 1
    if ui.tabs:
        if workstation:
            lines.append(
                f"{n}. **业务页签**：界面按页签划分子流程，主要包括「{'」「'.join(ui.tabs)}」；切换页签不会关闭当前患者/单据上下文（若页面已加载）。"
            )
        else:
            lines.append(
                f"{n}. **页签/分区**：「{'」「'.join(ui.tabs)}」等区域用于分组展示表单或明细。"
            )
        n += 1
    if ui.dialogs:
        lines.append(
            f"{n}. **弹窗**：进行新增/修改时常见弹窗标题为「{'」「'.join(ui.dialogs[:5])}」等。"
        )
        n += 1
    if n == 1:
        lines.append(
            "1. **主工作区**：根据菜单进入后，中部为业务表单或列表；具体字段以现场界面为准。"
        )
    lines.append("")
    return lines


def build_steps(
    title: str, ui: UiSignals, workstation: bool
) -> list[str]:
    lines: list[str] = ["## 操作步骤", ""]
    if title == "登录":
        lines.extend(
            [
                "1. 在浏览器打开院方提供的系统地址，进入登录页。",
                "2. 输入账号、密码，点击「登录」；若启用验证码或 UKey，按提示完成二次校验。",
                "3. 登录成功后系统自动加载侧栏菜单与首页页签。",
                "",
            ]
        )
        return lines
    if title == "界面与页签":
        lines.extend(
            [
                "1. 通过左侧菜单打开业务功能，系统在中部以页签形式展示页面，可同时保留多个页签。",
                "2. 点击页签标题切换页面；点击页签右侧关闭图标可关闭该页（未保存数据时请注意提示）。",
                "3. 顶栏可进行全局操作（如消息、个人中心等，以院方配置为准）。",
                "",
            ]
        )
        return lines
    if title == "个人中心":
        lines.extend(
            [
                "1. 点击右上角用户头像或姓名，进入个人中心。",
                "2. 查看基本信息；若开放「修改密码」，按提示设置新密码并保存。",
                "",
            ]
        )
        return lines

    step = 1
    lines.append(f"{step}. 使用具备权限的账号登录，在侧栏进入「{title}」。")
    step += 1
    if ui.form_labels:
        lines.append(
            f"{step}. 在查询区填写「{'」「'.join(ui.form_labels[:4])}」等条件，点击「查询」或「搜索」刷新列表（若界面为纯表单页，则直接填写主表单）。"
        )
        step += 1
    if workstation and ui.tabs:
        lines.append(f"{step}. 根据当前业务选择页签「{ui.tabs[0]}」开始操作；其他页签用于关联子流程：")
        lines.append("")
        for tab in ui.tabs:
            lines.append(f"   - **{tab}**：在该页签内完成与「{tab}」相关的录入、确认或执行操作。")
        lines.append("")
        step += 1
    else:
        if any(b in ui.buttons for b in ("新增", "新建", "登记")):
            btn = next(
                (b for b in ui.buttons if b in ("新增", "新建", "登记")),
                "新增",
            )
            lines.append(
                f"{step}. 点击「{btn}」打开录入界面，按必填项（带 * 或红色提示）填写后保存。"
            )
            step += 1
        if any(b in ui.buttons for b in ("编辑", "修改")):
            lines.append(f"{step}. 在列表中选择记录，点击「编辑」修改后保存。")
            step += 1
        if any(b in ui.buttons for b in ("提交", "保存", "确定", "审核", "通过")):
            for b in ("提交", "保存", "审核", "通过"):
                if b in ui.buttons:
                    lines.append(
                        f"{step}. 业务填写完成后点击「{b}」；关注成功/失败提示，必要时在列表中核对状态。"
                    )
                    step += 1
                    break
        if any(b in ui.buttons for b in ("打印", "导出")):
            extras = [b for b in ("打印", "导出") if b in ui.buttons]
            lines.append(
                f"{step}. 需要留痕或对外提供材料时，可使用「{'」「'.join(extras)}」（视院方打印机与模板配置而定）。"
            )
            step += 1
    if step <= 3:
        lines.append(
            f"{step}. 按界面按钮完成查询、维护与提交；遇灰色按钮多为当前数据状态不允许该操作。"
        )
    lines.append("")
    return lines


def build_rules(ui: UiSignals, title: str) -> list[str]:
    lines: list[str] = ["## 规则与提示", ""]
    if ui.rules:
        for r in ui.rules[:10]:
            lines.append(f"- {r}")
    else:
        lines.append("- 无权限的菜单或按钮不会显示；若应可见而不可见，请联系信息科核对角色与数据范围。")
    if title.endswith("角色管理"):
        lines.append("- 系统内置角色不可删除；系统管理员角色的菜单权限不可在界面修改。")
    if ui.hints:
        lines.append("")
        lines.append("**界面逻辑说明（摘自实现注释）：**")
        for h in ui.hints[:5]:
            lines.append(f"- {h}")
    lines.append("")
    return lines


def build_faq(ui: UiSignals, title: str) -> list[str]:
    lines: list[str] = ["## 常见问题", "", "| 现象 | 处理 |", "|------|------|"]
    faq_rows = [
        ("侧栏找不到本功能", "确认账号角色已分配菜单权限；刷新页面或重新登录。"),
        ("列表无数据", "放宽查询条件或确认日期范围；检查是否选错院区/科室。"),
        ("按钮灰色不可点", "查看单据状态、审批环节或是否未选中行/患者。"),
        ("保存失败", "查看顶部或弹窗错误提示；核对必填项与医保/库存等业务校验。"),
    ]
    for warn in ui.rules:
        if "不能" in warn or "不可" in warn:
            faq_rows.append((warn[:40], "按提示调整操作或联系管理员。"))
    for row in faq_rows[:8]:
        lines.append(f"| {row[0]} | {row[1]} |")
    lines.append("")
    return lines


def collect_api_rows(vue: Path | None) -> list[tuple[str, str, str, str]]:
    api_mods = scan_api_imports(vue) if vue else set()
    rows: list[tuple[str, str, str, str]] = []
    for mod in sorted(api_mods):
        af = api_file_path(mod)
        if not af:
            continue
        _, eps = parse_api_file(af)
        for desc, fn, url in eps:
            rows.append((mod, desc, fn, url))
    rows.sort(key=lambda r: (0 if r[1] else 1, r[3]))
    return rows


def build_deep_page(
    entry: dict, manual_mod, seeds_mod, by_id: dict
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

    ui = scan_view_tree(vue)
    workstation = is_workstation(entry, path, ui)
    domain_link = resolve_domain_link(path)
    domain_excerpt = extract_domain_excerpt(domain_link) if domain_link else ""
    api_rows = collect_api_rows(vue)

    lines = [
        "---",
        f"title: {title}",
        f"route: {path}",
        f"folder: {folder}",
        f"status: deep-expanded",
        f"generated: {date.today().isoformat()}",
        "---",
        "",
        f"# {title}",
        "",
        f"> **路由** `{path}` · **菜单** {menu_path}",
        "",
        "## 适用场景",
        "",
        scenario_paragraph(entry, menu_path, ui, domain_excerpt),
        "",
        "## 入口",
        "",
        f"- **侧栏菜单**：{menu_path}",
        f"- **系统路径**：`{path}`",
    ]
    if component:
        lines.append(f"- **功能组件**：`{component}`")
    lines.append("")
    lines.extend(build_ui_section(ui, title, workstation))
    lines.extend(build_steps(title, ui, workstation))
    lines.extend(build_rules(ui, title))
    lines.extend(build_faq(ui, title))

    if api_rows:
        lines.extend(["## 附录：接口清单（节选）", ""])
        lines.append(
            f"以下列出本页相关前端接口 **前 {API_APPENDIX_LIMIT} 条**（按说明优先排序），完整清单以代码为准。"
        )
        lines.append("")
        lines.append("| 说明 | 前端方法 | HTTP 路径 | API 模块 |")
        lines.append("|------|----------|-----------|----------|")
        for mod, desc, fn, url in api_rows[:API_APPENDIX_LIMIT]:
            d = desc or "—"
            lines.append(f"| {d} | `{fn or '—'}` | `{url}` | `{mod}` |")
        if len(api_rows) > API_APPENDIX_LIMIT:
            lines.append(f"| … | 共 {len(api_rows)} 条 | 已截断 | |")
        lines.append("")

    lines.extend(["## 相关文档", ""])
    if domain_link:
        rel = f"../../../../ZXPlat/{domain_link.replace('ZXPlat/', '')}"
        lines.append(f"- [{Path(domain_link).name}]({rel})")
    if vue:
        rel_vue = str(vue.relative_to(WEB_ELE)).replace("\\", "/")
        lines.append(f"- 入口实现：`{rel_vue}`")
    lines.append("- [用户手册索引](../README.md)")
    lines.append("")
    return "\n".join(lines)


def main():
    parser = argparse.ArgumentParser(description="深度扩写用户手册（全目录）")
    parser.add_argument("--skip-docx", action="store_true")
    parser.add_argument("--limit", type=int, default=0)
    args = parser.parse_args()

    manual_mod = load_generate_manual()
    spec = importlib.util.spec_from_file_location("s", SCRIPT_DIR / "_extract_menu_toc.py")
    seeds_mod = importlib.util.module_from_spec(spec)
    assert spec.loader
    spec.loader.exec_module(seeds_mod)

    catalog, by_id = manual_mod.collect_catalog(seeds_mod)
    if args.limit:
        catalog = catalog[: args.limit]

    n = 0
    for entry in catalog:
        body = build_deep_page(entry, manual_mod, seeds_mod, by_id)
        folder = manual_mod.folder_for_entry(entry, seeds_mod, by_id)
        fname = manual_mod.safe_filename(entry["display"])
        md_path = MANUAL_MD / folder / f"{fname}.md"
        md_path.parent.mkdir(parents=True, exist_ok=True)
        md_path.write_text(body, encoding="utf-8")
        if not args.skip_docx:
            md_to_docx_simple(body, MANUAL_WORD / folder / f"{fname}.docx")
        n += 1

    print(f"Deep-expanded {n} manual pages -> {MANUAL_MD}")
    if not args.skip_docx:
        print(f"Synced docx -> {MANUAL_WORD}")


if __name__ == "__main__":
    main()
