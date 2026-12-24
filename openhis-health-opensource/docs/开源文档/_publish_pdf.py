# -*- coding: utf-8 -*-
"""把本目录 Markdown 发布为 PDF，输出到 00.pdf/。

合订本三册 + 与 Markdown 同相对路径的逐文件 PDF。
依赖：pandoc、Playwright Chromium。

    python _publish_pdf.py
    python _publish_pdf.py --bundles-only
    python _publish_pdf.py --each-only
"""
from __future__ import annotations

import argparse
import re
import shutil
import subprocess
import tempfile
import urllib.request
from pathlib import Path

from playwright.sync_api import sync_playwright

ROOT = Path(__file__).resolve().parent
OUT = ROOT / "00.pdf"
PANDOC = "pandoc"
MERMAID_JS = OUT / "_html" / "mermaid.min.js"
MERMAID_URL = "https://cdn.jsdelivr.net/npm/mermaid@10.9.1/dist/mermaid.min.js"
MERMAID_FALLBACK = (
    Path(r"D:\0.product\02.Whale\whale-doc\开源文档\publish\_html\mermaid.min.js")
)

HTML_HEAD = """<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8"/>
<title>{title}</title>
<style>
  @page {{ margin: 16mm 14mm; }}
  body {{
    font-family: "Microsoft YaHei", "PingFang SC", "Noto Sans CJK SC", sans-serif;
    font-size: 11pt; line-height: 1.55; color: #222;
    max-width: 920px; margin: 0 auto; padding: 8px;
  }}
  h1 {{ font-size: 18pt; border-bottom: 2px solid #1a5f7a; padding-bottom: .3em; }}
  h2 {{ font-size: 14pt; margin-top: 1.3em; color: #1a5f7a; }}
  h3 {{ font-size: 12pt; margin-top: 1.1em; }}
  table {{ border-collapse: collapse; width: 100%; margin: .8em 0; font-size: 9.5pt; }}
  th, td {{ border: 1px solid #ccc; padding: 4px 6px; vertical-align: top; }}
  th {{ background: #f0f6f8; }}
  code, pre {{ font-family: Consolas, "Sarasa Mono SC", monospace; font-size: 9pt; }}
  pre {{ background: #f6f8fa; padding: 8px; overflow-x: auto; border-radius: 4px; white-space: pre-wrap; }}
  blockquote {{ border-left: 3px solid #1a5f7a; margin-left: 0; padding: .2em .8em; color: #444; }}
  a {{ color: #1a5f7a; text-decoration: none; }}
  .cover {{ page-break-after: always; text-align: center; padding-top: 18vh; }}
  .cover h1 {{ border: none; font-size: 26pt; }}
  .cover .meta {{ margin-top: 2em; color: #555; font-size: 12pt; }}
  .mermaid {{ page-break-inside: avoid; }}
</style>
</head>
<body>
"""

HTML_TAIL = "</body></html>\n"


def ensure_mermaid_js() -> Path | None:
    MERMAID_JS.parent.mkdir(parents=True, exist_ok=True)
    if MERMAID_JS.exists() and MERMAID_JS.stat().st_size > 10_000:
        return MERMAID_JS
    if MERMAID_FALLBACK.exists():
        shutil.copyfile(MERMAID_FALLBACK, MERMAID_JS)
        return MERMAID_JS
    try:
        print(f"download mermaid -> {MERMAID_JS}")
        urllib.request.urlretrieve(MERMAID_URL, MERMAID_JS)
        return MERMAID_JS
    except Exception as e:
        print(f"warn: mermaid download failed: {e}")
        return None


def strip_md_links_to_text(md: str) -> str:
    def repl(m: re.Match) -> str:
        url = m.group(2)
        if url.startswith(("http://", "https://")):
            return m.group(0)
        return m.group(1)

    return re.sub(r"\[([^\]]+)\]\(([^)]+)\)", repl, md)


def load_md(path: Path) -> str:
    return strip_md_links_to_text(path.read_text(encoding="utf-8"))


