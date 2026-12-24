import { LOGIN_PATH } from '@zxplat/constants';

/** 登录后默认首页（概览） */
export const DEFAULT_HOME_PATH = '/analytics';

/** 移动端医技 H5 登录 */
export const MOBILE_LOGIN_PATH = '/m/login';

/** 移动端医技工作站首页（队列） */
export const MOBILE_MEDICAL_TECH_HOME = '/m/medical-tech';

/** 历史默认首页，登录后不再跳转至此 */
const LEGACY_HOME_PATHS = new Set(['/emr/workbench']);

/** 是否为移动端 H5 业务路径（含登录） */
export function isMobileAppPath(path: string): boolean {
  const pure = (path.split('?')[0] || '').trim();
  return pure === '/m' || pure.startsWith('/m/');
}

/**
 * 当前浏览器路由 path（兼容 hash / history）。
 * 登出与会话失效回跳时用，避免 hash 模式下 pathname 恒为 `/`。
 */
export function getCurrentRoutePath(): string {
  if (import.meta.env.VITE_ROUTER_HISTORY === 'hash') {
    const raw = window.location.hash.replace(/^#/, '') || '/';
    return raw.split('?')[0] || '/';
  }
  return window.location.pathname || '/';
}

/** 按目标/当前路径选择 PC 或移动登录入口 */
export function resolveLoginPathForContext(path?: string): string {
  const candidate = (path || getCurrentRoutePath()).split('?')[0] || '';
  if (isMobileAppPath(candidate)) {
    return MOBILE_LOGIN_PATH;
  }
  return LOGIN_PATH;
}

/**
 * 解析登录后跳转。
 * 移动登录页无 redirect 时默认进医技队列；PC 仍进概览。
 */
export function resolvePostLoginPath(
  redirectParam?: string,
  options?: { mobileDefault?: boolean },
): string {
  if (!redirectParam) {
    return options?.mobileDefault ? MOBILE_MEDICAL_TECH_HOME : DEFAULT_HOME_PATH;
  }
  const path = decodeURIComponent(redirectParam);
  if (path.startsWith('/auth/') || path.startsWith('/m/login') || LEGACY_HOME_PATHS.has(path)) {
    return options?.mobileDefault ? MOBILE_MEDICAL_TECH_HOME : DEFAULT_HOME_PATH;
  }
  return path;
}
