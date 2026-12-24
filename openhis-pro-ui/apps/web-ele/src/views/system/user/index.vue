<script lang="ts" setup>
/**
 * 系统管理 · 用户列表（L2）：删 TableLayout，换 L2ListShell。
 */
import type { ResponsibilityDept } from '#/api/core/common';
import type { RoleInfo } from '#/api/user/role';
import type { UserInfo, UserListParams } from '#/api/user/user';

import { computed, onMounted, reactive, ref } from 'vue';

import { Page } from '@zxplat/common-ui';
import { useAccess } from '@zxplat/access';

import {
  ElButton,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import { getTreeForResponsibilityDeptApi } from '#/api/core/common';
import { getRoleListApi } from '#/api/user/role';
import {
  deleteUserApi,
  disableUserApi,
  enableUserApi,
  getUserListApi,
  getUserRolesApi,
  unlockUserApi,
} from '#/api/user/user';
import { unwrapApiList } from '#/utils/api/unwrap-api-list';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import ChangePasswordDialog from './components/change-password-dialog.vue';
import ImpersonateConfirmDialog from './components/impersonate-confirm-dialog.vue';
import UserFormDialog from './components/user-form-dialog.vue';

defineOptions({
  name: 'UserList',
});

const { hasAccessByCodes } = useAccess();
const canImpersonate = computed(() => hasAccessByCodes(['Identity.Users.Impersonate']));

/** 列表行：在用户基础信息上附带角色展示名 */
interface UserTableRow extends UserInfo {
  roleNames?: string;
}

interface RoleSelectOption {
  label: string;
  value: string;
}

const initQueryParams: UserListParams = {
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  isActive: undefined,
  isLockedOut: undefined,
  roleIds: [],
  organizationId: undefined,
};

const queryParams = reactive<UserListParams>({ ...initQueryParams, roleIds: [] });

const tableData = ref<UserTableRow[]>([]);
const loading = ref(false);
const total = ref(0);
const roleOptions = ref<RoleSelectOption[]>([]);
const departmentOptions = ref<RoleSelectOption[]>([]);

const selectedRows = ref<UserInfo[]>([]);

const dialogVisible = ref(false);
const currentUser = ref<null | UserInfo>(null);

const changePasswordDialogVisible = ref(false);
const currentPasswordUser = ref<null | UserInfo>(null);

const impersonateDialogVisible = ref(false);
const impersonateTargetUser = ref<null | UserInfo>(null);

/** 跨页连续序号 */
function rowIndexMethod(index: number) {
  return (queryParams.pageNo - 1) * (queryParams.pageSize || 20) + index + 1;
}

/** 空单元格统一 -- */
function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

/** 批量补全用户角色展示名 */
async function enrichUsersWithRoles(users: UserInfo[]): Promise<UserTableRow[]> {
  if (!users.length) {
    return [];
  }
  return Promise.all(
    users.map(async (user) => {
      try {
        const roles = await getUserRolesApi({
          value: preserveApiIdForRequest(user.id) ?? user.id,
        });
        const names = (Array.isArray(roles) ? roles : [])
          .map((role) => role.displayName || role.name)
          .filter(Boolean);
        return {
          ...user,
          roleNames: names.length ? names.join('、') : '--',
        };
      } catch {
        return {
          ...user,
          roleNames: '--',
        };
      }
    }),
  );
}

/** 从角色实体安全取出字符串主键，避免雪花 Long 精度丢失 */
function roleIdFromRole(role: Pick<RoleInfo, 'id'> | { id?: unknown }): string | undefined {
  return preserveApiIdForRequest(role.id);
}

/** 加载角色下拉选项（筛选用） */
async function loadRoleOptions() {
  try {
    const response = await getRoleListApi({
      pageNo: 1,
      pageSize: 1000,
    });
    const roles = response.content ?? [];
    // 仅保留能解析出主键的角色
    roleOptions.value = roles
      .map((role) => {
        const value = roleIdFromRole(role);
        if (!value) {
          return null;
        }
        return {
          label: role.displayName || role.name,
          value,
        };
      })
      .filter((item): item is RoleSelectOption => !!item);
  } catch {
    roleOptions.value = [];
  }
}

/**
 * 判断节点是否为科室层级（排除医院根）。
 * 兼容数字 2、code=DEPARTMENT。
 */
function isDepartmentTypeEnum(typeEnum: unknown): boolean {
  if (typeEnum === 2 || typeEnum === '2') {
    return true;
  }
  if (typeof typeEnum === 'string' && typeEnum.toUpperCase() === 'DEPARTMENT') {
    return true;
  }
  return false;
}

/** 将责任科室树拍平为可搜索下拉（仅真实科室节点，主键保持 string） */
function flattenDepartmentOptions(nodes: ResponsibilityDept[] | undefined): RoleSelectOption[] {
  if (!nodes?.length) {
    return [];
  }
  const options: RoleSelectOption[] = [];
  for (const node of nodes) {
    const id = preserveApiIdForRequest(node.id);
    if (id && isDepartmentTypeEnum(node.typeEnum) && node.name) {
      options.push({ label: node.name, value: id });
    }
    if (node.children?.length) {
      options.push(...flattenDepartmentOptions(node.children));
    }
  }
  return options;
}

/** 加载出诊科室下拉（与用户编辑「出诊科室」同源树） */
async function loadDepartmentOptions() {
  try {
    const data = unwrapApiList<ResponsibilityDept>(await getTreeForResponsibilityDeptApi());
    departmentOptions.value = flattenDepartmentOptions(data);
  } catch {
    departmentOptions.value = [];
  }
}

/** 规范化查询用的角色 id 列表 */
function normalizeQueryRoleIds(roleIds: unknown): string[] {
  if (!Array.isArray(roleIds)) {
    return [];
  }
  const normalized: string[] = [];
  for (const id of roleIds) {
    const preserved = preserveApiIdForRequest(id);
    if (preserved) {
      normalized.push(preserved);
    }
  }
  return normalized;
}

/** 按当前筛选条件分页加载用户列表 */
async function loadData() {
  loading.value = true;
  try {
    const roleIds = normalizeQueryRoleIds(queryParams.roleIds);
    let roleIdsForQuery: string[] | undefined;
    if (roleIds.length > 0) {
      roleIdsForQuery = roleIds;
    }
    const organizationId = preserveApiIdForRequest(queryParams.organizationId);
    const response = await getUserListApi({
      pageNo: queryParams.pageNo,
      pageSize: queryParams.pageSize,
      keyword: queryParams.keyword,
      isActive: queryParams.isActive,
      isLockedOut: queryParams.isLockedOut,
      roleIds: roleIdsForQuery,
      organizationId,
    });
    tableData.value = await enrichUsersWithRoles(response.content ?? []);
    // totalCount 可能为数字字符串；不 Number 化时 EP 分页控件会消失
    total.value = Number(response.totalCount) || 0;
  } catch {
    ElMessage.error('加载数据失败，请稍后重试');
    tableData.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

/** 点搜索：回到第一页 */
function handleSearch() {
  queryParams.pageNo = 1;
  void loadData();
}

/** 关键词回车 */
function handleKeywordEnter() {
  handleSearch();
}

/** 下拉变更即搜 */
function handleFilterChange() {
  handleSearch();
}

/** 底栏分页 */
function handlePagination(pagination: { limit: number; page: number }) {
  queryParams.pageSize = pagination.limit;
  queryParams.pageNo = pagination.page;
  void loadData();
}

/** 重置筛选 */
function handleReset() {
  Object.assign(queryParams, { ...initQueryParams, roleIds: [] });
  void loadData();
}

/** 勾选行变化 */
function handleSelectionChange(selection: UserInfo[]) {
  selectedRows.value = selection;
}

/** 打开新增 */
function handleAdd() {
  currentUser.value = null;
  dialogVisible.value = true;
}

/** 打开编辑 */
function handleEdit(row: UserInfo) {
  currentUser.value = row;
  dialogVisible.value = true;
}

/** 打开改密 */
function handleChangePassword(row: UserInfo) {
  currentPasswordUser.value = row;
  changePasswordDialogVisible.value = true;
}

/** 打开代理登录确认 */
function handleImpersonate(row: UserInfo) {
  if (!row.isActive) {
    ElMessage.warning('该用户已禁用，无法代理登录');
    return;
  }
  impersonateTargetUser.value = row;
  impersonateDialogVisible.value = true;
}

/** 表单保存成功 */
function handleDialogSuccess() {
  void loadData();
}

/** 改密成功 */
function handleChangePasswordSuccess() {
  void loadData();
}

/** 是否系统 admin（禁删/改密等） */
function isAdminUser(user: UserInfo) {
  return user.userName === 'admin' || user.userName?.toLowerCase() === 'admin';
}

/** 从错误对象取可读文案 */
function resolveErrorMessage(error: unknown, fallback: string): string {
  const err = error as {
    message?: string;
    msg?: string;
    response?: { data?: { message?: string; msg?: string } };
  };
  return (
    err?.response?.data?.msg ||
    err?.response?.data?.message ||
    err?.message ||
    err?.msg ||
    fallback
  );
}

/** 解锁用户 */
async function handleUnlock(row: UserInfo) {
  try {
    await ElMessageBox.confirm('确定要解锁该用户吗？', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    });
    await unlockUserApi({ id: row.id });
    ElMessage.success('解锁成功');
    void loadData();
  } catch (error: unknown) {
    if (error !== 'cancel') {
      ElMessage.error(resolveErrorMessage(error, '解锁失败，请稍后重试'));
    }
  }
}

/** 启用用户 */
async function handleEnable(row: UserInfo) {
  try {
    await ElMessageBox.confirm('确定要启用该用户吗？', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    });
    await enableUserApi({ id: row.id });
    ElMessage.success('启用成功');
    void loadData();
  } catch (error: unknown) {
    if (error !== 'cancel') {
      ElMessage.error(resolveErrorMessage(error, '启用失败，请稍后重试'));
    }
  }
}

/** 停用用户 */
async function handleDisable(row: UserInfo) {
  try {
    await ElMessageBox.confirm('确定要停用该用户吗？', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    });
    await disableUserApi({ id: row.id });
    ElMessage.success('停用成功');
    void loadData();
  } catch (error: unknown) {
    if (error !== 'cancel') {
      ElMessage.error(resolveErrorMessage(error, '停用失败，请稍后重试'));
    }
  }
}