def md_to_html_fragment(md_text: str) -> str:
    def to_raw_html(m: re.Match) -> str:
        src = m.group(1).strip().replace("&", "&amp;").replace("<", "&lt;")
        return (
            "\n\n```{=html}\n"
            f'<div class="mermaid">\n{src}\n</div>\n'
            "```\n\n"
        )

    md_safe = re.sub(r"```mermaid\r?\n(.*?)```", to_raw_html, md_text, flags=re.S)
    with tempfile.NamedTemporaryFile(
        "w", encoding="utf-8", suffix=".md", delete=False
    ) as f:
        f.write(md_safe)
        tmp = Path(f.name)
    try:
        return subprocess.check_output(
            [
                PANDOC,
                str(tmp),
                "-f",
                "markdown+pipe_tables+fenced_code_blocks+strikeout+raw_attribute-smart",
                "-t",
                "html5",
            ],
            text=True,
            encoding="utf-8",
        )
    finally:
        tmp.unlink(missing_ok=True)


def write_html(title: str, body: str, html_path: Path) -> None:
    html_path.parent.mkdir(parents=True, exist_ok=True)
    html_path.write_text(HTML_HEAD.format(title=title) + body + HTML_TAIL, encoding="utf-8")


def list_source_mds() -> list[Path]:
    return sorted(
        p
        for p in ROOT.rglob("*.md")
        if "00.pdf" not in p.parts and not p.name.startswith("_")
    )


def pdf_path_for(md: Path) -> Path:
    return OUT / md.relative_to(ROOT).with_suffix(".pdf")


def html_path_for(md: Path) -> Path:
    return OUT / "_html" / md.relative_to(ROOT).with_suffix(".html")


def build_html_for_md(md: Path) -> Path:
    html = html_path_for(md)
    write_html(md.stem, md_to_html_fragment(load_md(md)), html)
    return html


def print_html_to_pdf(page, html: Path, pdf: Path, mermaid_js: Path | None) -> None:
    pdf.parent.mkdir(parents=True, exist_ok=True)
    page.goto(html.resolve().as_uri(), wait_until="commit", timeout=180_000)
    page.wait_for_load_state("domcontentloaded", timeout=180_000)
    has_mermaid = page.locator(".mermaid").count() > 0
    if has_mermaid and mermaid_js and mermaid_js.exists():
        page.add_script_tag(path=str(mermaid_js))
        page.evaluate(
            """async () => {
              if (!window.mermaid) return;
              mermaid.initialize({ startOnLoad: false, theme: 'neutral' });
              try { await mermaid.run({ querySelector: '.mermaid' }); }
              catch (e) { console.error(e); }
            }"""
        )
        page.wait_for_timeout(400)
        page.wait_for_function(
            """() => {
              const nodes = [...document.querySelectorAll('.mermaid')];
              if (!nodes.length) return true;
              return nodes.every(n => n.querySelector('svg') || n.dataset.processed);
            }""",
            timeout=60_000,
        )
    page.pdf(
        path=str(pdf),
        format="A4",
        print_background=True,
        margin={"top": "14mm", "bottom": "14mm", "left": "12mm", "right": "12mm"},
    )


def export_each_md(force: bool = False) -> tuple[int, int]:
    mds = list_source_mds()
    mermaid_js = ensure_mermaid_js()
    done = skipped = 0
    with sync_playwright() as p:
        browser = p.chromium.launch(headless=True)
        page = browser.new_page()
        total = len(mds)
        for i, md in enumerate(mds, 1):
            pdf = pdf_path_for(md)
            if (
                not force
                and pdf.exists()
                and pdf.stat().st_mtime >= md.stat().st_mtime
                and pdf.stat().st_size > 500
            ):
                skipped += 1
                continue
            html = build_html_for_md(md)
            print_html_to_pdf(page, html, pdf, mermaid_js)
            done += 1
            if i % 25 == 0 or i == total:
                print(f"  [{i}/{total}] exported={done} skipped={skipped} last={md.name}", flush=True)
        browser.close()
    return done, skipped


def concat_docs(paths: list[Path], cover_title: str, cover_sub: str) -> str:
    parts = [
        f"# {cover_title}\n\n"
        f'<div class="cover"><h1>{cover_title}</h1>'
        f'<div class="meta">{cover_sub}<br/>OpenHIS · ZXPlat · 开源文档发布版</div></div>\n'
    ]
    for p in paths:
        if not p.exists():
            continue
        parts.append(f"\n\n<!-- source: {p.name} -->\n\n")
        parts.append(load_md(p))
        parts.append("\n\n")
    return "\n".join(parts)


