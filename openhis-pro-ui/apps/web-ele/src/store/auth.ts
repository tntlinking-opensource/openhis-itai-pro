import type { Recordable } from '@zxplat/types';

import type { AuthApi } from '#/api/core/auth';

import { ref } from 'vue';

import { LOGIN_PATH } from '@zxplat/constants';
import { resetAllStores, useAccessStore, useUserStore } from '@zxplat/stores';

import { defineStore } from 'pinia';

import { stopProgress } from '@zxplat/utils';
import { ElMessage } from 'element-plus';

import { getTenantsApi, loginApi, logoutApi } from '#/api/core/auth';
import { getUserInfoApi } from '#/api/core/user';
import { getCurrentRoutePath, MOBILE_LOGIN_PATH } from '#/constants/app';
import { flushAllEmrDraftsUrgent } from '#/emr-canvas/draft/emr-draft-flush-bus';
import {
  beginForceLogoutSession,
  endForceLogoutSession,
  registerEmrUnsavedGuard,
} from '#/utils/emr/unsaved-guard';
import { unwrapApiList } from '#/utils/api/unwrap-api-list';
import { canSkipLoginDepartmentSelection } from '#/utils/auth/platform-admin';
import {
  clearPersistedSessionStorage,
  clearTabbarPersistedState,
  hardRedirectToLogin,
} from '#/utils/auth/session-logout';

const LOGOUT_API_TIMEOUT_MS = 3000;

let logoutTask: Promise<void> | null = null;

/** 先通知服务端作废本端会话，再清本地；超时/失败不挡退出跳转 */
async function notifyServerLogout(
  refreshToken?: null | string,
  accessToken?: null | string,
): Promise<void> {
  try {
    await Promise.race([
      logoutApi(
        refreshToken ? String(refreshToken) : undefined,
        accessToken ? String(accessToken) : undefined,
      ),
      new Promise<never>((_, reject) => {
        setTimeout(() => reject(new Error('logout api timeout')), LOGOUT_API_TIMEOUT_MS);
      }),
    ]);
  } catch {
    // 后端不可达或超时时忽略，本地会话仍会清理
  }
}

