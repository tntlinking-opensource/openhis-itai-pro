/**
 * 护理纸质单浏览器打印（同文档克隆）。
 *
 * 与体温单同思路：克隆纸面挂到 body，打印时只显示宿主；避免
 * 组件内 @media print 把 body 宿主藏掉，也避免 iframe 丢 scoped 样式。
 */

const BODY_PRINTING_CLASS = 'is-nursing-paper-printing';
const HOST_CLASS = 'nursing-paper-print-host';
const STYLE_ID = 'nursing-paper-browser-print-style-v5';

/** A4 可印区（页边 8mm）：宽 ≈194mm，高 ≈281mm */
const PRINT_CONTENT_WIDTH_MM = 194;
const PRINT_CONTENT_HEIGHT_MM = 281;

/** 打印宿主布局（不依赖 Vue scoped） */
const PRINT_HOST_CSS = `
@page {
  size: A4 portrait;
  margin: 8mm;
}

.${HOST_CLASS} {
  box-sizing: border-box;
  color: #020817;
  font-family: "Microsoft YaHei", "PingFang SC", sans-serif;
  background: #fff;
}

.${HOST_CLASS} *,
.${HOST_CLASS} *::before,
.${HOST_CLASS} *::after {
  box-sizing: border-box;
}

.${HOST_CLASS} .nursing-print-scaler {
  transform-origin: top left;
}

@media screen {
  .${HOST_CLASS} {
    position: fixed !important;
    left: -10000px !important;
    top: 0 !important;
    width: ${PRINT_CONTENT_WIDTH_MM}mm !important;
    opacity: 0 !important;
    pointer-events: none !important;
    z-index: -1 !important;
    overflow: visible !important;
    background: #fff !important;
  }
}

@media print {
  body.${BODY_PRINTING_CLASS} {
    margin: 0 !important;
    padding: 0 !important;
    background: #fff !important;
    -webkit-print-color-adjust: exact;
    print-color-adjust: exact;
  }

  body.${BODY_PRINTING_CLASS} > *:not(.${HOST_CLASS}) {
    display: none !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS},
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} * {
    visibility: visible !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} {
    display: block !important;
    position: static !important;
    width: ${PRINT_CONTENT_WIDTH_MM}mm !important;
    max-width: ${PRINT_CONTENT_WIDTH_MM}mm !important;
    margin: 0 !important;
    padding: 0 !important;
    opacity: 1 !important;
    background: #fff !important;
    overflow: hidden !important;
    z-index: auto !important;
  }

  /* 表格强制落入纸宽，避免右侧裁切 */
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} table {
    width: 100% !important;
    min-width: 0 !important;
    max-width: 100% !important;
  }

  /* 操作列 / 删除 / 表底新增不进纸 */
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .col-action,
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .paper-row-delete,
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .glucose-delete,
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .glucose-add-row {
    display: none !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .el-input__wrapper,
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .el-select__wrapper {
    box-shadow: none !important;
    background: transparent !important;
    border: none !important;
    padding-left: 0 !important;
    padding-right: 0 !important;
  }

  /* 日期框打印：无下划线、无图标 */
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .el-date-editor,
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .assess-date,
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .glucose-date,
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .paper-date-picker,
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .paper-time-picker {
    --el-input-border-color: transparent !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .el-date-editor .el-input__wrapper,
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .el-date-editor .el-input__inner {
    box-shadow: none !important;
    border: none !important;
    border-bottom: none !important;
    background: transparent !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .el-date-editor .el-input__prefix,
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .el-date-editor .el-input__suffix,
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .el-date-editor .el-input__prefix-inner,
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .el-date-editor .el-input__suffix-inner {
    display: none !important;
  }

  /* 人名下拉打印：隐藏三角标 */
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .el-select__caret,
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .el-select__suffix,
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .el-select .el-icon {
    display: none !important;
  }

  /* 保留复选框边框与手输下划线（不含日期框） */
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} input[type='checkbox'] {
    appearance: none !important;
    -webkit-appearance: none !important;
    width: 12px !important;
    height: 12px !important;
    border: 1px solid #000 !important;
    background: #fff !important;
    position: relative !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} input[type='checkbox']:checked::after {
    content: '✓' !important;
    position: absolute !important;
    left: 0 !important;
    right: 0 !important;
    top: -1px !important;
    text-align: center !important;
    color: #000 !important;
    font-size: 11px !important;
    font-weight: 700 !important;
    line-height: 11px !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} input.cell-input,
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} textarea.measures {
    box-shadow: none !important;
    background: transparent !important;
    border: none !important;
    border-bottom: 1px solid #333 !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} textarea.measures {
    border-bottom: none !important;
  }

  /* 屏显加宽/加大后：打印与克隆测量统一压回 A4 基线，避免屏样式渗入纸面 */
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .paper-record__sheet,
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .paper-record__sheet.is-fluid,
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .glucose-paper__sheet,
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .drainage-paper__sheet {
    width: 100% !important;
    max-width: 100% !important;
    margin: 0 !important;
    padding: 10px 8px 16px !important;
    box-shadow: none !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .sheet-hospital {
    font-size: 18px !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .sheet-title {
    font-size: 26px !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .patient-info-line {
    font-size: 14px !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .paper-record__table thead th {
    font-size: 14px !important;
    padding: 8px 4px !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .paper-record__table tbody {
    font-size: 13px !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .glucose-paper__hospital {
    font-size: 18px !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .glucose-paper__title {
    font-size: 22px !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .glucose-paper__header {
    font-size: 14px !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .glucose-paper__table thead th {
    font-size: 13px !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .drainage-paper__sheet {
    font-size: 12px !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .drainage-paper__hospital {
    font-size: 16px !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .drainage-paper__title {
    font-size: 20px !important;
  }

  /* 评估单打印再压一档字号/行距，便于一页 */
  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .assessment-sheet__paper {
    width: 100% !important;
    max-width: 100% !important;
    min-height: 0 !important;
    margin: 0 !important;
    padding: 4px 6px 6px !important;
    box-shadow: none !important;
    font-size: 10px !important;
    line-height: 1.2 !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .assessment-sheet__hospital {
    font-size: 14px !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .assessment-sheet__title {
    margin: 2px 0 4px !important;
    font-size: 16px !important;
    letter-spacing: 0.2em !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .assessment-sheet__table td {
    padding: 1px 2px !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .cell-input {
    height: 18px !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .measures {
    min-height: 36px !important;
    padding: 2px 4px !important;
    line-height: 1.25 !important;
  }

  body.${BODY_PRINTING_CLASS} .${HOST_CLASS} .check {
    margin-right: 4px !important;
    font-size: 10px !important;
  }
}

/* 克隆预测量阶段（仍为 screen）：宿主内强制 A4 基线，避免屏显加宽字号渗入 scale */
@media screen {
  .${HOST_CLASS} .paper-record__sheet,
  .${HOST_CLASS} .paper-record__sheet.is-fluid,
  .${HOST_CLASS} .glucose-paper__sheet,
  .${HOST_CLASS} .drainage-paper__sheet,
  .${HOST_CLASS} .assessment-sheet__paper {
    width: 100% !important;
    max-width: 100% !important;
    margin: 0 !important;
    box-shadow: none !important;
  }

  .${HOST_CLASS} .paper-record__sheet.is-fluid {
    padding: 10px 8px 16px !important;
  }

  .${HOST_CLASS} .sheet-hospital {
    font-size: 18px !important;
  }

  .${HOST_CLASS} .sheet-title {
    font-size: 26px !important;
  }

  .${HOST_CLASS} .patient-info-line {
    font-size: 14px !important;
  }

  .${HOST_CLASS} .paper-record__table thead th {
    font-size: 14px !important;
  }

  .${HOST_CLASS} .paper-record__table tbody {
    font-size: 13px !important;
  }

  .${HOST_CLASS} .glucose-paper__hospital {
    font-size: 18px !important;
  }

  .${HOST_CLASS} .glucose-paper__title {
    font-size: 22px !important;
  }

  .${HOST_CLASS} .glucose-paper__header {
    font-size: 14px !important;
  }

  .${HOST_CLASS} .glucose-paper__table thead th {
    font-size: 13px !important;
  }

  .${HOST_CLASS} .drainage-paper__sheet {
    font-size: 12px !important;
    padding: 12px 10px 16px !important;
  }

  .${HOST_CLASS} .drainage-paper__hospital {
    font-size: 16px !important;
  }

  .${HOST_CLASS} .drainage-paper__title {
    font-size: 20px !important;
  }

  .${HOST_CLASS} .assessment-sheet__paper {
    padding: 8px 8px 12px !important;
    font-size: 11px !important;
    line-height: 1.25 !important;
  }

  .${HOST_CLASS} .assessment-sheet__hospital {
    font-size: 15px !important;
  }

  .${HOST_CLASS} .assessment-sheet__title {
    margin: 2px 0 6px !important;
    font-size: 18px !important;
  }

  .${HOST_CLASS} .assessment-sheet__table td {
    padding: 1px 3px !important;
  }

  .${HOST_CLASS} .cell-input {
    height: 20px !important;
  }

  .${HOST_CLASS} .measures {
    min-height: 40px !important;
    padding: 2px 4px !important;
    line-height: 1.3 !important;
  }

  .${HOST_CLASS} .check {
    font-size: 11px !important;
    margin-right: 5px !important;
  }

  .${HOST_CLASS} .check input[type='checkbox'] {
    width: 13px !important;
    height: 13px !important;
  }
}
`;

