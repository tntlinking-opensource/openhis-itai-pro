<script lang="ts" setup>
import type { AuthApi } from '#/api/core/auth';
import type { LoginScopeHospital, LoginScopeOrganization } from '#/utils/auth/login-scope-flow';

import { computed, nextTick, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';

import { useAccessStore, useUserStore } from '@zxplat/stores';

import { ElButton, ElInput, ElMessage } from 'element-plus';

import { loginByOrgApi } from '#/api/core/auth';
import { getMenuTreeByLoginUserApi } from '#/api/core/system/menu';
import { resolvePostLoginPath } from '#/constants/app';
import { useAuthStore } from '#/store';
import { convertMenuData } from '#/utils/auth/convert-menu-data';
import {
  LOGIN_DEPARTMENT_LOAD_FAILED_MESSAGE,
  LOGIN_NO_DEPARTMENT_MESSAGE,
  resolveDepartmentOutcomeFromList,
  resolveDepartmentsAfterHospital,
  resolveLoginScopeAfterTenant,
} from '#/utils/auth/login-scope-flow';
import { requireLoginScopeReady } from '#/utils/auth/require-login-scope-ready';

import '../medical-tech/mobile-medical-tech.css';

defineOptions({ name: 'MobileLogin' });

const authStore = useAuthStore();
const accessStore = useAccessStore();
const userStore = useUserStore();
const router = useRouter();

const userName = ref('');
const password = ref('');
const submitting = ref(false);

const loginSuccess = ref(false);
const showTenantList = ref(false);
const showHospitalList = ref(false);
const showOrganizationList = ref(false);
const organizationLoading = ref(false);
const selectedTenantId = ref<number | string>();
const selectedHospitalId = ref<number | string>();
const selectedOrganizationId = ref<number | string>();

const tenants = ref<
  Array<{
    code?: string;
    description?: string;
    id: number;
    name: string;
  }>
>([]);
const hospitals = ref<LoginScopeHospital[]>([]);
const organizations = ref<LoginScopeOrganization[]>([]);
const departmentStepHint = ref('');
const scopeLoadingMessage = ref('正在进入系统...');

const showScopeLoading = computed(
  () =>
    loginSuccess.value &&
    !showTenantList.value &&
    !showHospitalList.value &&
    !showOrganizationList.value,
);

const stepTitle = computed(() => {
  if (!loginSuccess.value) return '医技执行登录';
  if (showTenantList.value) return '选择租户';
  if (showHospitalList.value) return '选择医院';
  if (showOrganizationList.value) return '选择科室';
  return '正在进入';
});

function transformTenantData(apiData: AuthApi.TenantInfo[]) {
  return apiData.map((item) => ({
    id: item.id,
    name: item.name,
    code: item.code,
    description: item.description || undefined,
  }));
}

function sameTenantId(a: number | string | undefined, b: number | string | undefined): boolean {
  if (a === undefined || b === undefined) return false;
  return String(a) === String(b);
}

function revertAfterNoDepartment(options?: { fromHospital?: boolean }) {
  selectedOrganizationId.value = undefined;
  authStore.setSelectedOrganization('');
  showOrganizationList.value = false;

  if (options?.fromHospital && hospitals.value.length > 1) {
    selectedHospitalId.value = undefined;
    authStore.setSelectedHospital('');
    showHospitalList.value = true;
    return;
  }

  showHospitalList.value = false;
  if (tenants.value.length > 1) {
    showTenantList.value = true;
    return;
  }

  selectedTenantId.value = undefined;
  authStore.setSelectedTenant('');
  authStore.setSelectedHospital('');
  loginSuccess.value = false;
}

async function applyDepartmentOutcome(
  outcome: import('#/utils/auth/login-scope-flow').LoginDepartmentStepOutcome,
) {
  if (outcome.kind === 'auto') {
    await handleOrganizationChange(outcome.department);
    return;
  }
  if (outcome.kind === 'pick') {
    loginSuccess.value = true;
    organizations.value = outcome.departments;
    showOrganizationList.value = true;
    await nextTick();
    return;
  }
  organizations.value = [];
  if (outcome.kind === 'empty') {
    await proceedToSystemWithoutOrganization();
    return;
  }
  loginSuccess.value = true;
  showOrganizationList.value = true;
  departmentStepHint.value = outcome.message || LOGIN_DEPARTMENT_LOAD_FAILED_MESSAGE;
  ElMessage.error(departmentStepHint.value);
}

async function handleLogin() {
  const name = userName.value.trim();
  if (!name) {
    ElMessage.warning('请输入账号');
    return;
  }
  if (!password.value) {
    ElMessage.warning('请输入密码');
    return;
  }
  submitting.value = true;
  try {
    await authStore.authLogin(
      { userName: name, password: password.value },
      async ({ tenants: tenantsList, userInfo, configuration }) => {
        if (userInfo) {
          userStore.setUserInfo({
            ...userInfo,
            roles: configuration?.currentUser?.roles,
          } as any);
        }
        if (configuration?.currentUser?.roles?.length) {
          userStore.setUserRoles(configuration.currentUser.roles);
        }
        if (configuration?.auth.grantedPolicies) {
          const permissions = configuration.auth.grantedPolicies;
          accessStore.setAccessCodes(Object.keys(permissions).filter((k) => permissions[k]));
        }

        if (tenantsList && tenantsList.length > 0) {
          tenants.value = transformTenantData(tenantsList);
          if (tenantsList.length === 1) {
            await handleTenantSelect(tenants.value[0]);
            return;
          }
          loginSuccess.value = true;
          showTenantList.value = true;
          return;
        }
        loginSuccess.value = true;
        showTenantList.value = true;
      },
    );
  } catch (error: any) {
    loginSuccess.value = false;
    const errorMessage =
      error?.response?.data?.msg ||
      error?.response?.data?.message ||
      error?.message ||
      error?.msg ||
      '登录失败，请稍后重试';
    ElMessage.error(errorMessage);
  } finally {
    submitting.value = false;
  }
}

async function handleTenantSelect(tenant: { id: number | string; name?: string }) {
  if (
    sameTenantId(selectedTenantId.value, tenant.id) &&
    (showHospitalList.value || showOrganizationList.value)
  ) {
    return;
  }

  selectedTenantId.value = tenant.id;
  authStore.setSelectedTenant(String(tenant.id));
  selectedHospitalId.value = undefined;
  authStore.setSelectedHospital('');
  selectedOrganizationId.value = undefined;
  authStore.setSelectedOrganization('');
  authStore.setOrganizationUnitSkipped(false);
  showTenantList.value = false;
  showHospitalList.value = false;
  showOrganizationList.value = false;
  organizationLoading.value = true;

  try {
    const scope = await resolveLoginScopeAfterTenant(tenant.id);
    hospitals.value = scope.hospitals;
    if (scope.hospitals.length > 1) {
      loginSuccess.value = true;
      await nextTick();
      showHospitalList.value = true;
      return;
    }
    if (scope.hospitals.length === 1) {
      selectedHospitalId.value = scope.hospitals[0]!.id;
      authStore.setSelectedHospital(
        String(scope.hospitals[0]!.id),
        String(scope.hospitals[0]!.name ?? '').trim(),
      );
    }
    await applyDepartmentOutcome(resolveDepartmentOutcomeFromList(scope.departments));
  } catch (error: unknown) {
    console.error('Failed to resolve hospitals:', error);
    const message =
      error instanceof Error
        ? error.message
        : (error as { message?: string })?.message || '获取医院列表失败，请稍后重试';
    ElMessage.error(message);
    if (tenants.value.length > 1) {
      loginSuccess.value = true;
      showTenantList.value = true;
    } else {
      selectedTenantId.value = undefined;
      authStore.setSelectedTenant('');
      loginSuccess.value = false;
    }
  } finally {
    organizationLoading.value = false;
  }
}

async function handleHospitalSelect(hospital: LoginScopeHospital) {
  selectedHospitalId.value = hospital.id;
  authStore.setSelectedHospital(String(hospital.id), String(hospital.name ?? '').trim());
  showHospitalList.value = false;
  organizationLoading.value = true;
  try {
    const outcome = await resolveDepartmentsAfterHospital(hospital.id);
    await applyDepartmentOutcome(outcome);
  } catch (error: unknown) {
    console.error('Failed to select hospital:', error);
    const message =
      error instanceof Error
        ? error.message
        : (error as { message?: string })?.message || '选择医院失败，请稍后重试';
    ElMessage.error(message);
    showOrganizationList.value = false;
    showHospitalList.value = true;
  } finally {
    organizationLoading.value = false;
  }
}

function handleBackFromHospitalList() {
  showHospitalList.value = false;
  selectedHospitalId.value = undefined;
  authStore.setSelectedHospital('');
  if (tenants.value.length > 1) {
    showTenantList.value = true;
  } else {
    loginSuccess.value = false;
  }
}

function handleScopeLoadingBack() {
  organizationLoading.value = false;
  departmentStepHint.value = '';
  scopeLoadingMessage.value = '正在进入系统...';
  if (hospitals.value.length > 1) {
    showHospitalList.value = true;
    return;
  }
  if (tenants.value.length > 1) {
    showTenantList.value = true;
    return;
  }
  handleBackToLoginForm();
}

function handleBackToLoginForm() {
  showTenantList.value = false;
  showHospitalList.value = false;
  showOrganizationList.value = false;
  organizationLoading.value = false;
  departmentStepHint.value = '';
  scopeLoadingMessage.value = '正在进入系统...';
  selectedTenantId.value = undefined;
  selectedHospitalId.value = undefined;
  selectedOrganizationId.value = undefined;
  authStore.setSelectedTenant('');
  authStore.setSelectedHospital('');
  authStore.setSelectedOrganization('');
  authStore.setOrganizationUnitSkipped(false);
  authStore.setPlatformAdmin(false);
  loginSuccess.value = false;
}

function handleBackFromOrganizationList() {
  showOrganizationList.value = false;
  departmentStepHint.value = '';
  selectedOrganizationId.value = undefined;
  authStore.setSelectedOrganization('');
  if (hospitals.value.length > 1) {
    showHospitalList.value = true;
  } else if (tenants.value.length > 1) {
    showTenantList.value = true;
  } else {
    loginSuccess.value = false;
  }
}

function handleBackFromTenantList() {
  showTenantList.value = false;
  selectedTenantId.value = undefined;
  authStore.setSelectedTenant('');
  loginSuccess.value = false;
}

async function handleOrganizationChange(organization: LoginScopeOrganization) {
  selectedOrganizationId.value = organization.id;
  try {
    await proceedToSystem(String(organization.id));
  } catch {
    selectedOrganizationId.value = undefined;
    authStore.setSelectedOrganization('');
    showOrganizationList.value = true;
  }
}

async function proceedToSystem(organizationId: string) {
  if (!organizationId) {
    ElMessage.warning(LOGIN_NO_DEPARTMENT_MESSAGE);
    revertAfterNoDepartment();
    return;
  }

  try {
    await loginByOrgApi({
      organizationUnitId: organizationId,
    });
    authStore.setSelectedOrganization(organizationId);
    authStore.setOrganizationUnitSkipped(false);
    await finishLoginAndNavigate();
  } catch (error) {
    console.error('Failed to proceed to system:', error);
    authStore.setSelectedOrganization('');
    const message =
      error instanceof Error
        ? error.message
        : (error as { message?: string })?.message || '选择科室失败，请重试';
    ElMessage.error(message);
    throw error;
  }
}

async function proceedToSystemWithoutOrganization() {
  try {
    authStore.setOrganizationUnitSkipped(true);
    authStore.setSelectedOrganization('');
    await finishLoginAndNavigate();
  } catch (error) {
    console.error('Failed to bootstrap login without organization:', error);
    authStore.setOrganizationUnitSkipped(false);
    const message =
      error instanceof Error
        ? error.message
        : (error as { message?: string })?.message || '进入系统失败，请稍后重试';
    ElMessage.error(message);
    revertAfterNoDepartment();
    throw error;
  }
}

async function finishLoginAndNavigate() {
  const menus = await getMenuTreeByLoginUserApi();
  void authStore.refreshApplicationConfiguration();
  const menuData = menus || [];
  const convertedMenus = convertMenuData(menuData);

  accessStore.setIsAccessChecked(false);

  const [{ generateAccess }, { getAccessRoutes }] = await Promise.all([
    import('#/router/access'),
    import('#/router/routes'),
  ]);

  const { accessibleMenus, accessibleRoutes } = await generateAccess({
    roles: [],
    router,
    routes: await getAccessRoutes(),
    menuData: convertedMenus,
  });

  accessStore.setAccessMenus(accessibleMenus);
  accessStore.setAccessRoutes(accessibleRoutes);
  accessStore.setIsAccessChecked(true);

  await nextTick();

  if (accessStore.loginExpired) {
    accessStore.setLoginExpired(false);
    ElMessage.success('登录成功');
    return;
  }

  const redirectParam = router.currentRoute.value.query?.redirect as string | undefined;
  const targetPath = resolvePostLoginPath(redirectParam, { mobileDefault: true });
  await router.replace(targetPath);
}

onMounted(async () => {
  if (!accessStore.accessToken) {
    return;
  }

  const selectedTenant = authStore.getSelectedTenant();
  const selectedOrganization = authStore.getSelectedOrganization();
  if (selectedTenant && (selectedOrganization || authStore.isOrganizationUnitSkipped())) {
    try {
      await requireLoginScopeReady();
      return;
    } catch {
      authStore.setSelectedOrganization('');
      authStore.setOrganizationUnitSkipped(false);
    }
  }

  const storedTenants = authStore.getTenantList();
  if (storedTenants.length > 0) {
    tenants.value = transformTenantData(storedTenants);
    loginSuccess.value = true;

    if (selectedTenant && !authStore.getSelectedOrganization()) {
      selectedTenantId.value = selectedTenant;
      await handleTenantSelect({ id: selectedTenant });
    } else if (!selectedTenant) {
      if (storedTenants.length === 1) {
        await handleTenantSelect(tenants.value[0]!);
      } else {
        showTenantList.value = true;
      }
    }
  }
});
</script>

<template>
  <div class="m-mt-page m-mt-login">
    <header class="m-mt-login__hero">
      <h1 class="m-mt-login__brand">医技执行</h1>
      <p class="m-mt-login__subtitle">{{ stepTitle }}</p>
    </header>

    <main class="m-mt-login__body">
      <template v-if="!loginSuccess">
        <label class="m-mt-field">
          <span class="m-mt-field__label">账号</span>
          <ElInput
            v-model="userName"
            autocomplete="username"
            class="m-mt-field__control"
            clearable
            placeholder="请输入账号"
            size="large"
            @keyup.enter="handleLogin"
          />
        </label>
        <label class="m-mt-field">
          <span class="m-mt-field__label">密码</span>
          <ElInput
            v-model="password"
            autocomplete="current-password"
            class="m-mt-field__control"
            placeholder="请输入密码"
            show-password
            size="large"
            type="password"
            @keyup.enter="handleLogin"
          />
        </label>
        <ElButton
          class="m-mt-btn-block"
          :loading="submitting || authStore.loginLoading"
          size="large"
          type="primary"
          @click="handleLogin"
        >
          登录
        </ElButton>
      </template>

      <template v-else-if="showTenantList">
        <button
          v-for="tenant in tenants"
          :key="String(tenant.id)"
          class="m-mt-option-card"
          type="button"
          @click="handleTenantSelect(tenant)"
        >
          <span class="m-mt-option-card__title">{{ tenant.name }}</span>
          <span v-if="tenant.code" class="m-mt-option-card__meta">{{ tenant.code }}</span>
        </button>
        <ElButton class="m-mt-btn-block" size="large" @click="handleBackFromTenantList">
          返回
        </ElButton>
      </template>

      <template v-else-if="showHospitalList">
        <button
          v-for="hospital in hospitals"
          :key="String(hospital.id)"
          class="m-mt-option-card"
          type="button"
          @click="handleHospitalSelect(hospital)"
        >
          <span class="m-mt-option-card__title">{{ hospital.name }}</span>
          <span v-if="hospital.code" class="m-mt-option-card__meta">{{ hospital.code }}</span>
        </button>
        <ElButton class="m-mt-btn-block" size="large" @click="handleBackFromHospitalList">
          返回
        </ElButton>
      </template>

      <template v-else-if="showOrganizationList">
        <p v-if="departmentStepHint" class="m-mt-hint m-mt-hint--warn">
          {{ departmentStepHint }}
        </p>
        <button
          v-for="org in organizations"
          :key="String(org.id)"
          class="m-mt-option-card"
          type="button"
          @click="handleOrganizationChange(org)"
        >
          <span class="m-mt-option-card__title">{{ org.name }}</span>
          <span v-if="org.code" class="m-mt-option-card__meta">{{ org.code }}</span>
        </button>
        <ElButton class="m-mt-btn-block" size="large" @click="handleBackFromOrganizationList">
          返回
        </ElButton>
      </template>

      <template v-else-if="showScopeLoading">
        <p class="m-mt-hint">{{ organizationLoading ? '加载中…' : scopeLoadingMessage }}</p>
        <ElButton class="m-mt-btn-block" size="large" @click="handleScopeLoadingBack">
          返回
        </ElButton>
      </template>

      <template v-else>
        <p class="m-mt-hint">登录步骤异常，请返回重试</p>
        <ElButton class="m-mt-btn-block" size="large" type="primary" @click="handleBackToLoginForm">
          返回登录
        </ElButton>
      </template>
    </main>
  </div>
</template>
