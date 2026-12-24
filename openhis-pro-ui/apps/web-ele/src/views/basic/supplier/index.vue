<script lang="ts" setup>
/**
 * 基础数据 · 供应商列表（L2）：L2ListShell + L2QueryBar。
 */
import type { InitSupplierResponse, Supplier } from '#/api';

import { onActivated, ref } from 'vue';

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
  batchDisableSupplierApi,
  batchEnableSupplierApi,
  deleteSupplierApi,
  getSupplierApi,
  getSupplierListApi,
  initSupplierApi,
} from '#/api';
import {
  isSupplierActive,
  SupplierStatusCode,
  supplierStatusLabel,
} from '#/constants/domain/supplier-status';
import { normalizeSupplierTypeValue } from '#/constants/domain/supplier-type';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import EditDialog from './edit-dialog.vue';

defineOptions({ name: 'BasicSupplier' });

const queryParams = ref<{
  keyword: string;
  pageNo: number;
  pageSize: number;
  typeEnum?: Array<number | string>;
}>({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
});

const tableData = ref<Supplier[]>([]);
const loading = ref(false);
const total = ref(0);
const selectedRows = ref<Supplier[]>([]);
const supplierTypeOptions = ref<Array<{ label: string; value: number }>>([]);
const organizationOptions = ref<Array<{ label: string; value: string }>>([]);

const dialogVisible = ref(false);
const dialogFormData = ref<Partial<Supplier>>({});

/** 序号列：跨页连续 */
function rowIndexMethod(index: number) {
  return (queryParams.value.pageNo - 1) * queryParams.value.pageSize + index + 1;
}

/** 空单元格统一 -- */
function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

/** 类型文案 */
function getSupplierTypeLabel(typeEnum: unknown) {
  const normalizedValue =
    typeEnum === null || typeEnum === undefined ? undefined : Number(typeEnum as number | string);
  return supplierTypeOptions.value.find((item) => item.value === normalizedValue)?.label ?? '--';
}