/**
 * 将克隆纸面缩放到 A4 可印区；评估单额外压高度到一页。
 *
 * @param clone 纸面克隆
 * @param host 打印宿主
 */
function scaleCloneToPrintPage(clone: HTMLElement, host: HTMLElement): void {
  const fitOnePage = clone.classList.contains('assessment-sheet__paper');
  const maxW = host.clientWidth || Math.round((PRINT_CONTENT_WIDTH_MM / 25.4) * 96);
  const maxH = Math.round((PRINT_CONTENT_HEIGHT_MM / 25.4) * 96);

  clone.style.width = `${maxW}px`;
  clone.style.maxWidth = `${maxW}px`;
  clone.style.margin = '0';
  clone.style.boxShadow = 'none';
  clone.style.transform = 'none';

  const needW = clone.scrollWidth;
  const needH = clone.scrollHeight;
  let scale = 1;
  // 超宽则等比缩小，避免右侧裁切
  if (needW > maxW + 1) {
    scale = Math.min(scale, maxW / needW);
  }
  // 评估单强制落入一页高度
  if (fitOnePage && needH * scale > maxH + 1) {
    scale = Math.min(scale, maxH / needH);
  }
  // 无需缩放则保持原尺寸，避免无意义 transform
  if (scale >= 0.999) {
    return;
  }

  const scaler = document.createElement('div');
  scaler.className = 'nursing-print-scaler';
  scaler.style.width = `${needW}px`;
  scaler.style.height = `${needH}px`;
  scaler.style.transform = `scale(${scale})`;
  scaler.style.transformOrigin = 'top left';
  host.removeChild(clone);
  scaler.appendChild(clone);
  host.appendChild(scaler);
  // 评估单一页：锁高度防第二页空白；其它单据仅压宽，高度仍可分页
  if (fitOnePage) {
    host.style.height = `${Math.ceil(needH * scale)}px`;
    host.style.overflow = 'hidden';
  } else {
    // 缩放后占位收缩，用负 margin 抵消空白带
    scaler.style.marginBottom = `${Math.ceil(needH * (scale - 1))}px`;
  }
}

