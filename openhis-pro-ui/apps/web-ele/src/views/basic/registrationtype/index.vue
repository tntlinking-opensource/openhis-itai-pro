<script setup lang="ts">
/**
 * 基础数据 · 挂号类型列表（L2）：全量拉取 + 前端筛选分页。
 */
import type { RegistrationType } from '#/api/core/system/registration';

import { onMounted, reactive, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import {
  ElButton,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import {
  activateRegistrationTypeApi,
  deactivateRegistrationTypeApi,
  deleteRegistrationTypeApi,
  getRegistrationTypeListApi,
  isRegistrationTypeActive,
} from '#/api/core/system/registration';
import { formatMoneyDisplay } from '#/utils/format/money-scale';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import EditDialog from './edit-dialog.vue';

defineOptions({
  name: 'RegistrationTypeList',
});

const allData = ref<RegistrationType[]>([]);
const tableData = ref<RegistrationType[]>([]);
const loading = ref(false);
const total = ref(0);
const editDialogVisible = ref(false);
const editFormData = ref<null | Partial<RegistrationType>>(null);

const initQueryParams = {
  pageNo: 1,
  pageSize: 20,
  keyword: '',
};
const queryParams = reactive({ ...initQueryParams });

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

/** 金额展示 */
function formatAmount(cellValue: unknown): string {
  if (cellValue === null || cellValue === undefined || cellValue === '') {
    return formatMoneyDisplay(0);
  }
  return formatMoneyDisplay(cellValue);
}

/** 按关键词过滤本地列表并分页切片 */
function applyFilters() {
  let filtered = [...allData.value];

  const keyword = queryParams.keyword?.toLowerCase().trim() || '';
  if (keyword) {
    filtered = filtered.filter((item) => {
      return (
        item.name?.toLowerCase().includes(keyword) ||
        item.activityNames?.toLowerCase().includes(keyword) ||
        item.busNo?.toLowerCase().includes(keyword)
      );
    });
  }

  total.value = filtered.length;
  const start = (queryParams.pageNo - 1) * queryParams.pageSize;
  tableData.value = filtered.slice(start, start + queryParams.pageSize);
}

/** 拉取挂号类型全量列表并应用筛选 */
async function loadAllData() {
  loading.value = true;
  try {
    const response = await getRegistrationTypeListApi();
    allData.value = response || [];
    applyFilters();
  } catch {
    ElMessage.error('加载挂号类型失败，请稍后重试');
    allData.value = [];
    tableData.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

/** 查询（回到第一页） */
function handleSearch() {
  queryParams.pageNo = 1;
  applyFilters();
}

/** 关键词回车 */
function handleKeywordEnter() {
  handleSearch();
}

/** 重置筛选 */
function handleReset() {
  Object.assign(queryParams, initQueryParams);
  applyFilters();
}

/** 底栏分页 */
function handlePagination(payload: { page: number; limit: number }) {
  queryParams.pageNo = payload.page;
  queryParams.pageSize = payload.limit;
  applyFilters();
}

/** 打开新增弹窗 */
function handleAdd() {
  editFormData.value = null;
  editDialogVisible.value = true;
}

/** 打开编辑弹窗 */
function handleEdit(row: RegistrationType) {
  editFormData.value = { ...row };
  editDialogVisible.value = true;
}

/** 新增/编辑成功后刷新 */
function handleEditSuccess() {
  void loadAllData();
}

/** 启用或停用挂号类型 */
async function handleToggleStatus(row: RegistrationType) {
  if (!row.id) {
    ElMessage.error('缺少挂号类型ID');
    return;
  }

  const willEnable = !isRegistrationTypeActive(row);
  const actionText = willEnable ? '启用' : '停用';

  try {
    await ElMessageBox.confirm(`确定要${actionText}「${row.name || ''}」吗？`, '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    });
  } catch {
    return;
  }

  loading.value = true;
  try {
    if (willEnable) {
      await activateRegistrationTypeApi(row.id);
    } else {
      await deactivateRegistrationTypeApi(row.id);
    }
    ElMessage.success(`${actionText}成功`);
    await loadAllData();
  } catch (error: unknown) {
    console.error(`${actionText}失败:`, error);
    const err = error as { message?: string; msg?: string };
    ElMessage.error(err.msg || err.message || `${actionText}失败，请稍后重试`);
  } finally {
    loading.value = false;
  }
}

/** 删除挂号类型（后端启用态会先停用再作废） */
async function handleDelete(row: RegistrationType) {
  if (!row.id) {
    ElMessage.error('缺少挂号类型ID');
    return;
  }
  try {
    await ElMessageBox.confirm('确定要删除该挂号类型吗？', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    });
    await deleteRegistrationTypeApi(row.id);
    ElMessage.success('删除成功');
    await loadAllData();
  } catch (error: unknown) {
    if (error !== 'cancel') {
      console.error('删除失败:', error);
      const err = error as { message?: string; msg?: string };
      ElMessage.error(err.msg || err.message || '删除失败，请稍后重试');
    }
  }
}

onMounted(() => {
  void loadAllData();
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
      :page-size="queryParams.pageSize"
      :page-sizes="[10, 20, 50]"
      @pagination="handlePagination"
    >
      <template #query>
        <L2QueryBar :searching="loading" @search="handleSearch" @reset="handleReset">
          <L2QueryField label="关键词">
            <ElInput
              v-model="queryParams.keyword"
              clearable
              placeholder="名称、诊查费或业务编码"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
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
          prop="name"
          label="名称"
          min-width="160"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.name) }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="activityNames"
          label="诊查费"
          min-width="220"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.activityNames) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="busNo" label="业务编码" width="140" align="center">
          <template #default="{ row }">
            {{ cellText(row.busNo) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="amount" label="金额" width="100" align="right" header-align="right">
          <template #default="{ row }">
            {{ formatAmount(row.amount) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="activeFlag" label="状态" width="100" align="center">
          <template #default="{ row }">
            <ElTag :type="isRegistrationTypeActive(row) ? 'success' : 'warning'">
              {{ isRegistrationTypeActive(row) ? '启用' : '停用' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="220" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton type="primary" link @click.stop="handleEdit(row)">编辑</ElButton>
            <ElButton
              :type="isRegistrationTypeActive(row) ? 'warning' : 'success'"
              link
              @click.stop="handleToggleStatus(row)"
            >
              {{ isRegistrationTypeActive(row) ? '停用' : '启用' }}
            </ElButton>
            <ElButton type="danger" link @click.stop="handleDelete(row)">删除</ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <EditDialog
      v-model:visible="editDialogVisible"
      :form-data="editFormData"
      @success="handleEditSuccess"
    />
  </Page>
</template>
