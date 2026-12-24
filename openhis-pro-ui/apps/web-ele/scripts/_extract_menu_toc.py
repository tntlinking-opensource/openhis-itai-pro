"""Extract zxplat_menus from SQL seeds for PRD TOC."""
import re
from pathlib import Path

ROOT = Path(r"D:/workspace/product/ZXPlat")
FILES = [
    (
        "HIS 核心",
        ROOT
        / "zxplat-core/zxplat-domain/src/main/resources/db/migration/health/V10__seed_platform.sql",
    ),
    (
        "PEIS",
        ROOT
        / "zxplat-plugin/zxplat-module-peis/module-peis-application/src/main/resources/db/migration/peis/V2__seed_platform_menus.sql",
    ),
    (
        "预约 Booking",
        ROOT
        / "zxplat-plugin/zxplat-module-booking/module-booking-application/src/main/resources/db/migration/booking/V2__seed_platform_menus.sql",
    ),
    (
        "电子发票",
        ROOT
        / "zxplat-plugin/zxplat-module-einvoice-boss/module-einv-boss-application/src/main/resources/db/migration/einvoice_boss/V2__seed_platform_menus.sql",
    ),
    (
        "码上放心",
        ROOT
        / "zxplat-plugin/zxplat-module-mashangfangxin/module-msfx-application/src/main/resources/db/migration/msfx/V2__msfx_supplier_map_and_menu.sql",
    ),
    (
        "Campus",
        ROOT
        / "zxplat-plugin/zxplat-module-campus/module-campus-application/src/main/resources/db/migration/campus/V2__seed_nenu_campus_sites.sql",
    ),
    (
        "银联",
        ROOT
        / "zxplat-plugin/zxplat-module-unionpay-bpc/module-bpc-application/src/main/resources/db/migration/unionpay_bpc/V2__seed_platform_menus.sql",
    ),
]

INSERT_RE = re.compile(
    r"INSERT\s+INTO\s+\"?zxplat_menus\"?\s*\([^)]+\)\s*VALUES\s*(.*?)\s*ON\s+CONFLICT",
    re.DOTALL | re.IGNORECASE,
)


def parse_tuple(tuple_sql: str) -> dict | None:
    tuple_sql = tuple_sql.strip()
    if not tuple_sql.startswith("("):
        tuple_sql = "(" + tuple_sql
    if not tuple_sql.endswith(")"):
        tuple_sql = tuple_sql + ")"
    if "'menu'" not in tuple_sql and "'directory'" not in tuple_sql:
        return None
    fields = re.findall(r"'((?:[^'\\]|\\.)*)'", tuple_sql)
    if len(fields) < 8:
        return None
    mtype_idx = next(
        (i for i, f in enumerate(fields) if f in ("menu", "directory")), None
    )
    if mtype_idx is None:
        return None
    id_match = re.match(r"\(\s*(\d+)", tuple_sql)
    unquoted_id = bool(id_match)
    menu_id = id_match.group(1) if id_match else fields[0]

    if unquoted_id:
        display, path, component = fields[2], fields[4], fields[5]
        parent = (
            fields[7]
            if len(fields) > 7 and re.fullmatch(r"\d+", fields[7])
            else None
        )
    else:
        display, path, component = fields[3], fields[5], fields[6]
        parent = (
            fields[8]
            if len(fields) > 8 and re.fullmatch(r"\d+", fields[8])
            else None
        )

    return {
        "id": menu_id,
        "display": display,
        "path": path,
        "component": component,
        "parent": parent,
        "mtype": fields[mtype_idx],
    }


def iter_menu_tuples(text: str):
    for block in INSERT_RE.finditer(text):
        body = block.group(1)
        body = re.sub(r",\s*\r?\n\s*", ", ", body)
        chunks = re.split(r"\)\s*,\s*\(", body)
        for i, chunk in enumerate(chunks):
            chunk = chunk.strip()
            if i == 0:
                chunk = chunk.lstrip("(").rstrip(")").strip()
            else:
                chunk = chunk.rstrip(")").strip()
            yield "(" + chunk + ")"