export const useAuthStore = defineStore('auth', () => {
  const accessStore = useAccessStore();
  const userStore = useUserStore();

  const loginLoading = ref(false);
  const selectedTenantId = ref<string>('');
  const selectedHospitalId = ref<string>('');
  /** 登录所选医院展示名（打印抬头等）；与 selectedHospitalId 同步落盘 */
  const selectedHospitalName = ref<string>('');
  const selectedOrganizationId = ref<string>('');
  const tenantList = ref<any[]>([]);
  const userInfo = ref<AuthApi.LoginUser | null>(null);
  /** 当前用户是否为平台管理员（登录 configuration 写入） */
  const platformAdmin = ref(false);
  /** 当前用户是否具备财务审批登录角色（applicationConfiguration.canFinanceApprove） */
  const canFinanceApprove = ref(false);
  /** 当前用户是否具备病案管理员登录角色（applicationConfiguration.canMrmsAdmin） */
  const canMrmsAdmin = ref(false);
  /** 无可登录科室时是否已跳过选科（医院级会话） */
  const organizationUnitSkipped = ref(false);

  const setTenantList = (tenants: any[]) => {
    tenantList.value = tenants;
    if (tenants.length > 0) {
      localStorage.setItem('tenantList', JSON.stringify(tenants));
    } else {
      localStorage.removeItem('tenantList');
    }
  };

  const setUserInfo = (user: AuthApi.LoginUser | null) => {
    userInfo.value = user;
    if (userInfo.value) {
      localStorage.setItem('userInfo', JSON.stringify(userInfo));
    } else {
      localStorage.removeItem('userInfo');
    }
  };

  /**
   * 异步处理登录操作
   * Asynchronously handle the login process
   * @param params 登录表单数据
   * @param onSuccess 登录成功回调，接收租户列表作为参数
   */
  async function authLogin(
    params: Recordable<any>,
    onSuccess?: (result: {
      configuration: AuthApi.LoginConfiguration | null;
      tenants: any[];
      userInfo: AuthApi.LoginUser | null;
    }) => Promise<void> | void,
  ) {
    let tenants: any[] = [];
    /** 会话过期弹窗内重登：保留当前页与租户/科室，避免写病历等被整页踢走 */
    const reLoginInPlace = accessStore.loginExpired;
    const previousScope = reLoginInPlace
      ? {
          tenantId: getSelectedTenant(),
          hospitalId: getSelectedHospital(),
          hospitalName: getSelectedHospitalName(),
          organizationId: getSelectedOrganization(),
          organizationUnitSkipped: isOrganizationUnitSkipped(),
        }
      : null;

    try {
      loginLoading.value = true;
      const res = await loginApi(params);
      const responseData = res.data;
      const { accessToken, refreshToken, user, configuration } = responseData;

      if (accessToken) {
        accessStore.setAccessToken(accessToken);
        accessStore.setRefreshToken(refreshToken);
        accessStore.setAccessTokenExpiresIn(responseData.expiresIn);
        void import('#/utils/auth/token-keepalive').then(({ rescheduleTokenKeepAlive }) => {
          rescheduleTokenKeepAlive();
        });

        if (reLoginInPlace) {
          // 不清理页签 / 租户科室；仅重置服务端会话同步标记，下面按上次范围恢复
          const { resetLoginScopeSync } = await import('#/utils/auth/require-login-scope-ready');
          resetLoginScopeSync();
          if (previousScope?.tenantId) {
            setSelectedTenant(previousScope.tenantId);
          }
          if (previousScope?.hospitalId) {
            setSelectedHospital(previousScope.hospitalId, previousScope.hospitalName || undefined);
          }
          if (previousScope?.organizationUnitSkipped) {
            setOrganizationUnitSkipped(true);
            setSelectedOrganization('');
          } else if (previousScope?.organizationId) {
            setOrganizationUnitSkipped(false);
            setSelectedOrganization(previousScope.organizationId);
          }
        } else {
          clearTabbarPersistedState();
          setSelectedTenant('');
          setSelectedOrganization('');
          setSelectedHospital('');
          setOrganizationUnitSkipped(false);
          accessStore.setIsAccessChecked(false);
          const { resetLoginScopeSync } = await import('#/utils/auth/require-login-scope-ready');
          resetLoginScopeSync();
        }

        const tenantsResult = await getTenantsApi();
        tenants = unwrapApiList(tenantsResult);

        if (tenants.length > 0) {
          setTenantList(tenants);
        }

        setUserInfo(user);
        setPlatformAdmin(
          canSkipLoginDepartmentSelection({
            roles: configuration?.currentUser?.roles,
            username: user?.userName ?? configuration?.currentUser?.userName,
          }),
        );
        syncCanFinanceApproveFromConfiguration(configuration);
        syncCanMrmsAdminFromConfiguration(configuration);

        if (reLoginInPlace) {
          try {
            const { requireLoginScopeReady } = await import(
              '#/utils/auth/require-login-scope-ready'
            );
            await requireLoginScopeReady();
            accessStore.setLoginExpired(false);
            ElMessage.success('登录成功，请重新保存当前内容');
            return;
          } catch (scopeError) {
            console.warn('[auth] re-login scope restore failed, fall back to picker', scopeError);
            // 弹窗内继续走选租户/科室；finishLoginAndNavigate 识别 loginExpired 后不跳转首页
            if (onSuccess) {
              await onSuccess({ tenants, userInfo: user, configuration });
            }
            return;
          }
        }

        if (onSuccess) {
          await onSuccess({ tenants, userInfo: user, configuration });
        }
      }
    } finally {
      loginLoading.value = false;
    }
  }

  function setSelectedTenant(tenantId: string) {
    selectedTenantId.value = tenantId;
    if (tenantId) {
      localStorage.setItem('selectedTenantId', String(tenantId));
    } else {
      localStorage.removeItem('selectedTenantId');
    }
  }

  function getSelectedTenant(): string {
    if (selectedTenantId.value) {
      return selectedTenantId.value;
    }
    const stored = localStorage.getItem('selectedTenantId');
    if (stored) {
      selectedTenantId.value = stored;
      return selectedTenantId.value;
    }
    return '';
  }

  function getTenantList(): any[] {
    if (tenantList.value.length > 0) {
      return tenantList.value;
    }
    const stored = localStorage.getItem('tenantList');
    if (stored) {
      try {
        tenantList.value = JSON.parse(stored);
        return tenantList.value;
      } catch {
        return [];
      }
    }
    return [];
  }

  function setSelectedHospital(hospitalId: string, hospitalName?: string) {
    selectedHospitalId.value = hospitalId;
    if (hospitalId) {
      localStorage.setItem('selectedHospitalId', String(hospitalId));
      if (hospitalName !== undefined) {
        const name = String(hospitalName ?? '').trim();
        selectedHospitalName.value = name;
        if (name) {
          localStorage.setItem('selectedHospitalName', name);
        } else {
          localStorage.removeItem('selectedHospitalName');
        }
      }
    } else {
      localStorage.removeItem('selectedHospitalId');
      selectedHospitalName.value = '';
      localStorage.removeItem('selectedHospitalName');
    }
  }

  function getSelectedHospital(): string {
    if (selectedHospitalId.value) {
      return selectedHospitalId.value;
    }
    const stored = localStorage.getItem('selectedHospitalId');
    if (stored) {
      selectedHospitalId.value = stored;
      return selectedHospitalId.value;
    }
    return '';
  }

  /** 登录所选医院名称（打印/抬头用） */
  function getSelectedHospitalName(): string {
    if (selectedHospitalName.value.trim()) {
      return selectedHospitalName.value.trim();
    }
    const stored = localStorage.getItem('selectedHospitalName');
    if (stored) {
      const name = stored.trim();
      selectedHospitalName.value = name;
      return name;
    }
    return '';
  }

  function setSelectedOrganization(organizationId: string) {
    selectedOrganizationId.value = organizationId;
    if (organizationId) {
      localStorage.setItem('selectedOrganizationId', String(organizationId));
      setOrganizationUnitSkipped(false);
    } else {
      localStorage.removeItem('selectedOrganizationId');
    }
  }

  function setPlatformAdmin(value: boolean) {
    platformAdmin.value = value;
    if (value) {
      localStorage.setItem('platformAdmin', '1');
    } else {
      localStorage.removeItem('platformAdmin');
    }
  }

  function getPlatformAdmin(): boolean {
    if (platformAdmin.value) {
      return true;
    }
    return localStorage.getItem('platformAdmin') === '1';
  }

  function setCanFinanceApprove(value: boolean) {
    canFinanceApprove.value = value;
    // 清理历史 localStorage 键，避免刷新后误读上一用户的审批权限
    localStorage.removeItem('canFinanceApprove');
  }

  function getCanFinanceApprove(): boolean {
    return canFinanceApprove.value;
  }

  /** 从 applicationConfiguration 同步财务审批能力（登录 / 路由初始化时调用） */
  function syncCanFinanceApproveFromConfiguration(
    configuration: AuthApi.LoginConfiguration | null | undefined,
  ) {
    setCanFinanceApprove(configuration?.currentUser?.canFinanceApprove === true);
  }

  function setCanMrmsAdmin(value: boolean) {
    canMrmsAdmin.value = value;
  }

  function getCanMrmsAdmin(): boolean {
    return canMrmsAdmin.value;
  }

  /** 从 applicationConfiguration 同步病案管理员能力（登录 / 路由初始化时调用） */
  function syncCanMrmsAdminFromConfiguration(
    configuration: AuthApi.LoginConfiguration | null | undefined,
  ) {
    const fromFlag = configuration?.currentUser?.canMrmsAdmin === true;
    // 兼容：框架 currentUser.roles 存的是 zxplat_roles.name（如 mrms_admin），非 ROLE_* code
    const roleList = configuration?.currentUser?.roles ?? [];
    let fromRoles = false;
    for (const role of roleList) {
      const normalized = String(role ?? '')
        .trim()
        .toUpperCase();
      if (
        normalized === 'ROLE_MRMS_ADMIN' ||
        normalized === 'MRMS_ADMIN' ||
        normalized === '病案管理员'
      ) {
        fromRoles = true;
        break;
      }
    }
    setCanMrmsAdmin(fromFlag || fromRoles);
  }

  /**
   * 科室/租户会话就绪后拉取 applicationConfiguration，刷新权限码与健康域登录能力。
   * 登录初次的 configuration 往往在选科之前，须以选科后会话为准；代理切换后亦依赖此刷新。
   */
  async function refreshApplicationConfiguration(): Promise<void> {
    try {
      const { getApplicationConfigurationApi } = await import('#/api/core/auth');
      const configuration = await getApplicationConfigurationApi();
      if (configuration?.auth?.grantedPolicies) {
        const permissions = configuration.auth.grantedPolicies;
        accessStore.setAccessCodes(Object.keys(permissions).filter((key) => permissions[key]));
      }
      setPlatformAdmin(
        canSkipLoginDepartmentSelection({
          roles: configuration?.currentUser?.roles,
          username: configuration?.currentUser?.userName,
        }),
      );
      syncCanFinanceApproveFromConfiguration(configuration);
      syncCanMrmsAdminFromConfiguration(configuration);
      const { syncImpersonationMetaFromConfiguration } = await import(
        '#/composables/use-impersonation'
      );
      syncImpersonationMetaFromConfiguration(configuration);
    } catch (error) {
      console.warn('[auth] refreshApplicationConfiguration failed', error);
    }
  }

  function setOrganizationUnitSkipped(skipped: boolean) {
    organizationUnitSkipped.value = skipped;
    if (skipped) {
      localStorage.setItem('organizationUnitSkipped', '1');
    } else {
      localStorage.removeItem('organizationUnitSkipped');
    }
  }

  function isOrganizationUnitSkipped(): boolean {
    if (organizationUnitSkipped.value) {
      return true;
    }
    return localStorage.getItem('organizationUnitSkipped') === '1';
  }

  function getSelectedOrganization(): string {
    if (selectedOrganizationId.value) {
      return selectedOrganizationId.value;
    }
    const stored = localStorage.getItem('selectedOrganizationId');
    if (stored) {
      selectedOrganizationId.value = stored;
      return selectedOrganizationId.value;
    }
    return '';
  }

  function logout(redirect: boolean = true) {
    if (logoutTask) {
      return logoutTask;
    }

    logoutTask = Promise.resolve()
      .then(async () => {
        const currentPath = getCurrentRoutePath();
        const onLoginPage = currentPath === LOGIN_PATH || currentPath === MOBILE_LOGIN_PATH;
        let redirectPath: string | undefined;
        if (redirect && !onLoginPage) {
          if (import.meta.env.VITE_ROUTER_HISTORY === 'hash') {
            redirectPath = window.location.hash.replace(/^#/, '') || currentPath;
          } else {
            redirectPath = `${window.location.pathname}${window.location.search}`;
          }
        }

        try {
          // 跳登录页之前先把病历草稿同步进 LS，否则拆树后来不及写 IDB
          flushAllEmrDraftsUrgent();
          beginForceLogoutSession();
          registerEmrUnsavedGuard(null);
          void import('#/router/access-init').then(({ resetAccessInit }) => resetAccessInit());
          void import('#/utils/auth/require-login-scope-ready').then(({ resetLoginScopeSync }) =>
            resetLoginScopeSync(),
          );

          // 先保留票再调后端作废白名单，避免先清本地导致服务端收不到 Access
          const refreshToken = accessStore.refreshToken;
          const accessToken = accessStore.accessToken;
          await notifyServerLogout(refreshToken, accessToken);

          accessStore.setAccessToken(null);
          accessStore.setRefreshToken(null);
          accessStore.setAccessCodes([]);
          accessStore.setIsAccessChecked(false);
          accessStore.setLoginExpired(false);
          accessStore.unlockScreen();

          setSelectedTenant('');
          setSelectedHospital('');
          setSelectedOrganization('');
          setPlatformAdmin(false);
          setCanFinanceApprove(false);
          setOrganizationUnitSkipped(false);
          setTenantList([]);
          setUserInfo(null);

          clearTabbarPersistedState();
          accessStore.setAccessMenus([]);
          accessStore.setAccessRoutes([]);
          resetAllStores();
          clearPersistedSessionStorage();

          accessStore.setAccessToken(null);
          accessStore.setRefreshToken(null);
          accessStore.setIsAccessChecked(false);
          accessStore.setLoginExpired(false);

          stopProgress();
        } catch (error) {
          console.error('[auth] logout cleanup failed', error);
        } finally {
          hardRedirectToLogin(redirectPath);
        }
      })
      .finally(() => {
        logoutTask = null;
        endForceLogoutSession();
      });

    return logoutTask;
  }

  async function fetchUserInfo() {
    try {
      // 优先走 applicationConfiguration（后端无 /user/info）
      const { getApplicationConfigurationApi } = await import('#/api/core/auth');
      const configuration = await getApplicationConfigurationApi();
      const currentUser = configuration?.currentUser;
      if (currentUser) {
        const prev = userStore.userInfo;
        const userInfo = {
          ...(prev ?? {}),
          id: currentUser.id ?? prev?.id,
          userId: String(currentUser.id ?? prev?.id ?? ''),
          userName: currentUser.userName || prev?.userName || '',
          username: currentUser.userName || prev?.username || '',
          name: currentUser.name ?? prev?.name ?? null,
          realName: currentUser.name || prev?.realName || currentUser.userName || '',
          email: currentUser.email || prev?.email || '',
          phoneNumber: currentUser.phoneNumber ?? prev?.phoneNumber ?? null,
          avatar: prev?.avatar || '',
          roles: currentUser.roles || [],
          practitionerId: currentUser.practitionerId ?? prev?.practitionerId,
          organizationId: currentUser.organizationId ?? prev?.organizationId,
        };
        userStore.setUserInfo(userInfo as any);
        if (currentUser.roles?.length) {
          userStore.setUserRoles(currentUser.roles);
        }
        syncCanFinanceApproveFromConfiguration(configuration);
        syncCanMrmsAdminFromConfiguration(configuration);
        return userInfo as any;
      }
      return null;
    } catch (error) {
      console.error('Failed to fetch user info:', error);
      // 兼容旧实现：若配置接口失败再尝试 /user/info
      try {
        const response = await getUserInfoApi();
        const userData = (response as any).data || response;
        if (userData) {
          const userInfo: AuthApi.LoginUser = {
            ...userData,
            userId: String(userData.userId || userData.id || ''),
            username: userData.userName || userData.username || '',
            realName: userData.nickName || userData.realName || userData.name || '',
            avatar: userData.avatar || '',
            roles: userData.roles?.map((role: any) => role.roleKey || role.roleName || role) || [],
          } as any;
          userStore.setUserInfo(userInfo as any);
          return userInfo;
        }
      } catch (fallbackError) {
        console.error('Failed to fetch user info fallback:', fallbackError);
      }
      return null;
    }
  }

  function $reset() {
    loginLoading.value = false;
  }

  /**
   * 401 / 会话失效后的便捷重登：重新登录并拿到新 Token（尽量恢复原范围、留在当前页）。
   */
  async function reLoginAcquireToken(params: Recordable<any>) {
    const { reLoginAcquireToken: acquire } = await import('#/utils/auth/re-login-acquire-token');
    return acquire(params as any);
  }

  return {
    $reset,
    authLogin,
    reLoginAcquireToken,
    fetchUserInfo,
    getSelectedHospital,
    getSelectedHospitalName,
    getPlatformAdmin,
    getCanFinanceApprove,
    getCanMrmsAdmin,
    getSelectedOrganization,
    getSelectedTenant,
    getTenantList,
    isOrganizationUnitSkipped,
    canFinanceApprove,
    canMrmsAdmin,
    loginLoading,
    logout,
    platformAdmin,
    organizationUnitSkipped,
    selectedHospitalId,
    selectedHospitalName,
    selectedOrganizationId,
    selectedTenantId,
    setPlatformAdmin,
    setCanFinanceApprove,
    setCanMrmsAdmin,
    syncCanFinanceApproveFromConfiguration,
    syncCanMrmsAdminFromConfiguration,
    refreshApplicationConfiguration,
    setOrganizationUnitSkipped,
    setSelectedHospital,
    setSelectedOrganization,
    setSelectedTenant,
    setTenantList,
    tenantList,
  };
});
