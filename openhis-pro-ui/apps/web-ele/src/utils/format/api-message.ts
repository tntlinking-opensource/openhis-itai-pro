/**
 * 接口成功时常回 {@code message=OK}；给用户看时用中文兜底，避免弹英文 OK。
 */
export function resolveUserFacingApiMessage(message: unknown, fallback: string): string {
  const text = String(message ?? '').trim();
  if (!text || /^ok$/i.test(text)) {
    return fallback;
  }
  return text;
}
