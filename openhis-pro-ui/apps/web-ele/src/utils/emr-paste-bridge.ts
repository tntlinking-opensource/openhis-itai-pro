/**
 * 病历粘贴：优先 Clipboard API（HTTPS / localhost）。
 * 默认「匹配当前格式」：外系统 HTML 抽纯文本，字号字体跟光标。
 * 本页复制走库 `ce-clipboard`（控件/表格不拍扁）；Ctrl+Shift+V 保留源格式。
 * 右键/工具栏无事件时用本模块；HTTP 内网另有页内 copy 缓存与 execCommand 兜底。
 */

export type EmrPastePayload = {
  text: string;
  html: string;
};

/** 与 @hufe921/canvas-editor 内部剪贴板缓存同一把钥匙 */
export const CANVAS_EDITOR_CLIPBOARD_KEY = 'ce-clipboard';

/** 压掉 Word/网页粘贴常见的多余空行和行尾空白 */
export function normalizePastedPlainText(text: string): string {
  return (text ?? '')
    .replace(/\r\n/g, '\n')
    .replace(/\r/g, '\n')
    .replace(/\u00a0/g, ' ')
    .replace(/[ \t]+\n/g, '\n')
    .replace(/\n{3,}/g, '\n\n')
    .replace(/^\n+|\n+$/g, '');
}

/** 无 text/plain 时从 HTML 抽纯文本；表拍扁成换行+制表符 */
export function htmlToPlainText(html: string): string {
  if (!html) return '';
  try {
    const prepared = html
      .replace(/<br\s*\/?>/gi, '\n')
      .replace(/<\/(p|div|h[1-6]|li|tr)>/gi, '\n')
      .replace(/<\/(td|th)>/gi, '\t');
    const box = document.createElement('div');
    box.innerHTML = prepared;
    return normalizePastedPlainText(box.innerText || box.textContent || '');
  } catch {
    return normalizePastedPlainText(html.replace(/<[^>]+>/g, ''));
  }
}

/** 优先纯文本，否则从 HTML 抽字，并做粘贴空白收敛 */
export function pastePayloadToPlainText(payload: EmrPastePayload | null | undefined): string {
  if (!payload) return '';
  if (payload.text) return normalizePastedPlainText(payload.text);
  return htmlToPlainText(payload.html);
}

/** DataTransfer → 匹配当前格式用的纯文本 */
export function clipboardDataToPlainText(data: DataTransfer | null | undefined): string {
  if (!data) return '';
  const plain = normalizePastedPlainText(data.getData('text/plain') || '');
  if (plain) return plain;
  return htmlToPlainText(data.getData('text/html') || '');
}

/**
 * 是否为本页 canvas-editor 复制（localStorage ce-clipboard 对得上）。
 * 对得上则放行库，避免元数据/表格被拍成纯文本。
 */
export function isCanvasEditorInternalClipboard(plainText: string): boolean {
  const text = (plainText ?? '').replace(/\r\n|\r/g, '\n');
  if (!text) return false;
  try {
    const raw = localStorage.getItem(CANVAS_EDITOR_CLIPBOARD_KEY);
    if (!raw) return false;
    const parsed = JSON.parse(raw) as { text?: unknown };
    const cached = typeof parsed.text === 'string' ? parsed.text.replace(/\r\n|\r/g, '\n') : '';
    return cached !== '' && cached === text;
  } catch {
    return false;
  }
}

/** 剪贴板只有图、没有可抽文字：截图应走库贴图 */
export function clipboardLooksLikeImagePaste(data: DataTransfer | null | undefined): boolean {
  if (!data) return false;
  if (clipboardDataToPlainText(data).trim()) return false;
  const items = data.items;
  for (let i = 0; i < items.length; i += 1) {
    const item = items[i];
    if (item && item.kind === 'file' && item.type.startsWith('image/')) return true;
  }
  const html = data.getData('text/html') || '';
  return /<img\s/i.test(html) && !htmlToPlainText(html).trim();
}

function isSecureClipboardContext(): boolean {
  try {
    return typeof window !== 'undefined' && window.isSecureContext === true;
  } catch {
    return false;
  }
}

