import { useUserStore } from '@zxplat/stores';

import { useAuthStore } from '#/store';
import { DEFAULT_AUTO_PRINT_AFTER_RETURN } from '#/views/outpatient/return-medicine/outpatient-return-auto-print.config';

const ENABLED_VALUE = '1';
const DISABLED_VALUE = '0';

/** 门诊退药：确认退药成功后自动打印退药单 */
const OP_RETURN_PREFIX = 'zxplat:pharmacy:op-return-auto-print';

/** 当前登录上下文下的 localStorage 键 */
function buildStorageKey(tenantId: string, userId: string): string {
  return `${OP_RETURN_PREFIX}:${tenantId}:${userId}`;
}

/** 从 Pinia 解析租户与用户主键（未登录时返回空串） */
function resolvePreferenceScope(): { tenantId: string; userId: string } {
  const authStore = useAuthStore();
  const userStore = useUserStore();
  const tenantId = authStore.getSelectedTenant()?.trim() ?? '';
  const userId =
    userStore.userInfo?.id === null || userStore.userInfo?.id === undefined
      ? ''
      : String(userStore.userInfo.id);
  return { tenantId, userId };
}

/**
 * 读取「门诊退药后自动打印」；
 * 无本机缓存时回落院点/主线默认（`DEFAULT_AUTO_PRINT_AFTER_RETURN`）。
 */
export function readOutpatientReturnAutoPrintPreference(): boolean {
  const { tenantId, userId } = resolvePreferenceScope();
  if (!tenantId || !userId) {
    return DEFAULT_AUTO_PRINT_AFTER_RETURN;
  }
  const raw = localStorage.getItem(buildStorageKey(tenantId, userId));
  if (raw === ENABLED_VALUE) {
    return true;
  }
  if (raw === DISABLED_VALUE) {
    return false;
  }
  return DEFAULT_AUTO_PRINT_AFTER_RETURN;
}

/** 保存「门诊退药后自动打印」 */
export function writeOutpatientReturnAutoPrintPreference(enabled: boolean): void {
  const { tenantId, userId } = resolvePreferenceScope();
  if (!tenantId || !userId) {
    return;
  }
  localStorage.setItem(
    buildStorageKey(tenantId, userId),
    enabled ? ENABLED_VALUE : DISABLED_VALUE,
  );
}