def load_file(label: str, fp: Path) -> list[dict]:
    text = fp.read_text(encoding="utf-8")
    rows: list[dict] = []
    for tup in iter_menu_tuples(text):
        row = parse_tuple(tup)
        if row:
            row["bundle"] = label
            rows.append(row)
    return rows


def root_directory(r: dict, by_id: dict[str, dict]) -> dict | None:
    cur = r
    last_dir = None
    while cur.get("parent"):
        p = by_id.get(cur["parent"])
        if not p:
            break
        if p["mtype"] == "directory":
            last_dir = p
        cur = p
    return last_dir


def unique_menus(menus: list[dict]) -> list[dict]:
    """Flyway 多次 INSERT/ON CONFLICT 可能解析出同 path 的重复项，按 path 保留最后一条。"""
    by_path: dict[str, dict] = {}
    for m in menus:
        by_path[m["path"]] = m
    return list(by_path.values())


def build_groups(rows: list[dict]) -> dict[str, list[dict]]:
    by_id = {r["id"]: r for r in rows}
    menus = unique_menus([r for r in rows if r["mtype"] == "menu"])
    groups: dict[str, list[dict]] = {}
    for m in menus:
        rd = root_directory(m, by_id)
        key = rd["display"] if rd else "一级功能（无上级目录）"
        groups.setdefault(key, []).append(m)
    return groups


def render_md(groups: dict[str, list[dict]], heading: str) -> list[str]:
    lines = [heading, ""]
    for g in sorted(groups.keys(), key=lambda x: (x == "一级功能（无上级目录）", x)):
        items = sorted(groups[g], key=lambda x: x["display"])
        lines.append(f"### {g}（{len(items)} 页）")
        lines.append("")
        for idx, it in enumerate(items, 1):
            lines.append(
                f"{idx}. **{it['display']}** — 路由 `{it['path']}`"
            )
        lines.append("")
    return lines


