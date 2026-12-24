<script lang="ts" setup>
/**
 * LIS/PACS 失败补传清单（L2）：勾选批量补传 + 分类筛选。
 */
import type { FailedDispatchItem, PageFailedDispatchParams } from '#/api/basic/lis-pacs-resend';

import { onMounted, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import {
  ElButton,
  ElMessage,
  ElMessageBox,
  ElRadio,
  ElRadioGroup,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import { pageFailedDispatchApi, resendBatchApi, resendOneApi } from '#/api/basic/lis-pacs-resend';
import { LIS_PACS_CATEGORY } from '#/api/basic/lis-pacs-item-mapping';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

defineOptions({ name: 'BasicLisPacsResendIndex' });

const queryParams = ref<PageFailedDispatchParams>({
  pageNo: 1,
  pageSize: 20,
  categoryEnum: '',
});

const tableData = ref<FailedDispatchItem[]>([]);
const total = ref(0);
const loading = ref(false);
const selectedRows = ref<FailedDispatchItem[]>([]);

const categoryOptions = [
  { label: '全部', value: '' },
  { label: 'LIS检验', value: LIS_PACS_CATEGORY.LIS },
  { label: 'PACS检查', value: LIS_PACS_CATEGORY.PACS },
];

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

/** select/radio 偶发把空值打成数组；后端 categoryEnum 只要字符串 */
function normalizeCategoryEnum(value: unknown): string | undefined {
  const raw = Array.isArray(value) ? value[0] : value;
  if (raw === undefined || raw === null || raw === '') {
    return undefined;
  }
  return String(raw);
}

function normalizeId(value: null | number | string | undefined): string | undefined {
  if (value === undefined || value === null || value === '') {
    return undefined;
  }
  return String(value);
}

/** 分页拉取失败清单 */
async function loadData() {
  loading.value = true;
  try {
    const res = await pageFailedDispatchApi({
      ...queryParams.value,
      categoryEnum: normalizeCategoryEnum(queryParams.value.categoryEnum),
    });
    const { content, totalCount } = parsePagedRowsFromApiData<FailedDispatchItem>(res);
    tableData.value = content.map((row) => ({
      ...row,
      serviceRequestId: normalizeId(row.serviceRequestId),
      activityId: normalizeId(row.activityId),
    }));
    total.value = totalCount;
  } catch {
    ElMessage.error('查询失败清单失败');
    tableData.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

/** 查询回第一页 */
function handleSearch() {
  queryParams.value.pageNo = 1;
  void loadData();
}

/** 系统单选变更即搜 */
function handleCategoryChange() {
  handleSearch();
}

/** 重置筛选 */
function handleReset() {
  queryParams.value = { pageNo: 1, pageSize: 20, categoryEnum: '' };
  void loadData();
}

/** 底栏分页 */
function handlePagination(pagination: { limit: number; page: number }) {
  queryParams.value.pageNo = pagination.page;
  queryParams.value.pageSize = pagination.limit;
  void loadData();
}

/** 勾选行变更 */
function handleSelectionChange(rows: FailedDispatchItem[]) {
  selectedRows.value = rows;
}

function rowKey(row: FailedDispatchItem) {
  return `${row.serviceRequestId}-${row.lis ? 'lis' : 'pacs'}`;
}

/** 单条手动补传 */
async function handleResendOne(row: FailedDispatchItem) {
  const id = normalizeId(row.serviceRequestId);
  if (!id) {
    return;
  }
  try {
    await ElMessageBox.confirm(
      `确认补传「${row.activityName || id}」到 ${row.systemLabel || ''}？`,
      '手动补传',
      { type: 'warning' },
    );
    const res = await resendOneApi({ serviceRequestId: id, lis: !!row.lis });
    const data = (res ?? {}) as { succeeded?: number };
    if ((data.succeeded ?? 0) > 0) {
      ElMessage.success('补传成功');
    } else {
      ElMessage.warning('补传未成功，请查看失败原因后重试');
    }
    void loadData();
  } catch (error) {
    if (error !== 'cancel') {
      ElMessage.error('补传失败');
    }
  }
}

/** 批量补传已选记录 */
async function handleResendBatch() {
  if (selectedRows.value.length === 0) {
    ElMessage.warning('请先勾选要补传的记录');
    return;
  }
  try {
    await ElMessageBox.confirm(`确认批量补传已选 ${selectedRows.value.length} 条？`, '批量补传', {
      type: 'warning',
    });
    const items = selectedRows.value
      .map((row) => {
        const id = normalizeId(row.serviceRequestId);
        if (!id) {
          return null;
        }
        return { serviceRequestId: id, lis: !!row.lis };
      })
      .filter((item): item is { serviceRequestId: string; lis: boolean } => item !== null);
    const res = await resendBatchApi(items);
    const data = (res ?? {}) as { succeeded?: number; failed?: number };
    ElMessage.success(`补传完成：成功 ${data.succeeded ?? 0}，失败 ${data.failed ?? 0}`);
    void loadData();
  } catch (error) {
    if (error !== 'cancel') {
      ElMessage.error('批量补传失败');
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
          <L2QueryField label="系统">
            <ElRadioGroup v-model="queryParams.categoryEnum" @change="handleCategoryChange">
              <ElRadio v-for="opt in categoryOptions" :key="opt.value" :value="opt.value">
                {{ opt.label }}
              </ElRadio>
            </ElRadioGroup>
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template #toolbar>
        <ElButton type="primary" :disabled="selectedRows.length === 0" @click="handleResendBatch">
          批量补传
        </ElButton>
        <ElButton @click="loadData">刷新</ElButton>
      </template>

      <ElTable
        v-loading="loading"
        class="h-full"
        height="100%"
        :data="tableData"
        border
        stripe
        :row-key="rowKey"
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
        <ElTableColumn type="selection" width="48" align="center" />
        <ElTableColumn
          type="index"
          label="序号"
          width="56"
          align="center"
          :index="rowIndexMethod"
        />
        <ElTableColumn prop="systemLabel" label="系统" width="100" align="center">
          <template #default="{ row }">
            <ElTag :type="row.lis ? 'primary' : 'warning'" effect="plain">
              {{ cellText(row.systemLabel) }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="patientName" label="患者" width="100" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.patientName) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="encounterBusNo" label="就诊号" width="130" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.encounterBusNo) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="activityBusNo" label="院内编码" width="130" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.activityBusNo) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="activityName" label="项目名称" min-width="160" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.activityName) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="prescriptionNo" label="申请单号" width="130" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.prescriptionNo) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="failCount" label="失败次数" width="90" align="center">
          <template #default="{ row }">
            {{ row.failCount ?? '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="lastError" label="失败原因" min-width="180" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.lastError) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="updatedAt" label="失败时间" width="170" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.updatedAt) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="100" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton type="primary" link @click.stop="handleResendOne(row)">补传</ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>
  </Page>
</template>
