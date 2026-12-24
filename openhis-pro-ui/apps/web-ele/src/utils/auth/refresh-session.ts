import type { ApiResponse } from '#/types/api-response';

import type { AuthApi } from '#/api/core/auth';

import { useAccessStore } from '@zxplat/stores';

import { refreshTokenApi } from '#/api/core/auth';

/** 避免 401 拦截器与 keepalive 同时打 refresh */
let refreshingPromise: null | Promise<string> = null;

/**
 * 静默刷新 access/refresh，并写入过期时刻。
 * 供请求拦截器与 token keepalive 共用，保证单飞。
 */
export async function refreshSessionTokens(): Promise<string> {
  if (refreshingPromise) {
    return refreshingPromise;
  }

  refreshingPromise = (async () => {
    const accessStore = useAccessStore();
    const currentRefreshToken = accessStore.refreshToken;
    if (!currentRefreshToken) {
      throw new Error('Refresh token is missing');
    }

    const resp = await refreshTokenApi(String(currentRefreshToken));
    const payload = (resp as ApiResponse<AuthApi.LoginResult>).data ?? resp;
    const loginResult = payload as AuthApi.LoginResult;
    const accessToken = loginResult.accessToken;
    if (!accessToken) {
      throw new Error('Refresh token response missing accessToken');
    }

    accessStore.setAccessToken(accessToken);
    if (loginResult.refreshToken) {
      accessStore.setRefreshToken(loginResult.refreshToken);
    }
    accessStore.setAccessTokenExpiresIn(loginResult.expiresIn);

    try {
      const { requireLoginScopeReady } = await import('#/utils/auth/require-login-scope-ready');
      await requireLoginScopeReady();
    } catch {
      // 本地未缓存租户/科室时由业务请求拦截器再恢复
    }

    return accessToken;
  })().finally(() => {
    refreshingPromise = null;
  });

  return refreshingPromise;
}

/** refresh 彻底失败时：弹窗便捷重登（与 request doReAuthenticate 对齐） */
export async function handleRefreshSessionFailure(): Promise<void> {
  const { promptReLogin } = await import('#/utils/auth/re-login-acquire-token');
  await promptReLogin();
}
