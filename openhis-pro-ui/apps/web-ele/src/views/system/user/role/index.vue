<script lang="ts" setup>
/**
 * 角色列表（L2）：L2ListShell + L2QueryBar，对齐 08-数据列表。
 */
import type { RoleInfo, RoleListParams } from '#/api/user/role';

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

import { deleteRoleApi, getRoleListApi } from '#/api/user/role';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import RoleFormDialog from './components/role-form-dialog.vue';

defineOptions({
  name: 'RoleList',
});

const queryParams = ref<RoleListParams>({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  isStatic: undefined,
});

const tableData = ref<RoleInfo[]>([]);
const loading = ref(false);
const total = ref(0);

const dialogVisible = ref(false);
const currentRole = ref<null | RoleInfo>(null);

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

/** 拉取分页列表 */
async function loadData() {
  loading.value = true;
  try {
    const response = await getRoleListApi({
      pageNo: queryParams.value.pageNo,
      pageSize: queryParams.value.pageSize,
      keyword: queryParams.value.keyword,
      isStatic: queryParams.value.isStatic,
    });
    tableData.value = response.content;
    total.value = Number(response.totalCount) || 0;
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

/** 关键词回车搜索 */
function handleKeywordEnter() {
  handleSearch();
}

/** 角色类型下拉变更即搜 */
function handleRoleTypeChange() {
  handleSearch();
}

/** 重置筛选 */
function handleReset() {
  queryParams.value = {
    pageNo: 1,
    pageSize: 20,
    keyword: '',
    isStatic: undefined,
  };
  void loadData();
}

/** 底栏分页 */
function handlePagination(payload: { page: number; limit: number }) {
  queryParams.value.pageNo = payload.page;
  queryParams.value.pageSize = payload.limit;
  void loadData();
}

/** 打开新增 */
function handleAdd() {
  currentRole.value = null;
  dialogVisible.value = true;
}

/** 打开编辑 */
function handleEdit(row: RoleInfo) {
  currentRole.value = row;
  dialogVisible.value = true;
}

/** 弹窗保存成功刷新 */
function handleDialogSuccess() {
  void loadData();
}

/** 删除自定义角色 */
async function handleDelete(row: RoleInfo) {
  if (row.isStatic) {
    ElMessage.warning('内置角色不能删除');
    return;
  }
  if (!row.id) {
    ElMessage.warning('缺少角色ID');
    return;
  }

  try {
    await ElMessageBox.confirm('确定删除该角色吗？', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    });
    await deleteRoleApi(row.id);
    ElMessage.success('删除成功');
    void loadData();
  } catch (error: unknown) {
    if (error !== 'cancel') {
      const err = error as { message?: string; msg?: string };
      ElMessage.error(err.msg || err.message || '删除失败，请稍后重试');
    }
  }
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
              placeholder="请输入角色名称"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="角色类型">
            <ElSelect
              v-model="queryParams.isStatic"
              clearable
              placeholder="请选择角色类型"
              @change="handleRoleTypeChange"
            >
              <ElOption label="内置" value="true" />
              <ElOption label="自定义" value="false" />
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
      >
        <ElTableColumn
          type="index"
          label="序号"
          width="56"
          align="center"
          :index="rowIndexMethod"
        />
        <ElTableColumn
          prop="displayName"
          label="角色名称"
          min-width="160"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.displayName) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="isStatic" label="角色类型" width="110" align="center">
          <template #default="{ row }">
            <ElTag :type="row.isStatic ? 'warning' : 'info'" effect="plain">
              {{ row.isStatic ? '内置' : '自定义' }}
            </ElTag>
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
        <ElTableColumn label="操作" width="180" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton link type="primary" @click.stop="handleEdit(row)">编辑</ElButton>
            <ElButton v-if="!row.isStatic" link type="danger" @click.stop="handleDelete(row)">
              删除
            </ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <RoleFormDialog v-model="dialogVisible" :role="currentRole" @success="handleDialogSuccess" />
  </Page>
</template>
