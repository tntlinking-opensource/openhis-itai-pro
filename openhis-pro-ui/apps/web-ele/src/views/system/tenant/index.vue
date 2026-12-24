<script lang="ts" setup>
/**
 * 租户列表（L2）+ 右侧租户用户：双栏保留原交互。
 */
import type { TenantInfo, TenantListParams } from '#/api/core/system/tenant';
import type { UserInfo } from '#/api/user/user';

import { onMounted, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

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

import {
  assignUsersToTenantApi,
  deleteTenantApi,
  getTenantListApi,
  getTenantUsersApi,
  removeUsersApi,
} from '#/api/core/system/tenant';
import UserSelectDialog from '#/components/select-user-dialog.vue';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import EditDialog from './edit-dialog.vue';

defineOptions({
  name: 'TenantList',
});

const queryParams = ref<TenantListParams>({
  pageNo: 1,
  pageSize: 20,
  code: '',
  keyword: '',
  isActive: undefined,
});

const tableData = ref<TenantInfo[]>([]);
const loading = ref(false);
const total = ref(0);

const dialogVisible = ref(false);
const dialogFormData = ref<Partial<TenantInfo>>({});

const selectedTenant = ref<null | TenantInfo>(null);

const userList = ref<UserInfo[]>([]);
const userLoading = ref(false);
const selectedUserIds = ref<string[]>([]);

const selectedUserIdsForAdd = ref<string[]>([]);
const userSelectDialogRef = ref<InstanceType<typeof UserSelectDialog> | null>(null);

/** 跨页连续序号 */
function rowIndexMethod(index: number) {
  return (queryParams.value.pageNo - 1) * (queryParams.value.pageSize || 20) + index + 1;
}

/** 空单元格统一 -- */
function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

/** 拉取租户分页列表 */
async function loadData() {
  loading.value = true;
  try {
    const response = await getTenantListApi({
      pageNo: queryParams.value.pageNo,
      pageSize: queryParams.value.pageSize,
      code: queryParams.value.code,
      keyword: queryParams.value.keyword,
      isActive: queryParams.value.isActive,
    });
    tableData.value = response.content || [];
    total.value = Number(response.totalCount) || 0;
    selectedTenant.value = tableData.value[0] || null;
    void loadUserList();
  } catch {
    ElMessage.error('加载数据失败，请稍后重试');
    tableData.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

/** 查询（回到第一页） */
function handleSearch() {
  queryParams.value.pageNo = 1;
  void loadData();
}

/** 输入框回车搜索 */
function handleKeywordEnter() {
  handleSearch();
}

/** 状态下拉变更即搜 */
function handleStatusChange() {
  handleSearch();
}

/** 重置筛选 */
function handleReset() {
  queryParams.value = {
    pageNo: 1,
    pageSize: 20,
    code: '',
    keyword: '',
    isActive: undefined,
  };
  void loadData();
}

/** 底栏分页 */
function handlePagination(payload: { page: number; limit: number }) {
  queryParams.value.pageNo = payload.page;
  queryParams.value.pageSize = payload.limit;
  void loadData();
}

/** 打开新增租户 */
function handleAdd() {
  dialogFormData.value = {};
  dialogVisible.value = true;
}

/** 打开编辑租户 */
function handleEdit(row: TenantInfo) {
  dialogFormData.value = { ...row };
  dialogVisible.value = true;
}

/** 删除租户 */
async function handleDelete(row: TenantInfo) {
  if (!row.id) {
    ElMessage.warning('缺少租户ID');
    return;
  }

  try {
    await ElMessageBox.confirm('确定要删除该租户吗？删除后无法恢复！', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    });
    await deleteTenantApi(row.id);
    ElMessage.success('删除成功');
    void loadData();
  } catch (error: unknown) {
    if (error !== 'cancel') {
      const err = error as {
        message?: string;
        msg?: string;
        response?: { data?: { message?: string; msg?: string } };
      };
      const errorMessage =
        err.response?.data?.msg ||
        err.response?.data?.message ||
        err.message ||
        err.msg ||
        '删除失败，请稍后重试';
      ElMessage.error(errorMessage);
    }
  }
}

/** 弹窗保存成功后刷新 */
function handleDialogSuccess() {
  void loadData();
}

/** 加载当前租户下的用户 */
async function loadUserList() {
  if (!selectedTenant.value?.id) {
    userList.value = [];
    return;
  }

  userLoading.value = true;
  try {
    const response = await getTenantUsersApi({
      id: selectedTenant.value.id,
    });
    userList.value = response;
    selectedUserIdsForAdd.value = userList.value.map((user) => user.id);
  } catch {
    ElMessage.error('加载用户列表失败');
    userList.value = [];
  } finally {
    userLoading.value = false;
  }
}

/** 当前行高亮样式 */
function getRowClassName({ row }: { row: Record<string, unknown>; rowIndex: number }) {
  if (selectedTenant.value && row.id === selectedTenant.value.id) {
    return 'selected-tenant-row';
  }
  return '';
}

/** 选中租户并刷新右侧用户 */
function handleSelectTenant(row: TenantInfo) {
  selectedTenant.value = row;
  selectedUserIds.value = [];
  void loadUserList();
}

/** 打开用户选择弹窗 */
async function handleAddUser() {
  if (!selectedTenant.value?.id) {
    ElMessage.warning('请先选择租户');
    return;
  }
  if (userSelectDialogRef.value) {
    userSelectDialogRef.value.openDialog();
  } else {
    console.error('userSelectDialogRef 未找到');
  }
}

/** 确认添加用户到租户 */
async function handleAddUserChange(users: null | UserInfo | UserInfo[]) {
  if (!users) {
    return;
  }

  const usersToAdd = Array.isArray(users) ? users : [users];
  const tenantId = selectedTenant.value?.id;

  if (!tenantId) {
    ElMessage.warning('请先选择租户');
    return;
  }

  try {
    await assignUsersToTenantApi({
      tenantId,
      userIds: usersToAdd.map((user) => user.id.toString()),
    });
    ElMessage.success(`成功添加 ${usersToAdd.length} 个用户到租户`);
    selectedUserIdsForAdd.value = [];
    void loadUserList();
  } catch (error: unknown) {
    const err = error as { msg?: string; message?: string };
    ElMessage.error(err.msg || err.message || '添加用户失败，请稍后重试');
  }
}

/** 批量移除选中用户 */
async function handleRemoveUser() {
  if (!selectedTenant.value?.id || selectedUserIds.value.length === 0) {
    ElMessage.warning('请先选择要移除的用户');
    return;
  }

  try {
    await ElMessageBox.confirm(
      `确定要移除选中的 ${selectedUserIds.value.length} 个用户吗？`,
      '提示',
      {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: 'warning',
      },
    );

    await removeUsersApi({
      tenantId: selectedTenant.value.id,
      userIds: selectedUserIds.value,
    });

    ElMessage.success('移除用户成功');
    selectedUserIds.value = [];
    void loadUserList();
  } catch (error: unknown) {
    if (error !== 'cancel') {
      ElMessage.error('移除用户失败');
    }
  }
}

/** 移除单个用户 */
async function handleRemoveSingleUser(user: UserInfo) {
  if (!selectedTenant.value?.id) {
    ElMessage.warning('请先选择租户');
    return;
  }

  try {
    await ElMessageBox.confirm(`确定要移除用户 "${user.name || user.userName}" 吗？`, '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    });

    await removeUsersApi({ tenantId: selectedTenant.value.id, userIds: [user.id] });

    ElMessage.success('移除用户成功');
    void loadUserList();
  } catch (error: unknown) {
    if (error !== 'cancel') {
      ElMessage.error('移除用户失败');
    }
  }
}

/** 右侧用户表多选变更 */
function handleUserSelectionChange(selection: UserInfo[]) {
  selectedUserIds.value = selection.map((user) => user.id);
}

onMounted(() => {
  void loadData();
});
</script>

<template>
  <Page
    auto-content-height
    content-class="relative flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0"
  >
    <div class="flex min-h-0 flex-1 flex-row gap-2 overflow-hidden">
      <div class="bg-background-card flex min-h-0 w-[66.66%] min-w-0 flex-col overflow-hidden p-2">
        <L2ListShell
          class="min-h-0 flex-1"
          :total="total"
          :page-no="queryParams.pageNo"
          :page-size="queryParams.pageSize || 20"
          :page-sizes="[10, 20, 50]"
          @pagination="handlePagination"
        >
          <template #query>
            <L2QueryBar :searching="loading" @search="handleSearch" @reset="handleReset">
              <L2QueryField label="租户编码">
                <ElInput
                  v-model="queryParams.code"
                  clearable
                  placeholder="请输入租户编码"
                  @keyup.enter="handleKeywordEnter"
                  @clear="handleSearch"
                />
              </L2QueryField>
              <L2QueryField label="关键词">
                <ElInput
                  v-model="queryParams.keyword"
                  clearable
                  placeholder="请输入租户名称或描述"
                  @keyup.enter="handleKeywordEnter"
                  @clear="handleSearch"
                />
              </L2QueryField>
              <L2QueryField label="状态">
                <ElSelect
                  v-model="queryParams.isActive"
                  clearable
                  placeholder="请选择状态"
                  @change="handleStatusChange"
                >
                  <ElOption label="启用" value="true" />
                  <ElOption label="禁用" value="false" />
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
            :row-class-name="getRowClassName"
            :header-cell-style="{
              background: '#f5f7fa',
              color: '#303133',
              fontWeight: '600',
              borderColor: '#b0b5bf',
            }"
            :cell-style="{ borderColor: '#b0b5bf' }"
            @row-click="handleSelectTenant"
          >
            <ElTableColumn type="selection" width="50" align="center" fixed="left" />
            <ElTableColumn
              type="index"
              label="序号"
              width="56"
              align="center"
              :index="rowIndexMethod"
            />
            <ElTableColumn
              prop="code"
              label="租户编码"
              width="150"
              align="center"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                {{ cellText(row.code) }}
              </template>
            </ElTableColumn>
            <ElTableColumn
              prop="name"
              label="租户名称"
              width="200"
              align="center"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                {{ cellText(row.name) }}
              </template>
            </ElTableColumn>
            <ElTableColumn
              prop="description"
              label="描述"
              min-width="200"
              align="center"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                {{ cellText(row.description) }}
              </template>
            </ElTableColumn>
            <ElTableColumn prop="isActive" label="状态" width="100" align="center">
              <template #default="{ row }">
                <ElTag :type="row.isActive ? 'success' : 'warning'" effect="plain">
                  {{ row.isActive ? '启用' : '禁用' }}
                </ElTag>
              </template>
            </ElTableColumn>
            <ElTableColumn prop="createdBy" label="创建人" width="120" align="center">
              <template #default="{ row }">
                {{ cellText(row.createdBy) }}
              </template>
            </ElTableColumn>
            <ElTableColumn prop="createdAt" label="创建时间" width="180" align="center">
              <template #default="{ row }">
                {{ cellText(row.createdAt) }}
              </template>
            </ElTableColumn>
            <ElTableColumn prop="updatedBy" label="更新人" width="120" align="center">
              <template #default="{ row }">
                {{ cellText(row.updatedBy) }}
              </template>
            </ElTableColumn>
            <ElTableColumn prop="updatedAt" label="更新时间" width="180" align="center">
              <template #default="{ row }">
                {{ cellText(row.updatedAt) }}
              </template>
            </ElTableColumn>
            <ElTableColumn label="操作" width="150" align="center" fixed="right">
              <template #default="{ row }">
                <ElButton type="primary" link @click.stop="handleEdit(row)">编辑</ElButton>
                <ElButton type="danger" link @click.stop="handleDelete(row)">删除</ElButton>
              </template>
            </ElTableColumn>
          </ElTable>
        </L2ListShell>

        <EditDialog
          v-model:visible="dialogVisible"
          :form-data="dialogFormData"
          @success="handleDialogSuccess"
        />
      </div>

      <div class="bg-background-card flex min-h-0 w-[33.33%] min-w-0 flex-col overflow-hidden p-2">
        <L2ListShell
          class="min-h-0 flex-1"
          :total="userList.length"
          :show-pagination="false"
        >
          <template #toolbar>
            <ElButton type="success" @click="handleAddUser">+ 添加用户</ElButton>
            <ElButton type="danger" @click="handleRemoveUser">移除用户</ElButton>
          </template>

          <ElTable
            v-loading="userLoading"
            class="h-full"
            height="100%"
            :data="userList"
            border
            stripe
            row-key="id"
            :header-cell-style="{
              background: '#f5f7fa',
              color: '#303133',
              fontWeight: '600',
              borderColor: '#b0b5bf',
            }"
            :cell-style="{ borderColor: '#b0b5bf' }"
            @selection-change="handleUserSelectionChange"
          >
            <ElTableColumn type="selection" width="50" align="center" fixed="left" />
            <ElTableColumn label="当前租户" width="120" align="center" show-overflow-tooltip>
              <template #default>
                {{ cellText(selectedTenant?.name) }}
              </template>
            </ElTableColumn>
            <ElTableColumn
              prop="userName"
              label="用户名"
              width="120"
              align="center"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                {{ cellText(row.userName) }}
              </template>
            </ElTableColumn>
            <ElTableColumn
              prop="name"
              label="姓名"
              min-width="100"
              align="center"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                {{ cellText(row.name) }}
              </template>
            </ElTableColumn>
            <ElTableColumn label="操作" width="80" align="center" fixed="right">
              <template #default="{ row }">
                <ElButton type="danger" link @click.stop="handleRemoveSingleUser(row)">
                  移除
                </ElButton>
              </template>
            </ElTableColumn>
          </ElTable>
        </L2ListShell>

        <UserSelectDialog
          ref="userSelectDialogRef"
          v-model="selectedUserIdsForAdd"
          :multiple="true"
          :show-input="false"
          placeholder="请选择要添加的用户"
          dialog-title="选择用户"
          @change="handleAddUserChange"
        />
      </div>
    </div>
  </Page>
</template>

<style scoped>
:deep(.selected-tenant-row) {
  background-color: hsl(var(--accent)) !important;
}

:deep(.selected-tenant-row:hover) {
  background-color: hsl(var(--accent-hover)) !important;
}
</style>
