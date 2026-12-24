<script lang="ts" setup>
/**
 * LIS/PACS 项目对照（L2）：未对码 / 已对码双 Tab，各套 L2ListShell。
 */
import type {
  BatchSaveLisPacsItemMappingResult,
  LisPacsItemMappingItem,
  PageLisPacsItemMappingParams,
  PageUnmappedActivityParams,
  UnmappedActivityItem,
} from '#/api/basic/lis-pacs-item-mapping';

import { computed, onMounted, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import {
  ElButton,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElRadio,
  ElRadioGroup,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTabPane,
  ElTabs,
  ElTag,
} from 'element-plus';

import {
  activateLisPacsItemMappingApi,
  batchSaveLisPacsItemMappingApi,
  deactivateLisPacsItemMappingApi,
  deleteLisPacsItemMappingApi,
  LIS_PACS_CATEGORY,
  pageLisPacsItemMappingApi,
  pageUnmappedActivityApi,
} from '#/api/basic/lis-pacs-item-mapping';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import EditDialog from './edit-dialog.vue';

defineOptions({ name: 'BasicLisPacsItemMappingIndex' });

const activeTab = ref<'mapped' | 'unmapped'>('unmapped');

const mappedQuery = ref<PageLisPacsItemMappingParams>({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  categoryEnum: '',
  activeFlag: undefined,
});

const unmappedQuery = ref<PageUnmappedActivityParams>({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  categoryEnum: '',
});

const mappedData = ref<LisPacsItemMappingItem[]>([]);
const unmappedData = ref<UnmappedActivityItem[]>([]);
const mappedTotal = ref(0);
const unmappedTotal = ref(0);
const loading = ref(false);
const batchSaving = ref(false);

const dialogVisible = ref(false);
const dialogFormData = ref<
  Partial<LisPacsItemMappingItem> & { id?: string; suggestedExternalCode?: string }
>({});

const mappedCategoryOptions = [
  { label: '全部', value: '' },
  { label: '检查', value: LIS_PACS_CATEGORY.PACS },
  { label: '检验', value: LIS_PACS_CATEGORY.LIS },
];

/** 未对码清单按诊疗业务类型 type_enum：1=检验 / 2=检查 */
const unmappedTypeOptions = [
  { label: '全部', value: '' },
  { label: '检查', value: '2' },
  { label: '检验', value: '1' },
];

const activeFlagOptions = [
  { label: '全部', value: '' },
  { label: '启用', value: 'true' },
  { label: '停用', value: 'false' },
];

const pendingSaveCount = computed(
  () => unmappedData.value.filter((row) => String(row.draftExternalCode ?? '').trim()).length,
);

/** 跨页连续序号（已对码） */
function mappedRowIndexMethod(index: number) {
  return (mappedQuery.value.pageNo - 1) * (mappedQuery.value.pageSize || 20) + index + 1;
}

/** 跨页连续序号（未对码） */
function unmappedRowIndexMethod(index: number) {
  return (unmappedQuery.value.pageNo - 1) * (unmappedQuery.value.pageSize || 20) + index + 1;
}

/** 空单元格统一 -- */
function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

function normalizeId(value: null | number | string | undefined): string | undefined {
  if (value === undefined || value === null || value === '') {
    return undefined;
  }
  return String(value);
}

function parseActiveFlag(raw: unknown): boolean | undefined {
  if (raw === true || raw === 'true') {
    return true;
  }
  if (raw === false || raw === 'false') {
    return false;
  }
  return undefined;
}

/** 拉取已对码分页 */
async function loadMapped() {
  loading.value = true;
  try {
    const params: PageLisPacsItemMappingParams = {
      ...mappedQuery.value,
      categoryEnum: mappedQuery.value.categoryEnum || undefined,
      activeFlag: parseActiveFlag(mappedQuery.value.activeFlag as unknown),
    };
    const res = await pageLisPacsItemMappingApi(params);
    const { content, totalCount } = parsePagedRowsFromApiData<LisPacsItemMappingItem>(res);
    mappedData.value = content.map((row) => ({
      ...row,
      id: normalizeId(row.id),
      activityId: normalizeId(row.activityId),
    }));
    mappedTotal.value = totalCount;
  } catch {
    ElMessage.error('查询对照失败');
    mappedData.value = [];
    mappedTotal.value = 0;
  } finally {
    loading.value = false;
  }
}

/** 拉取未对码分页 */
async function loadUnmapped() {
  loading.value = true;
  try {
    const rawType = unmappedQuery.value.categoryEnum;
    const typeFilter =
      rawType === '1' || rawType === '2' || rawType === '22' || rawType === '23'
        ? String(rawType)
        : undefined;
    const params: PageUnmappedActivityParams = {
      ...unmappedQuery.value,
      categoryEnum: typeFilter,
      keyword: unmappedQuery.value.keyword?.trim() || undefined,
    };
    const res = await pageUnmappedActivityApi(params);
    const { content, totalCount } = parsePagedRowsFromApiData<UnmappedActivityItem>(res);
    unmappedData.value = content.map((row) => ({
      ...row,
      activityId: normalizeId(row.activityId),
      draftExternalCode: row.suggestedExternalCode?.trim() || '',
    }));
    unmappedTotal.value = totalCount;
  } catch (error) {
    const message = error instanceof Error && error.message ? error.message : '查询未对码清单失败';
    ElMessage.error(message);
    unmappedData.value = [];
    unmappedTotal.value = 0;
  } finally {
    loading.value = false;
  }
}

/** Tab 切换时刷新当前列表 */
function refreshCurrentTab() {
  if (activeTab.value === 'mapped') {
    void loadMapped();
  } else {
    void loadUnmapped();
  }
}

/** 已对码：查询回第一页 */
function handleMappedSearch() {
  mappedQuery.value.pageNo = 1;
  void loadMapped();
}

/** 已对码：Input 回车 */
function handleMappedKeywordEnter() {
  handleMappedSearch();
}

/** 已对码：筛选变更即搜 */
function handleMappedFilterChange() {
  handleMappedSearch();
}

/** 已对码：重置 */
function handleMappedReset() {
  mappedQuery.value = {
    pageNo: 1,
    pageSize: 20,
    keyword: '',
    categoryEnum: '',
    activeFlag: undefined,
  };
  void loadMapped();
}

/** 未对码：查询回第一页 */
function handleUnmappedSearch() {
  unmappedQuery.value.pageNo = 1;
  void loadUnmapped();
}

/** 未对码：Input 回车 */
function handleUnmappedKeywordEnter() {
  handleUnmappedSearch();
}

/** 未对码：业务类型变更即搜 */
function handleUnmappedFilterChange() {
  handleUnmappedSearch();
}

/** 未对码：重置 */
function handleUnmappedReset() {
  unmappedQuery.value = {
    pageNo: 1,
    pageSize: 20,
    keyword: '',
    categoryEnum: '',
  };
  void loadUnmapped();
}

/** 已对码分页 */
function handleMappedPagination(pagination: { limit: number; page: number }) {
  mappedQuery.value.pageNo = pagination.page;
  mappedQuery.value.pageSize = pagination.limit;
  void loadMapped();
}

/** 未对码分页 */
function handleUnmappedPagination(pagination: { limit: number; page: number }) {
  unmappedQuery.value.pageNo = pagination.page;
  unmappedQuery.value.pageSize = pagination.limit;
  void loadUnmapped();
}

/** 跳转未对码 Tab */
function handleGoUnmapped() {
  activeTab.value = 'unmapped';
  void loadUnmapped();
  ElMessage.info('请在未对码清单中填写外送码后批量保存');
}

/** 编辑已对码行 */
function handleEdit(row: LisPacsItemMappingItem) {
  dialogFormData.value = {
    ...row,
    id: normalizeId(row.id),
    activityId: normalizeId(row.activityId),
  };
  dialogVisible.value = true;
}

/** 批量填充建议外发码 */
function handleFillSuggested() {
  let filled = 0;
  for (const row of unmappedData.value) {
    const suggest = row.suggestedExternalCode?.trim();
    if (!suggest) {
      continue;
    }
    if (!String(row.draftExternalCode ?? '').trim()) {
      row.draftExternalCode = suggest;
      filled += 1;
    }
  }
  if (filled === 0) {
    ElMessage.info('没有可填充的建议外发码');
    return;
  }
  ElMessage.success(`已填充 ${filled} 条建议外发码`);
}

/** 批量保存未对码外送码 */
async function handleBatchSave() {
  const items = unmappedData.value
    .map((row) => {
      const activityId = normalizeId(row.activityId);
      const externalCode = String(row.draftExternalCode ?? '').trim();
      if (!activityId || !externalCode) {
        return null;
      }
      return {
        activityId,
        externalCode,
        externalName: row.activityName,
        activeFlag: true,
      };
    })
    .filter((item): item is NonNullable<typeof item> => item !== null);

  if (items.length === 0) {
    ElMessage.warning('请先填写外送码');
    return;
  }

  try {
    await ElMessageBox.confirm(`将保存 ${items.length} 条对照，确定继续吗？`, '批量保存', {
      type: 'warning',
    });
  } catch {
    return;
  }

  batchSaving.value = true;
  try {
    const res = await batchSaveLisPacsItemMappingApi({ items });
    const result = (res ?? {}) as BatchSaveLisPacsItemMappingResult;
    const succeeded = Number(result.succeeded ?? 0);
    const failed = Number(result.failed ?? 0);
    if (failed > 0) {
      const detail = (result.errors ?? []).slice(0, 3).join('；');
      ElMessage.warning(`成功 ${succeeded} 条，失败 ${failed} 条${detail ? `：${detail}` : ''}`);
    } else {
      ElMessage.success(`已保存 ${succeeded} 条对照`);
    }
    void loadUnmapped();
    void loadMapped();
  } catch {
    ElMessage.error('批量保存失败');
  } finally {
    batchSaving.value = false;
  }
}

/** 启用对照 */
async function handleActivate(row: LisPacsItemMappingItem) {
  const id = normalizeId(row.id);
  if (!id) {
    return;
  }
  try {
    await activateLisPacsItemMappingApi(id);
    ElMessage.success('已启用');
    void loadMapped();
  } catch {
    ElMessage.error('启用失败');
  }
}

/** 停用对照 */
async function handleDeactivate(row: LisPacsItemMappingItem) {
  const id = normalizeId(row.id);
  if (!id) {
    return;
  }
  try {
    await ElMessageBox.confirm('停用后外发将跳过该项目，确定停用吗？', '停用对照', {
      type: 'warning',
    });
    await deactivateLisPacsItemMappingApi(id);
    ElMessage.success('已停用');
    void loadMapped();
  } catch (error) {
    if (error !== 'cancel') {
      ElMessage.error('停用失败');
    }
  }
}

/** 删除对照 */
async function handleDelete(row: LisPacsItemMappingItem) {
  const id = normalizeId(row.id);
  if (!id) {
    return;
  }
  try {
    await ElMessageBox.confirm('删除后可在未对码清单中重新补码，确定删除吗？', '删除对照', {
      type: 'warning',
    });
    await deleteLisPacsItemMappingApi(id);
    ElMessage.success('已删除');
    void loadMapped();
  } catch (error) {
    if (error !== 'cancel') {
      ElMessage.error('删除失败');
    }
  }
}

/** 弹窗保存成功 */
function handleDialogSuccess() {
  void loadMapped();
  if (activeTab.value === 'unmapped') {
    void loadUnmapped();
  }
}

onMounted(() => {
  void loadUnmapped();
});
</script>

<template>
  <Page
    auto-content-height
    content-class="relative flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0"
  >
    <div class="flex min-h-0 flex-1 flex-col">
    <ElTabs v-model="activeTab" class="lis-pacs-tabs shrink-0" @tab-change="refreshCurrentTab">
      <ElTabPane label="未对码清单" name="unmapped" />
      <ElTabPane label="已对码" name="mapped" />
    </ElTabs>

    <L2ListShell
      v-if="activeTab === 'unmapped'"
      class="min-h-0 flex-1"
      :total="unmappedTotal"
      :page-no="unmappedQuery.pageNo"
      :page-size="unmappedQuery.pageSize || 20"
      :page-sizes="[10, 20, 50]"
      @pagination="handleUnmappedPagination"
    >
      <template #query>
        <L2QueryBar :searching="loading" @search="handleUnmappedSearch" @reset="handleUnmappedReset">
          <L2QueryField label="业务类型">
            <ElRadioGroup v-model="unmappedQuery.categoryEnum" @change="handleUnmappedFilterChange">
              <ElRadio v-for="opt in unmappedTypeOptions" :key="opt.value" :value="opt.value">
                {{ opt.label }}
              </ElRadio>
            </ElRadioGroup>
          </L2QueryField>
          <L2QueryField label="关键词">
            <ElInput
              v-model="unmappedQuery.keyword"
              clearable
              placeholder="院内码 / 名称"
              @keyup.enter="handleUnmappedKeywordEnter"
              @clear="handleUnmappedSearch"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template #toolbar>
        <ElButton @click="handleFillSuggested">填充建议码</ElButton>
        <ElButton
          type="primary"
          :loading="batchSaving"
          :disabled="pendingSaveCount === 0"
          @click="handleBatchSave"
        >
          批量保存{{ pendingSaveCount > 0 ? `（${pendingSaveCount}）` : '' }}
        </ElButton>
      </template>

      <ElTable
        v-loading="loading"
        class="h-full"
        height="100%"
        :data="unmappedData"
        border
        stripe
        row-key="activityId"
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
          :index="unmappedRowIndexMethod"
        />
        <ElTableColumn prop="categoryLabel" label="业务类型" width="100" align="center">
          <template #default="{ row }">
            {{ cellText(row.categoryLabel) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="activityBusNo" label="院内编码" width="140" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.activityBusNo) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="activityName" label="院内名称" min-width="180" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.activityName) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="draftExternalCode" label="外送码" width="180" align="center">
          <template #default="{ row }">
            <ElInput
              v-model="row.draftExternalCode"
              placeholder="填写外送码"
              clearable
              @click.stop
            />
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="suggestedExternalCode"
          label="建议外发码"
          width="140"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.suggestedExternalCode) }}
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <L2ListShell
      v-else
      class="min-h-0 flex-1"
      :total="mappedTotal"
      :page-no="mappedQuery.pageNo"
      :page-size="mappedQuery.pageSize || 20"
      :page-sizes="[10, 20, 50]"
      @pagination="handleMappedPagination"
    >
      <template #query>
        <L2QueryBar :searching="loading" @search="handleMappedSearch" @reset="handleMappedReset">
          <L2QueryField label="业务类型">
            <ElRadioGroup v-model="mappedQuery.categoryEnum" @change="handleMappedFilterChange">
              <ElRadio v-for="opt in mappedCategoryOptions" :key="opt.value" :value="opt.value">
                {{ opt.label }}
              </ElRadio>
            </ElRadioGroup>
          </L2QueryField>
          <L2QueryField label="状态">
            <ElSelect
              v-model="mappedQuery.activeFlag"
              clearable
              placeholder="全部"
              @change="handleMappedFilterChange"
            >
              <ElOption
                v-for="opt in activeFlagOptions.filter((o) => o.value !== '')"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="关键词">
            <ElInput
              v-model="mappedQuery.keyword"
              clearable
              placeholder="院内码 / 名称 / 外发码"
              @keyup.enter="handleMappedKeywordEnter"
              @clear="handleMappedSearch"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template #toolbar>
        <ElButton type="primary" @click="handleGoUnmapped">去未对码补码</ElButton>
      </template>

      <ElTable
        v-loading="loading"
        class="h-full"
        height="100%"
        :data="mappedData"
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
          :index="mappedRowIndexMethod"
        />
        <ElTableColumn prop="categoryLabel" label="业务类型" width="100" align="center">
          <template #default="{ row }">
            {{ cellText(row.categoryLabel) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="activityBusNo" label="院内编码" width="140" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.activityBusNo) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="activityName" label="院内名称" min-width="160" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.activityName) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="externalCode" label="外发码" width="140" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.externalCode) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="externalName" label="外发名称" min-width="140" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.externalName) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="activeFlag" label="状态" width="90" align="center">
          <template #default="{ row }">
            <ElTag :type="row.activeFlag ? 'success' : 'warning'" effect="plain">
              {{ row.activeFlag ? '启用' : '停用' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="200" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton type="primary" link @click.stop="handleEdit(row)">编辑</ElButton>
            <ElButton v-if="!row.activeFlag" type="primary" link @click.stop="handleActivate(row)">
              启用
            </ElButton>
            <ElButton v-if="row.activeFlag" type="warning" link @click.stop="handleDeactivate(row)">
              停用
            </ElButton>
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
  </Page>
</template>

<style scoped>
.lis-pacs-tabs {
  margin-bottom: 8px;
}
</style>
