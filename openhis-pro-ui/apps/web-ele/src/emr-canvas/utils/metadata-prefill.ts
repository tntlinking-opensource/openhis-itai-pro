import {
  ElementType,
  SurroundPosition,
  type Command,
  type IElement,
} from '@hufe921/canvas-editor';

/** 光标前取词窗口（元素数 ≈ 字符数） */
const PREFILL_LOOKBEHIND = 20;

/** 尾部需剥掉的标点 / 空白 */
const TRAILING_PUNCT_RE = /[：:;；，,、.。\s]+$/u;

/** 是否为零宽/控件装饰字符，不参与预填 */
function isIgnorableValue(value: string): boolean {
  return value === '\u200b' || value === '\u2060' || value === '\u200c' || value === '\u200d';
}

/** 元素是否元数据/填写控件（遇控件只保留其后的纯文本） */
function isControlLike(el: IElement): boolean {
  if (el.control) return true;
  if (el.type === ElementType.CONTROL) return true;
  return false;
}

/**
 * 从光标前 surround 元素拼出原始串：
 * 换行 / 控件处截断，只保留「最近一段」纯文本。
 */
export function collectTextBeforeCursor(elements: IElement[] | null | undefined): string {
  if (!elements?.length) return '';
  let text = '';
  for (const el of elements) {
    if (isControlLike(el)) {
      text = '';
      continue;
    }
    const value = typeof el.value === 'string' ? el.value : '';
    if (!value || isIgnorableValue(value)) continue;
    if (value === '\n' || value === '\r') {
      text = '';
      continue;
    }
    text += value;
  }
  return text;
}

/**
 * 规范化为搜索预填词：去尾标点，优先取末尾连续中文，否则取末尾编码 token。
 */
export function normalizeMetadataPrefillKeyword(raw: string): string {
  let s = String(raw ?? '').replace(TRAILING_PUNCT_RE, '');
  if (!s) return '';
  const cn = s.match(/[\u4e00-\u9fff]{1,20}$/u);
  if (cn?.[0]) return cn[0];
  const en = s.match(/[A-Za-z0-9_.-]{1,40}$/);
  if (en?.[0]) return en[0];
  return s.slice(-20);
}

/** 从编辑器光标前抽取快捷插入预填关键词 */
export function extractMetadataPrefillKeyword(command: Command | null | undefined): string {
  if (!command?.getSurroundElementList) return '';
  const list = command.getSurroundElementList({
    direction: SurroundPosition.BEFORE,
    length: PREFILL_LOOKBEHIND,
  });
  return normalizeMetadataPrefillKeyword(collectTextBeforeCursor(list));
}