def main():
    all_rows: list[dict] = []
    by_bundle: dict[str, list[dict]] = {}
    for label, fp in FILES:
        if not fp.exists():
            continue
        rows = load_file(label, fp)
        by_bundle[label] = rows
        all_rows.extend(rows)

    by_id: dict[str, dict] = {}
    for r in all_rows:
        by_id[r["id"]] = r

    core = by_bundle.get("HIS 核心", [])
    core_menus = unique_menus([r for r in core if r["mtype"] == "menu"])
    plugin_menus = unique_menus(
        [r for r in all_rows if r["bundle"] != "HIS 核心" and r["mtype"] == "menu"]
    )

    out = Path(__file__).resolve().parents[1] / "docs" / "PRD-目录.md"
    total_menus = len(core_menus) + len(plugin_menus)
    lines: list[str] = [
        "# ZXPlat web-ele 产品需求文档（PRD）目录",
        "",
        "> 应用：`ZXPlat-UI/apps/web-ele` · 菜单来源：Flyway `zxplat_menus` 种子 + 前端静态兜底路由",
        f"> 统计基准（按路由 path 去重）：HIS 核心 **{len(core_menus)}** 个菜单页；可选插件 **{len(plugin_menus)}** 个；合计 **{total_menus}** 个（种子 SQL 中另有少量重复 INSERT，已合并）。",
        "",
        "---",
        "",
        "## 1. 文档说明",
        "",
        "1.1 文档目的与读者",
        "1.2 术语与缩写（HIS / CHS / MRMS / PEIS / PRT 等）",
        "1.3 范围与院点裁剪（`VITE_ENABLE_*`、项目 SQL、角色权限）",
        "1.4 页面统计口径（`menu_type=menu` vs 隐藏路由 vs 工作站内 Tab）",
        "1.5 关联文档（接口、库表、测试、部署）",
        "",
        "## 2. 产品概述",
        "",
        "2.1 产品定位与价值",
        "2.2 用户角色（医生、护士、药师、库管、财务、病案、信息科等）",
        "2.3 端到端业务流程总览",
        "2.4 非功能需求（性能、安全、审计、打印、医保、多租户）",
        "",
        "## 3. 信息架构与导航",
        "",
        "3.1 登录与鉴权（`/auth/login`）",
        "3.2 工作台 / 分析页（`/analytics`）",
        "3.3 侧栏菜单与权限模型（后端 `mixed` 模式、`pageMap` 动态组件）",
        "3.4 多页签、KeepAlive、隐藏菜单与静态路由",
        "",
        "## 4. 功能需求（按业务域）",
        "",
        "以下各节「页面清单」与种子菜单一致；每页 PRD 正文建议包含：目标用户、前置条件、主流程、异常与提示、权限点、关键接口、打印/医保等特殊说明。",
        "",
    ]

    core_groups = build_groups(core)
    sec = 1
    for g in sorted(
        core_groups.keys(), key=lambda x: (x == "一级功能（无上级目录）", x)
    ):
        items = sorted(core_groups[g], key=lambda x: x["display"])
        lines.append(f"### 4.{sec} {g}（{len(items)} 页）")
        lines.append("")
        for it in items:
            lines.append(f"- **{it['display']}** — `{it['path']}`")
        lines.append("")
        sec += 1

    lines.extend(
        [
            "## 5. 可选插件（按院点装配）",
            "",
            "5.1 装配说明与环境变量",
            "",
        ]
    )
    for label in [
        "PEIS",
        "预约 Booking",
        "电子发票",
        "码上放心",
        "Campus",
        "银联",
    ]:
        rows = by_bundle.get(label, [])
        if not rows:
            continue
        menus = [r for r in rows if r["mtype"] == "menu"]
        lines.append(f"### 5.x {label}（{len(menus)} 页）")
        lines.append("")
        g = build_groups(rows)
        for gn in sorted(g.keys(), key=lambda x: (x == "一级功能（无上级目录）", x)):
            for it in sorted(g[gn], key=lambda x: x["display"]):
                lines.append(f"- **{it['display']}** — `{it['path']}`")
        lines.append("")

    lines.extend(
        [
            "## 6. 非菜单与附属页面",
            "",
            "6.1 个人中心（`/profile`）",
            "6.2 病案：病案详情、结算清单预览、卷宗预览（部分与菜单重复注册）",
            "6.3 电子发票：金额调整页（`/finance/einvoice/document/:id/amount`）",
            "6.4 预约：叫号大屏（`/booking/queue-display`，无 Layout）",
            "6.5 医保：CHS 静态兜底路由（Flyway 未生效时）",
            "6.6 系统：403 / 404",
            "",
            "## 7. 跨域能力",
            "",
            "7.1 打印（模板、设计器、绑定、日志）",
            "7.2 报表（清单报表、报表设计器、外系统报告）",
            "7.3 医保对接（CHS）",
            "7.4 追溯码 / 码上放心（可选）",
            "7.5 银联 / 电子发票（可选）",
            "",
            "## 8. 数据与集成",
            "",
            "8.1 主数据与编码体系",
            "8.2 与 zxplat 后端 AppService 映射",
            "8.3 外部系统（LIS/PACS、医保平台、发票平台等）",
            "",
            "## 9. 验收与发布",
            "",
            "9.1 按角色冒烟用例",
            "9.2 菜单与权限回归",
            "9.3 院点差异检查清单",
            "",
            "## 附录",
            "",
            "附录 A：HIS 核心菜单全量表（见本文第 4 章）",
            "附录 B：插件菜单全量表（见本文第 5 章）",
            "附录 C：路由与组件路径对照",
            "附录 D：变更记录",
            "",
        ]
    )

    out.write_text("\n".join(lines), encoding="utf-8")
    print(out)
    print(f"core_menus={len(core_menus)} plugin_menus={len(plugin_menus)}")


if __name__ == "__main__":
    main()
