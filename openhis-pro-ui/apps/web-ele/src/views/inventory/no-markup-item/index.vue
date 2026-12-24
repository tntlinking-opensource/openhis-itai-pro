<script lang="ts" setup>
/** 不加价清单维护（L2 · 双 Tab 各一表） */
import type { NoMarkupItem, PageNoMarkupItemParams } from '#/api/inventory/no-markup-item';

import { onMounted, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import { ElButton, ElInput, ElMessage, ElMessageBox, ElRadio, ElRadioGroup, ElTabPane, ElTabs, ElTable, ElTableColumn } from 'element-plus';

import {
  addNoMarkupItemApi,
  pageNoMarkupCandidatesApi,
  pageNoMarkupItemApi,
  removeNoMarkupItemApi,
} from '#/api/inventory/no-markup-item';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

defineOptions({ name: 'InventoryNoMarkupItemIndex' });

const kindOptions = [
  { label: '全部', value: '' },
  { label: '药品', value: '药品' },
  { label: '耗材', value: '耗材' },
];

const activeTab = ref<'candidates' | 'maintained'>('maintained');

const maintainedQuery = ref<PageNoMarkupItemParams>({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  kindLabel: '',
});

const candidateQuery = ref<PageNoMarkupItemParams>({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  kindLabel: '',
});

const maintainedData = ref<NoMarkupItem[]>([]);
const candidateData = ref<NoMarkupItem[]>([]);
const maintainedTotal = ref(0);
const candidateTotal = ref(0);
const loading = ref(false);

const L2_TABLE_HEADER = {
  background: '#f5f7fa',
  color: '#303133',
  fontWeight: '600',
  borderColor: '#b0b5bf',
} as const;

const L2_TABLE_CELL = { borderColor: '#b0b5bf' } as const;

function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

function maintainedRowIndex(index: number) {
  return (maintainedQuery.value.pageNo - 1) * (maintainedQuery.value.pageSize || 20) + index + 1;
}

function candidateRowIndex(index: number) {
  return (candidateQuery.value.pageNo - 1) * (candidateQuery.value.pageSize || 20) + index + 1;
}

/** 雪花主键保持字符串，避免 Number 抹掉末位。 */
function normalizeId(value: null | number | string | undefined): string | undefined {
  if (value === undefined || value === null || value === '') {
    return undefined;
  }
  return String(value);
}

/** 列表行主键转字符串，候选行用目录表加主键做行键。 */
function mapRow(row: NoMarkupItem): NoMarkupItem & { rowKey: string } {
  const itemId = normalizeId(row.itemId);
  return {
    ...row,
    id: normalizeId(row.id),
    itemId,
    rowKey: `${row.itemTable ?? ''}:${itemId ?? ''}`,
  };
}

/** 拉取已维护的不加价清单。 */
async function loadMaintained() {
  loading.value = true;
  try {
    const res = await pageNoMarkupItemApi({
      ...maintainedQuery.value,
      keyword: maintainedQuery.value.keyword?.trim() || undefined,
      kindLabel: maintainedQuery.value.kindLabel || undefined,
    });
    const { content, totalCount } = parsePagedRowsFromApiData<NoMarkupItem>(res);
    maintainedData.value = content.map(mapRow);
    maintainedTotal.value = totalCount;
  } catch {
    ElMessage.error('查询不加价清单失败');
    maintainedData.value = [];
    maintainedTotal.value = 0;
  } finally {
    loading.value = false;
  }
}

/** 拉取尚未加入清单的在用药品和耗材。 */
async function loadCandidates() {
  loading.value = true;
  try {
    const res = await pageNoMarkupCandidatesApi({
      ...candidateQuery.value,
      keyword: candidateQuery.value.keyword?.trim() || undefined,
      kindLabel: candidateQuery.value.kindLabel || undefined,
    });
    const { content, totalCount } = parsePagedRowsFromApiData<NoMarkupItem>(res);
    candidateData.value = content.map(mapRow);
    candidateTotal.value = totalCount;
  } catch {
    ElMessage.error('查询目录失败');
    candidateData.value = [];
    candidateTotal.value = 0;
  } finally {
    loading.value = false;
  }
}

/** 切换页签时刷新当前列表。 */
function refreshCurrentTab() {
  if (activeTab.value === 'maintained') {
    void loadMaintained();
  } else {
    void loadCandidates();
  }
}

function handleMaintainedSearch() {
  maintainedQuery.value.pageNo = 1;
  void loadMaintained();
}

function handleMaintainedReset() {
  maintainedQuery.value = { pageNo: 1, pageSize: 20, keyword: '', kindLabel: '' };
  void loadMaintained();
}

function handleCandidateSearch() {
  candidateQuery.value.pageNo = 1;
  void loadCandidates();
}

function handleCandidateReset() {
  candidateQuery.value = { pageNo: 1, pageSize: 20, keyword: '', kindLabel: '' };
  void loadCandidates();
}

/** 已维护清单翻页。 */
function handleMaintainedPagination(pagination: { limit: number; page: number }) {
  maintainedQuery.value.pageNo = pagination.page;
  maintainedQuery.value.pageSize = pagination.limit;
  void loadMaintained();
}

/** 目录候选翻页。 */
function handleCandidatePagination(pagination: { limit: number; page: number }) {
  candidateQuery.value.pageNo = pagination.page;
  candidateQuery.value.pageSize = pagination.limit;
  void loadCandidates();
}

/** 把一条在用目录加入不加价清单。 */
async function handleAdd(row: NoMarkupItem) {
  const itemId = normalizeId(row.itemId);
  if (!itemId || !row.itemTable) {
    ElMessage.warning('这条目录缺少主键');
    return;
  }
  try {
    await addNoMarkupItemApi({ itemTable: row.itemTable, itemId });
    ElMessage.success('已加入不加价清单');
    void loadCandidates();
  } catch {
    ElMessage.error('加入失败');
  }
}

/** 从清单移出后，该品种进货同意恢复自动加价。 */
async function handleRemove(row: NoMarkupItem) {
  const id = normalizeId(row.id);
  if (!id) {
    return;
  }
  try {
    await ElMessageBox.confirm(
      `移出后，${row.itemName ?? '该品种'}进货同意将恢复自动加价。`,
      '移出不加价清单',
      { type: 'warning' },
    );
    await removeNoMarkupItemApi(id);
    ElMessage.success('已移出');
    void loadMaintained();
  } catch (error) {
    if (error !== 'cancel') {
      ElMessage.error('移出失败');
    }
  }
}

onMounted(() => {
  void loadMaintained();
});
</script>

<template>
  <Page>
    <ElTabs v-model="activeTab" class="mb-2" @tab-change="refreshCurrentTab">
      <ElTabPane label="不加价清单" name="maintained" />
      <ElTabPane label="从目录加入" name="candidates" />
    </ElTabs>

    <L2ListShell
      v-if="activeTab === 'maintained'"
      :total="maintainedTotal"
      :page-no="maintainedQuery.pageNo"
      :page-size="maintainedQuery.pageSize"
      :page-sizes="[10, 20, 50]"
      @pagination="handleMaintainedPagination"
    >
      <template #query>
        <L2QueryBar :searching="loading" @search="handleMaintainedSearch" @reset="handleMaintainedReset">
          <L2QueryField label="品种">
            <ElRadioGroup v-model="maintainedQuery.kindLabel" @change="handleMaintainedSearch">
              <ElRadio v-for="opt in kindOptions" :key="opt.value" :value="opt.value">
                {{ opt.label }}
              </ElRadio>
            </ElRadioGroup>
          </L2QueryField>
          <L2QueryField label="关键词">
            <ElInput
              v-model="maintainedQuery.keyword"
              clearable
              placeholder="编码 / 名称"
              @keyup.enter="handleMaintainedSearch"
              @clear="handleMaintainedSearch"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>
      <ElTable
        v-loading="loading"
        class="h-full"
        height="100%"
        :data="maintainedData"
        border
        stripe
        row-key="id"
        :header-cell-style="L2_TABLE_HEADER"
        :cell-style="L2_TABLE_CELL"
      >
        <ElTableColumn type="index" label="序号" width="58" align="center" :index="maintainedRowIndex" />
        <ElTableColumn prop="kindLabel" label="品种" width="90" align="center" header-align="center">
          <template #default="{ row }">{{ cellText(row.kindLabel) }}</template>
        </ElTableColumn>
        <ElTableColumn
          prop="itemBusNo"
          label="编码"
          width="160"
          align="center"
          header-align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">{{ cellText(row.itemBusNo) }}</template>
        </ElTableColumn>
        <ElTableColumn
          prop="itemName"
          label="名称"
          min-width="220"
          align="center"
          header-align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">{{ cellText(row.itemName) }}</template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="100" align="center" header-align="center" fixed="right">
          <template #default="{ row }">
            <ElButton link type="danger" @click="handleRemove(row)">移出</ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <L2ListShell
      v-else
      :total="candidateTotal"
      :page-no="candidateQuery.pageNo"
      :page-size="candidateQuery.pageSize"
      :page-sizes="[10, 20, 50]"
      @pagination="handleCandidatePagination"
    >
      <template #query>
        <L2QueryBar :searching="loading" @search="handleCandidateSearch" @reset="handleCandidateReset">
          <L2QueryField label="品种">
            <ElRadioGroup v-model="candidateQuery.kindLabel" @change="handleCandidateSearch">
              <ElRadio v-for="opt in kindOptions" :key="opt.value" :value="opt.value">
                {{ opt.label }}
              </ElRadio>
            </ElRadioGroup>
          </L2QueryField>
          <L2QueryField label="关键词">
            <ElInput
              v-model="candidateQuery.keyword"
              clearable
              placeholder="编码 / 名称"
              @keyup.enter="handleCandidateSearch"
              @clear="handleCandidateSearch"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>
      <ElTable
        v-loading="loading"
        class="h-full"
        height="100%"
        :data="candidateData"
        border
        stripe
        row-key="rowKey"
        :header-cell-style="L2_TABLE_HEADER"
        :cell-style="L2_TABLE_CELL"
      >
        <ElTableColumn type="index" label="序号" width="58" align="center" :index="candidateRowIndex" />
        <ElTableColumn prop="kindLabel" label="品种" width="90" align="center" header-align="center">
          <template #default="{ row }">{{ cellText(row.kindLabel) }}</template>
        </ElTableColumn>
        <ElTableColumn
          prop="itemBusNo"
          label="编码"
          width="160"
          align="center"
          header-align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">{{ cellText(row.itemBusNo) }}</template>
        </ElTableColumn>
        <ElTableColumn
          prop="itemName"
          label="名称"
          min-width="220"
          align="center"
          header-align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">{{ cellText(row.itemName) }}</template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="100" align="center" header-align="center" fixed="right">
          <template #default="{ row }">
            <ElButton link type="primary" @click="handleAdd(row)">加入</ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>
  </Page>
</template>