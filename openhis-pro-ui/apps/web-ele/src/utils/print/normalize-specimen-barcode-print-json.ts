import { PRINT_JSON_REWRITE_ENABLED } from '#/utils/print/print-json-rewrite.config';

/**
 * 采血贴打印前校正。仅院点打开 PRINT_JSON_REWRITE_ENABLED 后才改 JSON；院点沿用库模板。
 *
 * <p>住院 labelBody 版式（含合管管色色块）以库 prt_template 为准，禁止整段覆盖 formatter。
 * 条码放大仍走 normalizeIpSpecimenBarcodePrintJson。</p>
 */

interface PrintElementLike {
  options?: Record<string, unknown>;
  printElementType?: { type?: string };
}

/** 门诊采血贴原生 barcode 元素 */
function isOpSpecimenBarcodeElement(element: PrintElementLike): boolean {
  const options = element.options;
  if (!options) {
    return false;
  }
  if (String(options.field ?? '').trim() !== 'barcode') {
    return false;
  }
  return String(options.textType ?? '').trim() === 'barcode';
}

/**
 * 采血贴打印前：门诊开启 barAutoWidth；住院不再覆盖库模板 formatter。
 */
export function normalizeSpecimenBarcodePrintJson(
  printJson: Record<string, unknown>,
): Record<string, unknown> {
  if (PRINT_JSON_REWRITE_ENABLED !== true) {
    return printJson;
  }
  const panels = printJson.panels;
  if (!Array.isArray(panels)) {
    return printJson;
  }
  for (const panel of panels) {
    if (!panel || typeof panel !== 'object') {
      continue;
    }
    const elements = (panel as { printElements?: unknown }).printElements;
    if (!Array.isArray(elements)) {
      continue;
    }
    for (const raw of elements) {
      if (!raw || typeof raw !== 'object') {
        continue;
      }
      const element = raw as PrintElementLike;
      if (!element.options) {
        element.options = {};
      }
      // 门诊：字母/连字符 busNo 须自动撑满，禁止固定 barWidth 裁切
      if (isOpSpecimenBarcodeElement(element)) {
        element.options.barAutoWidth = true;
        element.options.barcodeMode = 'CODE128';
      }
    }
  }
  return printJson;
}