def build_bundle(name: str, title: str, subtitle: str, paths: list[Path], mermaid_js: Path | None) -> Path:
    html = OUT / "_html" / f"{name}.html"
    pdf = OUT / f"{name}.pdf"
    write_html(title, md_to_html_fragment(concat_docs(paths, title, subtitle)), html)
    with sync_playwright() as p:
        browser = p.chromium.launch(headless=True)
        page = browser.new_page()
        print_html_to_pdf(page, html, pdf, mermaid_js)
        browser.close()
    print(f"OK bundle {pdf.name} ({pdf.stat().st_size // 1024} KB)", flush=True)
    return pdf


def write_publish_readme(md_count: int) -> None:
    lines = [
        "# OpenHIS（ZXPlat）开源文档 · PDF 发布包",
        "",
        "本目录是发布产物。正文以同级 Markdown 为准。",
        "",
        "## 合订本",
        "",
        "| 文件 | 内容 |",
        "|------|------|",
        "| [OpenHIS-ZXPlat-产品文档.pdf](./OpenHIS-ZXPlat-产品文档.pdf) | README + 01～06 + 表关联 |",
        "| [OpenHIS-ZXPlat-功能详解.pdf](./OpenHIS-ZXPlat-功能详解.pdf) | 功能详解全量 |",
        "| [OpenHIS-ZXPlat-表设计说明.pdf](./OpenHIS-ZXPlat-表设计说明.pdf) | 逐表字段 + 表关联 |",
        "",
        f"## 逐文件 PDF（与 Markdown 一一对应，共 {md_count} 份）",
        "",
        "相对路径与上一级 `开源文档/` 相同，扩展名改为 `.pdf`。",
        "",
        "再生：在上一级目录执行 `python _publish_pdf.py`。",
        "依赖：pandoc、Playwright Chromium。",
        "",
        "`_html/` 是中间 HTML。",
        "",
    ]
    (OUT / "README.md").write_text("\n".join(lines), encoding="utf-8")


def build_bundles(mermaid_js: Path | None) -> None:
    product = [
        ROOT / "README.md",
        ROOT / "01-产品白皮书.md",
        ROOT / "02-功能清单.md",
        ROOT / "03-解决方案说明书.md",
        ROOT / "04-总体架构设计.md",
        ROOT / "05-数据库设计说明.md",
        ROOT / "05.表设计说明" / "00-表关联关系.md",
        ROOT / "06-二次开发指南.md",
    ]
    features = [ROOT / "02-功能详解" / "README.md"] + sorted(
        (ROOT / "02-功能详解").glob("02.*.md")
    )
    tables = [
        ROOT / "05.表设计说明" / "00-表关联关系.md",
        ROOT / "05.表设计说明" / "README.md",
    ] + sorted(
        p
        for p in (ROOT / "05.表设计说明").glob("*.md")
        if p.name not in ("README.md", "00-表关联关系.md")
    )
    build_bundle(
        "OpenHIS-ZXPlat-产品文档",
        "OpenHIS（ZXPlat）产品文档",
        "白皮书 · 功能清单 · 解决方案 · 架构 · 数据库 · 二开<br/>版本参照 3.0.0-SNAPSHOT",
        product,
        mermaid_js,
    )
    build_bundle(
        "OpenHIS-ZXPlat-功能详解",
        "OpenHIS（ZXPlat）功能详解",
        "应用服务逐项说明",
        features,
        mermaid_js,
    )
    build_bundle(
        "OpenHIS-ZXPlat-表设计说明",
        "OpenHIS（ZXPlat）表设计说明",
        "逐表字段 · 表关联关系",
        tables,
        mermaid_js,
    )


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--each-only", action="store_true")
    ap.add_argument("--bundles-only", action="store_true")
    ap.add_argument("--force", action="store_true")
    args = ap.parse_args()

    OUT.mkdir(parents=True, exist_ok=True)
    mds = list_source_mds()
    print(f"source markdown: {len(mds)}", flush=True)
    mermaid_js = ensure_mermaid_js()

    if not args.bundles_only:
        print("export each md -> pdf ...", flush=True)
        done, skipped = export_each_md(force=args.force)
        print(f"each-file done: exported={done} skipped={skipped}", flush=True)

    if not args.each_only:
        print("export bundles ...", flush=True)
        build_bundles(mermaid_js)

    write_publish_readme(len(mds))
    pdfs = list(OUT.rglob("*.pdf"))
    print(f"publish dir: {OUT}  pdf count: {len(pdfs)}", flush=True)


if __name__ == "__main__":
    main()