function normalizePayload(text: string, html: string): EmrPastePayload | null {
  const t = (text ?? '').replace(/\r\n/g, '\n').replace(/\r/g, '\n');
  const h = (html ?? '').trim();
  if (!t && !h) return null;
  return { text: t, html: h };
}

/**
 * 是否可把「无 ClipboardEvent」的粘贴交给编辑器库走 Clipboard API。
 * Win7 火狐 ESR115、HTTP 内网等通常为 false。
 */
export function canUseClipboardReadApi(): boolean {
  if (!isSecureClipboardContext()) return false;
  const clip = navigator.clipboard;
  if (!clip) return false;
  return typeof clip.readText === 'function' || typeof clip.read === 'function';
}

/** 尝试异步读剪贴板；不可用或拒绝时返回 null（不抛） */
export async function tryReadClipboardPayload(): Promise<EmrPastePayload | null> {
  if (!isSecureClipboardContext()) return null;
  const clip = navigator.clipboard;
  if (!clip) return null;

  if (typeof clip.read === 'function') {
    try {
      const items = await clip.read();
      let text = '';
      let html = '';
      for (const item of items) {
        if (!text && item.types.includes('text/plain')) {
          text = await (await item.getType('text/plain')).text();
        }
        if (!html && item.types.includes('text/html')) {
          html = await (await item.getType('text/html')).text();
        }
      }
      const payload = normalizePayload(text, html);
      if (payload) return payload;
    } catch {
      /* 权限/提示取消 → 再试 readText */
    }
  }

  if (typeof clip.readText === 'function') {
    try {
      const text = await clip.readText();
      return normalizePayload(text, '');
    } catch {
      return null;
    }
  }

  return null;
}

/** 页内 copy/cut 缓存：HTTP 下 JS 读不了系统剪贴板，但同页复制仍可右键粘 */
let pageCopyCache: EmrPastePayload | null = null;
let pageCopyCacheInstalled = false;

function rememberPageCopy(payload: EmrPastePayload | null) {
  if (payload) pageCopyCache = payload;
}

function onDocumentCopyCut(e: Event) {
  const ce = e as ClipboardEvent;
  const cd = ce.clipboardData;
  const sel = typeof window.getSelection === 'function' ? window.getSelection()?.toString() ?? '' : '';
  const text = (cd?.getData('text/plain') || sel).replace(/\r\n/g, '\n').replace(/\r/g, '\n');
  const html = (cd?.getData('text/html') || '').trim();
  rememberPageCopy(normalizePayload(text, html));
}

/** 挂载页内复制缓存（多次调用只装一次） */
export function ensureEmrPasteCache(): void {
  if (pageCopyCacheInstalled || typeof document === 'undefined') return;
  pageCopyCacheInstalled = true;
  document.addEventListener('copy', onDocumentCopyCut, true);
  document.addEventListener('cut', onDocumentCopyCut, true);
}

/** 手动写入缓存（编辑器 override.copy 时可调用） */
export function setEmrPageCopyCache(text: string, html = ''): void {
  rememberPageCopy(normalizePayload(text, html));
}

export function getEmrPageCopyCache(): EmrPastePayload | null {
  return pageCopyCache;
}

/**
 * 聚焦画布隐藏输入框并 execCommand('paste')。
 * 现代 Chrome 网页常失败；内嵌 WebView / 旧内核有时可用。成功时会再走一次带 clipboardData 的 paste。
 */
export function tryNativePasteOnAgent(host: ParentNode | null | undefined): boolean {
  if (!host || typeof document === 'undefined') return false;
  const agent = host.querySelector('.ce-inputarea') as HTMLTextAreaElement | null;
  if (!agent) return false;
  agent.focus();
  try {
    return document.execCommand('paste');
  } catch {
    return false;
  }
}

/**
 * 右键/工具栏等无 ClipboardEvent 的粘贴：
 * Clipboard API → 页内 copy 缓存。
 */
export async function resolveEmrPastePayload(): Promise<EmrPastePayload | null> {
  const fromApi = await tryReadClipboardPayload();
  if (fromApi) return fromApi;
  return getEmrPageCopyCache();
}
