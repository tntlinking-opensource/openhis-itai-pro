/** 从 Canvas 信封/元素树里按 conceptId 抽出填写槽纯文本 */

function isRecord(value: unknown): value is Record<string, unknown> {
  return Boolean(value) && typeof value === 'object' && !Array.isArray(value);
}

/** 控件 value 可能是字符串或元素数组 */
function readControlText(control: Record<string, unknown>): string {
  const raw = control.value;
  if (Array.isArray(raw)) {
    return raw
      .map((item) => {
        if (typeof item === 'string') return item;
        if (isRecord(item) && 'value' in item) {
          return String(item.value ?? '');
        }
        return '';
      })
      .join('')
      .trim();
  }
  if (typeof raw === 'string') return raw.trim();
  return '';
}

/** 递归收集 conceptId → 槽内纯文本；同键多次出现时保留第一段非空 */
export function extractCanvasControlValues(content: unknown): Record<string, string> {
  const out: Record<string, string> = {};
  const visit = (node: unknown) => {
    if (!node) return;
    if (Array.isArray(node)) {
      for (const child of node) visit(child);
      return;
    }
    if (!isRecord(node)) return;
    const control = node.control;
    if (isRecord(control)) {
      const key = String(control.conceptId ?? node.conceptId ?? '').trim();
      const text = readControlText(control);
      if (key && text && !String(out[key] ?? '').trim()) {
        out[key] = text;
      }
    }
    for (const child of Object.values(node)) {
      if (child && typeof child === 'object') visit(child);
    }
  };
  visit(content);
  return out;
}

/** 按 conceptId 取第一个非空槽值 */
export function pickCanvasControlValue(content: unknown, conceptId: string): string {
  const want = conceptId.trim();
  if (!want) return '';
  return String(extractCanvasControlValues(content)[want] ?? '').trim();
}
