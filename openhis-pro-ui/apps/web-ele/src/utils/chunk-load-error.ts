/**
 * 生产环境发版后旧 hash chunk 失效、或网关/SPA 回退返回 text/html 时，
 * 动态 import 会报 MIME / Failed to fetch dynamically imported module。
 * 统一识别并做「限次自动刷新」，避免菜单点开后一直转圈。
 */

const RELOAD_FLAG_KEY = 'zxplat_chunk_load_reload_at';
/** 同一会话内短时间只自动刷新一次，避免死循环 */
const RELOAD_COOLDOWN_MS = 15_000;

export function isChunkLoadError(error: unknown): boolean {
  const message =
    error instanceof Error
      ? error.message
      : typeof error === 'string'
        ? error
        : error && typeof error === 'object' && 'message' in error
          ? String((error as { message?: unknown }).message ?? '')
          : String(error ?? '');

  if (!message) {
    return false;
  }

  return (
    /Failed to fetch dynamically imported module/i.test(message) ||
    /error loading dynamically imported module/i.test(message) ||
    /Importing a module script failed/i.test(message) ||
    /Loading chunk [\w-]+ failed/i.test(message) ||
    /Unable to preload CSS/i.test(message) ||
    /Expected a JavaScript-or-Wasm module script/i.test(message)
  );
}

function readLastReloadAt(): number {
  try {
    const raw = sessionStorage.getItem(RELOAD_FLAG_KEY);
    if (!raw) {
      return 0;
    }
    const parsed = Number(raw);
    return Number.isFinite(parsed) ? parsed : 0;
  } catch {
    return 0;
  }
}

function markReloadAttempt(): void {
  try {
    sessionStorage.setItem(RELOAD_FLAG_KEY, String(Date.now()));
  } catch {
    // sessionStorage 不可用时仍尝试刷新一次
  }
}

/**
 * @returns true 表示已触发 location.reload；false 表示冷却期内，调用方应提示用户手动刷新
 */
export function tryReloadForChunkLoadError(): boolean {
  const lastAt = readLastReloadAt();
  if (lastAt > 0 && Date.now() - lastAt < RELOAD_COOLDOWN_MS) {
    return false;
  }
  markReloadAttempt();
  window.location.reload();
  return true;
}

/**
 * 识别 chunk 加载失败并尝试自动刷新；冷却期内返回 false。
 */
export function recoverFromChunkLoadError(error: unknown): boolean {
  if (!isChunkLoadError(error)) {
    return false;
  }
  return tryReloadForChunkLoadError();
}
