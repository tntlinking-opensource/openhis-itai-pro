<script lang="ts" setup>
/**
 * 基础数据 · 频次列表（L2）：L2ListShell + L2QueryBar。
 */
import type {
  FrequencyInitResponse,
  FrequencyItem,
  PageFrequencyParams,
  PageFrequencyResponse,
} from '#/api/basic/frequency';
import type { ApiResponse } from '#/types/api-response';

import { onActivated, onMounted, ref } from 'vue';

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
  deleteFrequencyApi,
  disableFrequencyApi,
  enableFrequencyApi,
  initFrequencyApi,
  pageFrequencyApi,
  refreshFrequencyCacheApi,
} from '#/api/basic/frequency';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import EditDialog from './edit-dialog.vue';

defineOptions({ name: 'BasicFrequencyIndex' });

const queryParams = ref<PageFrequencyParams>({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
});

const tableData = ref<FrequencyItem[]>([]);
const loading = ref(false);
const total = ref(0);
const cacheRefreshing = ref(false);

const statusOptions = ref<FrequencyInitResponse['statusOptions']>([]);
const cycleTypeOptions = ref<FrequencyInitResponse['cycleTypeOptions']>([]);
const sceneOptions = ref<FrequencyInitResponse['sceneOptions']>([]);
const allowCrossDayOptions = ref<FrequencyInitResponse['allowCrossDayOptions']>([]);
const periodUnitOptions = ref<FrequencyInitResponse['periodUnitOptions']>([]);

const dialogVisible = ref(false);
const dialogFormData = ref<Partial<FrequencyItem> & { id?: string }>({});
const isCopyMode = ref(false);

/** 序号跨页连续 */
function rowIndexMethod(index: number) {
  return (queryParams.value.pageNo - 1) * (queryParams.value.pageSize || 20) + index + 1;
}

/** 是否启用态 */
function isFrequencyActive(v: unknown): boolean {
  if (v === true || v === 1) return true;
  if (v === false || v === 0) return false;
  const s = v === null || v === undefined ? '' : String(v).trim();
  return s === '1' || s.toLowerCase() === 'true';
}

/** 选项文案 */
function optionLabel(
  options: Array<{ label: string; value: string }> | undefined,
  v: unknown,
): string {
  if (v === null || v === undefined || String(v).trim() === '') return '--';
  const hit = (options ?? []).find((o) => o.value === String(v));
  return hit?.label ?? String(v);
}

/** 周期类型展示 */
function cycleTypeLabel(v: unknown): string {
  return optionLabel(cycleTypeOptions.value, v);
}

/** 状态展示 */
function activeFlagLabel(v: unknown): string {
  return optionLabel(statusOptions.value, v);
}

/** 状态 Tag 类型 */
function activeFlagTagType(v: FrequencyItem['activeFlag']): 'success' | 'warning' {
  return isFrequencyActive(v) ? 'success' : 'warning';
}

/** 跨日策略展示 */
function allowCrossDayLabel(v: unknown): string {
  return optionLabel(allowCrossDayOptions.value, v);
}

/** 周期单位展示 */
function periodUnitLabel(v: unknown): string {
  return optionLabel(periodUnitOptions.value, v);
}

/** 执行周期展示 */
function executionPeriodLabel(row: FrequencyItem): string {
  if (row.executionPeriod === null || row.executionPeriod === undefined) return '--';
  const unit = periodUnitLabel(row.executionPeriodUnit);
  return unit === '--' ? String(row.executionPeriod) : `${row.executionPeriod}${unit}`;
}

/** 适用场景展示 */
function applicableScenesLabel(v: null | string | undefined): string {
  if (v === null || v === undefined || String(v).trim() === '') return '--';
  const parts = String(v)
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean)
    .map((key) => optionLabel(sceneOptions.value, key));
  return parts.length > 0 ? parts.join('、') : '--';
}

