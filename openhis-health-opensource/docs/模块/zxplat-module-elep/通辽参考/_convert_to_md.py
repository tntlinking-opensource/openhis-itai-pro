# -*- coding: utf-8 -*-
"""Convert 通辽参考 PDF/OFD to Markdown (text-faithful extraction)."""
from __future__ import annotations

import re
import zipfile
import xml.etree.ElementTree as ET
from pathlib import Path

import fitz

SRC = Path(__file__).resolve().parent
OUT = SRC / "md"


def pdf_to_md(pdf_path: Path) -> tuple[Path, int]:
    doc = fitz.open(pdf_path)
    parts: list[str] = [
        f"# {pdf_path.stem}\n",
        f"\n> 源文件：`{pdf_path.name}` · 共 {doc.page_count} 页 · 由 PyMuPDF 抽取\n",
    ]
    for i, page in enumerate(doc, 1):
        parts.append(f"\n\n---\n\n## 第 {i} 页\n\n")
        text = page.get_text("text")
        if not text or not text.strip():
            blocks = page.get_text("blocks")
            lines = []
            for b in sorted(blocks, key=lambda x: (round(x[1], 1), round(x[0], 1))):
                if b[6] == 0:
                    lines.append(b[4].rstrip())
            text = "\n".join(lines)
        text = re.sub(r"[ \t]+\n", "\n", text)
        text = re.sub(r"\n{3,}", "\n\n", text)
        parts.append(text.strip() + "\n")
        imgs = page.get_images(full=True)
        if imgs:
            parts.append(f"\n> 本页含 {len(imgs)} 张嵌入图片（未栅格导出；流程图类请对照原 PDF）。\n")
    page_count = doc.page_count
    doc.close()
    md_path = OUT / f"{pdf_path.stem}.md"
    md_path.write_text("".join(parts), encoding="utf-8")
    return md_path, page_count


def ofd_to_md(ofd_path: Path) -> tuple[Path, int]:
    parts: list[str] = [
        f"# {ofd_path.stem}\n",
        f"\n> 源文件：`{ofd_path.name}` · OFD 抽取（ZIP/XML TextCode）\n\n",
    ]
    texts: list[str] = []
    with zipfile.ZipFile(ofd_path, "r") as z:
        names = z.namelist()
        parts.append("## 包内文件\n\n")
        for n in names:
            parts.append(f"- `{n}`\n")
        for cf in [n for n in names if n.lower().endswith(".xml")]:
            raw = z.read(cf)
            try:
                root = ET.fromstring(raw)
            except ET.ParseError:
                continue
            for el in root.iter():
                tag = el.tag.split("}")[-1] if "}" in el.tag else el.tag
                if tag == "TextCode":
                    t = "".join(el.itertext()).strip()
                    if t:
                        texts.append(t)
                elif tag in ("text", "String") and el.text and el.text.strip():
                    texts.append(el.text.strip())
    cleaned: list[str] = []
    for t in texts:
        if not cleaned or cleaned[-1] != t:
            cleaned.append(t)
    parts.append("\n\n## 抽取正文\n\n")
    if cleaned:
        # Keep line-ish flow: join short fragments on same visual run
        parts.append("\n".join(cleaned) + "\n")
    else:
        parts.append("_未能从 OFD XML 抽到有效正文，请人工打开原文件。_\n")
    md_path = OUT / f"{ofd_path.stem}.md"
    md_path.write_text("".join(parts), encoding="utf-8")
    return md_path, len(cleaned)


def main() -> None:
    OUT.mkdir(exist_ok=True)
    for p in sorted(SRC.iterdir()):
        if p.suffix.lower() == ".pdf":
            md, pages = pdf_to_md(p)
            print(f"{p.name} -> {md.name} ({pages} pages, {md.stat().st_size} bytes)")
        elif p.suffix.lower() == ".ofd":
            md, n = ofd_to_md(p)
            print(f"{p.name} -> {md.name} ({n} text nodes, {md.stat().st_size} bytes)")


if __name__ == "__main__":
    main()