/** 删除用户 */
async function handleDelete(row: UserInfo) {
  if (isAdminUser(row)) {
    ElMessage.warning('admin用户不允许删除');
    return;
  }
  try {
    await ElMessageBox.confirm('确定要删除该用户吗？删除后无法恢复！', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    });
    await deleteUserApi({ id: row.id });
    ElMessage.success('删除成功');
    void loadData();
  } catch (error: unknown) {
    if (error !== 'cancel') {
      ElMessage.error(resolveErrorMessage(error, '删除失败，请稍后重试'));
    }
  }
}

onMounted(() => {
  void loadRoleOptions();
  void loadDepartmentOptions();
  void loadData();
});
</script>

<template>
  <Page
    auto-content-height
    content-class="relative flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0"
  >
    <L2ListShell
      :total="total"
      :page-no="queryParams.pageNo"
      :page-size="queryParams.pageSize || 20"
      :page-sizes="[10, 20, 50]"
      @pagination="handlePagination"
    >
      <template #query>
        <L2QueryBar :searching="loading" @search="handleSearch" @reset="handleReset">
          <L2QueryField label="关键词">
            <ElInput
              v-model="queryParams.keyword"
              clearable
              placeholder="用户名或姓名"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="角色">
            <ElSelect
              v-model="queryParams.roleIds"
              multiple
              collapse-tags
              collapse-tags-tooltip
              clearable
              filterable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="item in roleOptions"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="科室">
            <ElSelect
              v-model="queryParams.organizationId"
              clearable
              filterable
              placeholder="出诊科室"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="item in departmentOptions"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="状态">
            <ElSelect
              v-model="queryParams.isActive"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption label="启用" :value="1" />
              <ElOption label="禁用" :value="0" />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="锁定状态">
            <ElSelect
              v-model="queryParams.isLockedOut"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption label="锁定" :value="1" />
              <ElOption label="未锁定" :value="0" />
            </ElSelect>
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template #toolbar>
        <ElButton type="primary" @click="handleAdd">新增</ElButton>
      </template>

      <ElTable
        v-loading="loading"
        class="h-full"
        height="100%"
        :data="tableData"
        border
        stripe
        row-key="id"
        highlight-current-row
        :header-cell-style="{
          background: '#f5f7fa',
          color: '#303133',
          fontWeight: '600',
          borderColor: '#b0b5bf',
        }"
        :cell-style="{ borderColor: '#b0b5bf' }"
        @selection-change="handleSelectionChange"
      >
        <ElTableColumn type="selection" width="50" align="center" fixed="left" />
        <ElTableColumn
          type="index"
          label="序号"
          width="56"
          align="center"
          :index="rowIndexMethod"
        />
        <ElTableColumn prop="userName" label="用户名" width="100" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.userName) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="name" label="姓名" width="100" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.name) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="roleNames" label="角色" min-width="140" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.roleNames) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="phoneNumber" label="手机号" width="140" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.phoneNumber) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="email" label="邮箱" min-width="160" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.email) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="isActive" label="状态" width="90" align="center">
          <template #default="{ row }">
            <ElTag :type="row.isActive ? 'success' : 'warning'" effect="plain">
              {{ row.isActive ? '启用' : '禁用' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="isLockedOut" label="锁定状态" width="100" align="center">
          <template #default="{ row }">
            <ElTag :type="row.isLockedOut ? 'danger' : 'success'" effect="plain">
              {{ row.isLockedOut ? '已锁定' : '未锁定' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="accessFailedCount" label="登录失败次数" width="120" align="center">
          <template #default="{ row }">
            {{ row.accessFailedCount ?? '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="lockoutEnd" label="锁定结束时间" width="170" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.lockoutEnd) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="createdAt" label="创建时间" width="170" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.createdAt) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="updatedAt" label="更新时间" width="170" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.updatedAt) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="280" align="center" fixed="right">
          <template #default="{ row }">
            <div class="user-list__actions inline-flex flex-wrap items-center gap-x-2 gap-y-1">
              <ElButton link type="primary" @click="handleEdit(row)">编辑</ElButton>
              <ElButton
                v-if="canImpersonate && row.isActive"
                link
                type="warning"
                @click="handleImpersonate(row)"
              >
                代理登录
              </ElButton>
              <ElButton
                v-if="!isAdminUser(row)"
                link
                type="primary"
                @click="handleChangePassword(row)"
              >
                改密
              </ElButton>
              <ElButton v-if="row.isLockedOut" link type="info" @click="handleUnlock(row)">
                解锁
              </ElButton>
              <ElButton
                v-if="!row.isActive && !isAdminUser(row)"
                link
                type="success"
                @click="handleEnable(row)"
              >
                启用
              </ElButton>
              <ElButton
                v-if="row.isActive && !isAdminUser(row)"
                link
                type="warning"
                @click="handleDisable(row)"
              >
                停用
              </ElButton>
              <ElButton v-if="!isAdminUser(row)" link type="danger" @click="handleDelete(row)">
                删除
              </ElButton>
            </div>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <UserFormDialog v-model="dialogVisible" :user="currentUser" @success="handleDialogSuccess" />
    <ChangePasswordDialog
      v-model="changePasswordDialogVisible"
      :user="currentPasswordUser"
      @success="handleChangePasswordSuccess"
    />
    <ImpersonateConfirmDialog v-model="impersonateDialogVisible" :user="impersonateTargetUser" />
  </Page>
</template>

<style scoped>
.user-list__actions :deep(.el-button + .el-button) {
  margin-left: 0;
}
</style>
