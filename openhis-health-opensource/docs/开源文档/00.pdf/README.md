# OpenHIS（ZXPlat）开源文档 · PDF 发布包

本目录是发布产物。正文以同级 Markdown 为准。

## 合订本

| 文件 | 内容 |
|------|------|
| [OpenHIS-ZXPlat-产品文档.pdf](./OpenHIS-ZXPlat-产品文档.pdf) | README + 01～06 + 表关联 |
| [OpenHIS-ZXPlat-功能详解.pdf](./OpenHIS-ZXPlat-功能详解.pdf) | 功能详解全量 |
| [OpenHIS-ZXPlat-表设计说明.pdf](./OpenHIS-ZXPlat-表设计说明.pdf) | 逐表字段 + 表关联 |

## 逐文件 PDF（与 Markdown 一一对应，共 528 份）

相对路径与上一级 `开源文档/` 相同，扩展名改为 `.pdf`。

再生：在上一级目录执行 `python _publish_pdf.py`。
依赖：pandoc、Playwright Chromium。

`_html/` 是中间 HTML。