/** 初始化选项 */
async function loadInitOptions() {
  try {
    const res = await initFrequencyApi();
    const data =
      res && typeof res === 'object' && 'data' in res
        ? (res as ApiResponse<FrequencyInitResponse>).data
        : (res as FrequencyInitResponse);
    statusOptions.value = data?.statusOptions ?? [];
    cycleTypeOptions.value = data?.cycleTypeOptions ?? [];
    sceneOptions.value = data?.sceneOptions ?? [];
    allowCrossDayOptions.value = data?.allowCrossDayOptions ?? [];
    periodUnitOptions.value = data?.periodUnitOptions ?? [];
  } catch {
    statusOptions.value = [];
    cycleTypeOptions.value = [];
    sceneOptions.value = [];
    allowCrossDayOptions.value = [];
    periodUnitOptions.value = [];
  }
}

/** 拉列表 */
async function loadData() {
  loading.value = true;
  try {
    const res = await pageFrequencyApi(queryParams.value);
    const data: PageFrequencyResponse | undefined = (res as { data?: PageFrequencyResponse })?.data;
    const list = data?.content ?? [];
    const totalCount = data?.totalCount ?? data?.totalElements ?? 0;
    tableData.value = Array.isArray(list) ? list : [];
    total.value = Number(totalCount);
  } catch {
    ElMessage.error('查询失败，请稍后重试');
    tableData.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

/** 搜索 */
function handleSearch() {
  queryParams.value.pageNo = 1;
  void loadData();
}

/** 回车搜 */
function handleKeywordEnter() {
  handleSearch();
}

/** 重置 */
function handleReset() {
  queryParams.value = {
    pageNo: 1,
    pageSize: 20,
    keyword: '',
  };
  void loadData();
}

/** 分页 */
function handlePagination(payload: { page: number; limit: number }) {
  queryParams.value.pageNo = payload.page;
  queryParams.value.pageSize = payload.limit;
  void loadData();
}

/** 新增 */
function handleAdd() {
  isCopyMode.value = false;
  dialogFormData.value = {};
  dialogVisible.value = true;
}

/** 编辑 */
function handleEdit(row: FrequencyItem) {
  isCopyMode.value = false;
  dialogFormData.value = {
    ...row,
    id: row.id !== null && row.id !== undefined ? String(row.id) : undefined,
  };
  dialogVisible.value = true;
}

/** 复制 */
function handleCopy(row: FrequencyItem) {
  isCopyMode.value = true;
  const { id: _id, rateCode: _code, ...rest } = row;
  dialogFormData.value = {
    ...rest,
    rateCode: undefined,
    name: rest.name ? `${rest.name}（复制）` : '',
  };
  dialogVisible.value = true;
}

/** 弹窗保存成功 */
function handleDialogSuccess() {
  void loadData();
}

/** 启用 */
async function handleEnable(row: FrequencyItem) {
  const id = row.id !== null && row.id !== undefined ? String(row.id) : undefined;
  if (!id) {
    ElMessage.warning('缺少频次ID');
    return;
  }
  try {
    await enableFrequencyApi(id);
    ElMessage.success('已启用');
    void loadData();
  } catch {
    ElMessage.error('启用失败，请稍后重试');
  }
}

/** 停用 */
async function handleDisable(row: FrequencyItem) {
  const id = row.id !== null && row.id !== undefined ? String(row.id) : undefined;
  if (!id) {
    ElMessage.warning('缺少频次ID');
    return;
  }
  try {
    await ElMessageBox.confirm(
      '停用后该频次将不再出现在新业务的频次选择中，历史记录仍可查看。确定停用吗？',
      '停用频次',
      { confirmButtonText: '确定', cancelButtonText: '取消', type: 'warning' },
    );
    await disableFrequencyApi(id);
    ElMessage.success('已停用');
    void loadData();
  } catch (error) {
    if (error !== 'cancel') {
      ElMessage.error('停用失败，请稍后重试');
    }
  }
}

/** 删除 */
async function handleDelete(row: FrequencyItem) {
  const id = row.id !== null && row.id !== undefined ? String(row.id) : undefined;
  if (!id) {
    ElMessage.warning('缺少频次ID');
    return;
  }
  try {
    await ElMessageBox.confirm(
      '建议优先使用「停用」而非删除。删除后该频次将不再出现在列表中（逻辑删除），确定继续吗？',
      '删除频次',
      { confirmButtonText: '确定删除', cancelButtonText: '取消', type: 'warning' },
    );
    loading.value = true;
    await deleteFrequencyApi(id);
    ElMessage.success('删除成功');
    void loadData();
  } catch (error) {
    if (error !== 'cancel') {
      ElMessage.error('删除失败，请稍后重试');
    }
  } finally {
    loading.value = false;
  }
}

/** 刷新频次缓存 */
async function handleRefreshFrequencyCache() {
  try {
    await ElMessageBox.confirm(
      '将清空本进程内频次展开缓存与启用频次下拉软缓存，后续医嘱执行计划点与开立下拉会重新从数据库加载。是否继续？',
      '刷新频次缓存',
      { confirmButtonText: '确定', cancelButtonText: '取消', type: 'warning' },
    );
    cacheRefreshing.value = true;
    await refreshFrequencyCacheApi();
    ElMessage.success('频次缓存已刷新，请重新打开相关业务页核对计划点');
    await loadData();
  } catch (error: unknown) {
    if (error !== 'cancel') {
      ElMessage.error('刷新缓存失败，请稍后重试');
    }
  } finally {
    cacheRefreshing.value = false;
  }
}

onMounted(async () => {
  await loadInitOptions();
  await loadData();
});

onActivated(() => {
  if (sessionStorage.getItem('frequencyRefresh') === 'true') {
    sessionStorage.removeItem('frequencyRefresh');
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
              placeholder="频次名称或编码"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template #toolbar>
        <ElButton type="primary" @click="handleAdd">新增</ElButton>
        <ElButton plain :loading="cacheRefreshing" @click="handleRefreshFrequencyCache">
          刷新缓存
        </ElButton>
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
          fixed="left"
          :index="rowIndexMethod"
        />
        <ElTableColumn
          prop="rateCode"
          label="频次编码"
          width="110"
          align="center"
          fixed="left"
          show-overflow-tooltip
        />
        <ElTableColumn
          prop="name"
          label="频次名称"
          min-width="120"
          align="center"
          fixed="left"
          show-overflow-tooltip
        />
        <ElTableColumn prop="activeFlag" label="状态" width="80" align="center">
          <template #default="{ row }">
            <ElTag :type="activeFlagTagType(row.activeFlag)" effect="plain">
              {{ activeFlagLabel(row.activeFlag) }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="cycleType" label="周期类型" width="100" align="center">
          <template #default="{ row }">
            {{ cycleTypeLabel(row.cycleType) }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="dayTimes"
          label="执行时点"
          min-width="130"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ row.dayTimes || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="dayCount" label="日计数" width="75" align="center">
          <template #default="{ row }">
            {{ row.dayCount ?? '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="executionPeriod" label="执行周期" width="90" align="center">
          <template #default="{ row }">
            {{ executionPeriodLabel(row) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="dayInterval" label="日间隔" width="75" align="center">
          <template #default="{ row }">
            {{ row.dayInterval ?? '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="totalExecutionCount" label="总次数" width="75" align="center">
          <template #default="{ row }">
            {{ row.totalExecutionCount ?? '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="applicableScenes"
          label="适用场景"
          min-width="110"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ applicableScenesLabel(row.applicableScenes) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="allowCrossDay" label="跨日策略" width="95" align="center">
          <template #default="{ row }">
            {{ allowCrossDayLabel(row.allowCrossDay) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="sortNo" label="排序" width="65" align="center">
          <template #default="{ row }">
            {{ row.sortNo ?? '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="200" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton type="primary" link @click.stop="handleEdit(row)">编辑</ElButton>
            <ElButton type="primary" link @click.stop="handleCopy(row)">复制</ElButton>
            <ElButton
              v-if="!isFrequencyActive(row.activeFlag)"
              type="primary"
              link
              @click.stop="handleEnable(row)"
            >
              启用
            </ElButton>
            <ElButton
              v-if="isFrequencyActive(row.activeFlag)"
              type="warning"
              link
              @click.stop="handleDisable(row)"
            >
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
      :is-copy-mode="isCopyMode"
      @success="handleDialogSuccess"
    />
  </Page>
</template>