/** 拉列表 */
async function loadData() {
  loading.value = true;
  try {
    const typeEnum = queryParams.value.typeEnum
      ?.map((value) => normalizeSupplierTypeValue(value))
      .filter((value): value is string => value !== undefined);
    const response = await getSupplierListApi({
      pageNo: queryParams.value.pageNo,
      pageSize: queryParams.value.pageSize,
      keyword: queryParams.value.keyword || undefined,
      typeEnum: typeEnum?.length ? typeEnum : undefined,
    });
    tableData.value = response?.content || [];
    total.value = response?.totalCount || 0;
  } catch {
    ElMessage.error('查询失败，请稍后重试');
    tableData.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

/** 搜索：回第一页 */
function handleSearch() {
  queryParams.value.pageNo = 1;
  void loadData();
}

/** 关键字回车 */
function handleKeywordEnter() {
  handleSearch();
}

/** 类型 change 即搜 */
function handleTypeChange() {
  handleSearch();
}

/** 重置 */
function handleReset() {
  queryParams.value = {
    pageNo: 1,
    pageSize: 20,
    keyword: '',
    typeEnum: undefined,
  };
  void loadData();
}

/** 分页 */
function handlePagination(payload: { page: number; limit: number }) {
  queryParams.value.pageNo = payload.page;
  queryParams.value.pageSize = payload.limit;
  void loadData();
}

/** 勾选 */
function handleSelectionChange(selection: Supplier[]) {
  selectedRows.value = selection;
}

/** 新增 */
function handleAdd() {
  dialogFormData.value = {};
  dialogVisible.value = true;
}

/** 编辑 */
async function handleEdit(row: Supplier) {
  if (!row.id) {
    ElMessage.warning('缺少供应商ID');
    return;
  }
  try {
    const detail = await getSupplierApi(String(row.id));
    dialogFormData.value = detail ?? { ...row };
    dialogVisible.value = true;
  } catch {
    ElMessage.error('获取供应商详情失败，请稍后重试');
  }
}

/** 弹窗成功 */
function handleDialogSuccess() {
  void loadData();
}

/** 单行启用 */
async function handleStart(row: Supplier) {
  if (!row.id) {
    ElMessage.warning('缺少供应商ID');
    return;
  }
  try {
    await batchEnableSupplierApi([row.id]);
    ElMessage.success('启用成功');
    void loadData();
  } catch {
    ElMessage.error('启用失败，请稍后重试');
  }
}

/** 单行停用 */
async function handleStop(row: Supplier) {
  if (!row.id) {
    ElMessage.warning('缺少供应商ID');
    return;
  }
  try {
    await batchDisableSupplierApi([row.id]);
    ElMessage.success('停用成功');
    void loadData();
  } catch {
    ElMessage.error('停用失败，请稍后重试');
  }
}

/** 批量启用 */
async function handleBatchStart() {
  if (selectedRows.value.length === 0) {
    ElMessage.warning('请先选择要启用的供应商');
    return;
  }
  const ids = selectedRows.value
    .filter((row) => !isSupplierActive(row.statusEnum) && row.id)
    .map((row) => row.id);
  if (ids.length === 0) {
    ElMessage.warning('所选供应商中已全部启用，无需重复操作');
    return;
  }
  try {
    await batchEnableSupplierApi(ids);
    ElMessage.success(`成功启用 ${ids.length} 个供应商`);
    selectedRows.value = [];
    void loadData();
  } catch {
    ElMessage.error('批量启用失败，请稍后重试');
  }
}

/** 批量停用 */
async function handleBatchStop() {
  if (selectedRows.value.length === 0) {
    ElMessage.warning('请先选择要停用的供应商');
    return;
  }
  const ids = selectedRows.value
    .filter((row) => isSupplierActive(row.statusEnum) && row.id)
    .map((row) => row.id);
  if (ids.length === 0) {
    ElMessage.warning('所选供应商中已全部停用，无需重复操作');
    return;
  }
  try {
    await batchDisableSupplierApi(ids);
    ElMessage.success(`成功停用 ${ids.length} 个供应商`);
    selectedRows.value = [];
    void loadData();
  } catch {
    ElMessage.error('批量停用失败，请稍后重试');
  }
}

/** 删除 */
async function handleDelete(row: Supplier) {
  try {
    await ElMessageBox.confirm('确定要删除该供应商吗？', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    });
    loading.value = true;
    try {
      await deleteSupplierApi(row.id);
      ElMessage.success('删除成功');
      void loadData();
    } catch {
      ElMessage.error('删除失败，请稍后重试');
    } finally {
      loading.value = false;
    }
  } catch {
    // 取消
  }
}

/** 初始化选项 */
async function loadInitOptions() {
  try {
    const response = await initSupplierApi();
    const data: InitSupplierResponse = response || ({} as InitSupplierResponse);
    if (data.supplierTypeOptions) {
      supplierTypeOptions.value = data.supplierTypeOptions.map((item) => ({
        label: String(item.label ?? ''),
        value: Number(item.value),
      }));
    }
    if (data.organizationOptions) {
      organizationOptions.value = data.organizationOptions;
    }
  } catch {
    // 选项失败不挡列表
  }
}

void (async () => {
  await loadInitOptions();
  await loadData();
})();

onActivated(() => {
  if (sessionStorage.getItem('supplierRefresh') === 'true') {
    sessionStorage.removeItem('supplierRefresh');
    void loadData();
  }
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
              placeholder="名称 | 编号 | 拼音 | 五笔"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="类型">
            <ElSelect
              v-model="queryParams.typeEnum"
              clearable
              collapse-tags
              collapse-tags-tooltip
              filterable
              multiple
              placeholder="全部"
              @change="handleTypeChange"
            >
              <ElOption
                v-for="opt in supplierTypeOptions"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template #toolbar>
        <ElButton type="primary" @click="handleAdd">新增</ElButton>
        <ElButton type="success" @click="handleBatchStart">批量启用</ElButton>
        <ElButton type="warning" @click="handleBatchStop">批量停用</ElButton>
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
        <ElTableColumn type="selection" width="48" align="center" fixed="left" />
        <ElTableColumn
          type="index"
          label="序号"
          width="56"
          align="center"
          :index="rowIndexMethod"
        />
        <ElTableColumn prop="busNo" label="供应商编号" width="140" align="center">
          <template #default="{ row }">
            <a
              href="javascript:void(0)"
              class="text-primary cursor-pointer hover:underline"
              @click.stop="handleEdit(row)"
            >
              {{ cellText(row.busNo) }}
            </a>
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="name"
          label="供应商名称"
          min-width="160"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.name) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="typeEnum" label="类型" width="120" align="center">
          <template #default="{ row }">
            {{ getSupplierTypeLabel(row.typeEnum) }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="address"
          label="地址"
          min-width="160"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.address) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="phone" label="电话" width="120" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.phone) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="email" label="邮箱" min-width="140" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.email) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="statusEnum" label="是否启用" width="100" align="center">
          <template #default="{ row }">
            <ElTag :type="isSupplierActive(row.statusEnum) ? 'success' : 'warning'">
              {{ supplierStatusLabel(row.statusEnum, row.statusEnum_enumText) }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="168" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton type="primary" link @click.stop="handleEdit(row)">编辑</ElButton>
            <ElButton
              v-if="isSupplierActive(row.statusEnum)"
              type="warning"
              link
              @click.stop="handleStop(row)"
            >
              停用
            </ElButton>
            <ElButton
              v-else-if="
                row.statusEnum === SupplierStatusCode.SUSPENDED ||
                row.statusEnum === SupplierStatusCode.DRAFT
              "
              type="success"
              link
              @click.stop="handleStart(row)"
            >
              启用
            </ElButton>
            <ElButton type="danger" link @click.stop="handleDelete(row)">删除</ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <EditDialog
      v-model:visible="dialogVisible"
      :form-data="dialogFormData"
      :supplier-type-options="supplierTypeOptions"
      :organization-options="organizationOptions"
      @success="handleDialogSuccess"
    />
  </Page>
</template>