/** 注入打印样式（幂等；顺带清掉旧版 style id）。 */
function ensurePrintStyle(): void {
  document.getElementById('nursing-paper-browser-print-style')?.remove();
  document.getElementById('nursing-paper-browser-print-style-v2')?.remove();
  document.getElementById('nursing-paper-browser-print-style-v3')?.remove();
  document.getElementById('nursing-paper-browser-print-style-v4')?.remove();
  // 已注入当前版本则不再重复插入
  if (document.getElementById(STYLE_ID)) {
    return;
  }
  const style = document.createElement('style');
  style.id = STYLE_ID;
  style.textContent = PRINT_HOST_CSS;
  document.head.appendChild(style);
}

/** 清理打印宿主。 */
function cleanupPrintHost(host: HTMLElement): void {
  document.body.classList.remove(BODY_PRINTING_CLASS);
  host.remove();
}

/**
 * 克隆当前护理纸面并唤起系统打印。
 *
 * @param paper 纸面根节点（不含工具栏）
 */
export async function printNursingPaperElement(paper: HTMLElement): Promise<void> {
  ensurePrintStyle();

  document.querySelectorAll(`.${HOST_CLASS}`).forEach((node) => node.remove());
  document.body.classList.remove(BODY_PRINTING_CLASS);

  const clone = paper.cloneNode(true) as HTMLElement;

  // 空纸面禁止唤起系统打印，避免空白页误打
  if (!clone.innerHTML.trim()) {
    throw new Error('纸面内容为空，无法打印');
  }

  const host = document.createElement('div');
  host.className = HOST_CLASS;
  host.setAttribute('aria-hidden', 'true');
  host.appendChild(clone);
  document.body.appendChild(host);

  await new Promise<void>((resolve) => {
    requestAnimationFrame(() => requestAnimationFrame(() => resolve()));
  });

  scaleCloneToPrintPage(clone, host);

  await new Promise<void>((resolve) => {
    requestAnimationFrame(() => requestAnimationFrame(() => resolve()));
  });

  // 布局异常（未渲染完成）时中止，提示刷新重试
  if (clone.scrollWidth < 80 || clone.scrollHeight < 80) {
    cleanupPrintHost(host);
    throw new Error('打印纸面尺寸异常，请刷新后重试');
  }

  const handleAfterPrint = () => {
    cleanupPrintHost(host);
    window.removeEventListener('afterprint', handleAfterPrint);
  };
  window.addEventListener('afterprint', handleAfterPrint);

  document.body.classList.add(BODY_PRINTING_CLASS);
  await new Promise<void>((resolve) => {
    requestAnimationFrame(() => resolve());
  });

  try {
    window.print();
  } catch (error) {
    handleAfterPrint();
    throw error;
  }

  window.setTimeout(() => {
    if (document.body.contains(host)) {
      handleAfterPrint();
    }
  }, 60_000);
}
