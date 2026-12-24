/**
 * 401 / 会话白名单失效后：便捷重新登录并拿到新 Token。
 *
 * <p>与过期弹窗共用 {@code authLogin} 的原地重登逻辑（尽量恢复租户/医院/科室，不整页踢走）。</p>
 */
import type { AuthApi } from '#/api/core/auth';

import { useAccessStore } from '@zxplat/stores';

import { ElMessage } from 'element-plus';

export interface ReLoginTokenResult {
  accessToken: string;
  refreshToken: string;
  expiresIn?: number;
}

/**
 * Token 失效统一入口：PC 业务页只弹窗重登，禁止自动整页跳登录。
 * 到登录页只能由用户点弹窗里的「退出到登录页面」。
 *
 * <p>主线移动端医技等路由无 BasicLayout / 过期弹窗：只能整页回 /m/login，否则会卡死。</p>
 * <p>不读 preferences.loginExpiredMode：本地缓存里常是旧的 page，读到会闪一下弹窗再 hardRedirect。</p>
 *
 * @param message 可选提示文案
 */
export async function promptReLogin(message?: string): Promise<void> {
  const accessStore = useAccessStore();

  // 已在弹窗重登中：避免并发 401 重复刷提示
  if (accessStore.loginExpired) {
    return;
  }

  const { getCurrentRoutePath, isMobileAppPath } = await import('#/constants/app');
  // 无过期弹窗挂载点的页面：直接走登出回登录（含移动端）；勿先清票，logout 内要带 Access 作废白名单
  if (isMobileAppPath(getCurrentRoutePath())) {
    const { useAuthStore } = await import('#/store');
    await useAuthStore().logout();
    return;
  }

  // 先标过期再清票，避免守卫在中间态把用户踢去 /login
  accessStore.setLoginExpired(true);
  accessStore.setAccessToken(null);
  accessStore.setRefreshToken(null);
  accessStore.setAccessTokenExpiresAt(null);

  ElMessage.warning({
    message: message || '登录已失效，请重新登录后继续操作',
    duration: 5000,
    showClose: true,
  });
}

/**
 * 用账号密码重新登录一次，写入本地 Token，并尽量恢复原登录范围。
 *
 * @param params 用户名与密码（与登录页一致）
 * @returns 新的 Access / Refresh
 */
export async function reLoginAcquireToken(
  params: AuthApi.LoginParams,
): Promise<ReLoginTokenResult> {
  const accessStore = useAccessStore();
  // 标记为原地重登，authLogin 会保留页签并尝试恢复租户/院/科
  accessStore.setLoginExpired(true);

  const { useAuthStore } = await import('#/store');
  await useAuthStore().authLogin(params);

  const accessToken = accessStore.accessToken;
  const refreshToken = accessStore.refreshToken;
  if (!accessToken || !refreshToken) {
    throw new Error('重新登录未获得有效 Token');
  }

  return {
    accessToken: String(accessToken),
    refreshToken: String(refreshToken),
  };
}
