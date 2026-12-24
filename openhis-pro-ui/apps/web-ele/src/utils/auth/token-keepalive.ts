/**
 * Token 无感续期：
 * - access 到期前提前静默 refresh（不打扰写病历）
 * - 页签重新可见时若已临近/过期则立刻续期
 * - refresh 失败走弹窗重登（loginExpiredMode=modal）
 *
 * 不做固定间隔傻探活：你们 access≈2h、refresh≈7d，定时 ping 收益低、还增加后端压力。
 */

import { useAccessStore } from '@zxplat/stores';

import { handleRefreshSessionFailure, refreshSessionTokens } from '#/utils/auth/refresh-session';

/** 到期前多久刷新（毫秒） */
const REFRESH_SKEW_MS = 2 * 60 * 1000;
/** 最短调度间隔，避免时钟抖动连打 */
const MIN_SCHEDULE_DELAY_MS = 5_000;

let timer: null | ReturnType<typeof setTimeout> = null;
let started = false;
let visibilityBound = false;

function readJwtExpMs(token: string): null | number {
  try {
    const segment = token.split('.')[1];
    if (!segment) {
      return null;
    }
    const normalized = segment.replace(/-/g, '+').replace(/_/g, '/');
    const padded = normalized.padEnd(Math.ceil(normalized.length / 4) * 4, '=');
    const payload = JSON.parse(atob(padded)) as { exp?: number };
    return typeof payload.exp === 'number' ? payload.exp * 1000 : null;
  } catch {
    return null;
  }
}

function resolveExpiresAt(accessStore: ReturnType<typeof useAccessStore>): null | number {
  if (accessStore.accessTokenExpiresAt && accessStore.accessTokenExpiresAt > 0) {
    return accessStore.accessTokenExpiresAt;
  }
  if (accessStore.accessToken) {
    const fromJwt = readJwtExpMs(accessStore.accessToken);
    if (fromJwt) {
      accessStore.setAccessTokenExpiresAt(fromJwt);
      return fromJwt;
    }
  }
  return null;
}

function clearTimer() {
  if (timer) {
    clearTimeout(timer);
    timer = null;
  }
}

async function silentRefreshAndReschedule() {
  const accessStore = useAccessStore();
  if (!accessStore.refreshToken || accessStore.loginExpired) {
    clearTimer();
    return;
  }

  try {
    await refreshSessionTokens();
  } catch (error) {
    console.warn('[token-keepalive] silent refresh failed', error);
    clearTimer();
    // promptReLogin 内已提示，此处不再重复弹 Message
    await handleRefreshSessionFailure();
    return;
  }

  scheduleNextRefresh();
}

function scheduleNextRefresh() {
  clearTimer();
  const accessStore = useAccessStore();
  if (!accessStore.accessToken || !accessStore.refreshToken || accessStore.loginExpired) {
    return;
  }

  const expiresAt = resolveExpiresAt(accessStore);
  if (!expiresAt) {
    // 无过期信息：页签可见时再试；不瞎轮询
    return;
  }

  const delay = Math.max(expiresAt - Date.now() - REFRESH_SKEW_MS, MIN_SCHEDULE_DELAY_MS);
  timer = setTimeout(() => {
    void silentRefreshAndReschedule();
  }, delay);
}

function onVisibilityChange() {
  if (document.visibilityState !== 'visible') {
    return;
  }
  const accessStore = useAccessStore();
  if (!accessStore.accessToken || !accessStore.refreshToken || accessStore.loginExpired) {
    return;
  }

  const expiresAt = resolveExpiresAt(accessStore);
  // 已过期或进入续期窗口：立刻静默刷新，写病历切回页签时尽量无感
  if (!expiresAt || Date.now() >= expiresAt - REFRESH_SKEW_MS) {
    void silentRefreshAndReschedule();
    return;
  }
  scheduleNextRefresh();
}

/** 登录成功 / token 变更后调用，重新按过期时间调度 */
export function rescheduleTokenKeepAlive() {
  if (!started) {
    return;
  }
  scheduleNextRefresh();
}

export function startTokenKeepAlive() {
  if (started) {
    scheduleNextRefresh();
    return;
  }
  started = true;
  if (!visibilityBound && typeof document !== 'undefined') {
    document.addEventListener('visibilitychange', onVisibilityChange);
    visibilityBound = true;
  }
  scheduleNextRefresh();
}

export function stopTokenKeepAlive() {
  clearTimer();
  started = false;
}
