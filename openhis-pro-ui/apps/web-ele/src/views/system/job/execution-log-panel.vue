<script lang="ts" setup>
/**
 * 定时任务 · 执行记录（L2）：删 TableLayout，换 L2ListShell。
 */
import type {
  ScheduledJobExecutionLog,
  ScheduledJobExecutionLogListParams,
  ScheduledJobTenantOption,
} from '#/api/core/system/scheduled-job';

import { onMounted, ref } from 'vue';

import { formatDateTime } from '@zxplat/utils';

import {
  ElInput,
  ElMessage,
  ElOption,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import {
  getScheduledJobExecutionLogListApi,
  listScheduledJobTenantOptionsApi,
} from '#/api/core/system/scheduled-job';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

defineOptions({
  name: 'ScheduledJobExecutionLogPanel',
});

interface Props {
  /** 从任务列表带入的任务标识筛选 */
  presetJobName?: string;
  presetJobGroup?: string;
}

const props = withDefaults(defineProps<Props>(), {
  presetJobName: '',
  presetJobGroup: '',
});

const tenantOptions = ref<ScheduledJobTenantOption[]>([]);

const queryParams = ref<ScheduledJobExecutionLogListParams>({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  jobName: '',
  jobGroup: '',
  tenantId: '',
  success: undefined,
});

type ScheduledJobExecutionLogRow = ScheduledJobExecutionLog & { _logRowKey: string };

const tableData = ref<ScheduledJobExecutionLogRow[]>([]);
const loading = ref(false);
const total = ref(0);

/**
 * 列表行唯一键。Snowflake Long 若被当成 Number，末位会抹平，多条记录 id 撞车后
 * 表格只会渲染去重后的行（表现为 total=4 却只见 2 行）。
 */
function buildLogRowKey(row: ScheduledJobExecutionLog, index: number) {
  const id = row.id != null && String(row.id) !== '' ? String(row.id) : '';
  return id ? `${id}#${index}` : `row-${index}`;
}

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

/** 加载租户下拉 */
async function loadTenantOptions() {
  try {
    tenantOptions.value = (await listScheduledJobTenantOptionsApi()) || [];
  } catch {
    tenantOptions.value = [];
  }
}

/** 加载执行历史分页 */
async function loadData() {
  loading.value = true;
  try {
    const tenantIdRaw = queryParams.value.tenantId;
    let tenantId: string | undefined;
    if (tenantIdRaw) {
      tenantId = preserveApiIdForRequest(tenantIdRaw);
    }
    let success: boolean | undefined;
    const successRaw = queryParams.value.success as boolean | string | undefined;
    if (successRaw === true || successRaw === 'true') {
      success = true;
    } else if (successRaw === false || successRaw === 'false') {
      success = false;
    }
    const response = await getScheduledJobExecutionLogListApi({
      pageNo: queryParams.value.pageNo,
      pageSize: queryParams.value.pageSize,
      keyword: queryParams.value.keyword || undefined,
      jobName: queryParams.value.jobName || undefined,
      jobGroup: queryParams.value.jobGroup || undefined,
      tenantId,
      success,
    });
    const content = response.content || [];
    tableData.value = content.map((row, index) => ({
      ...row,
      _logRowKey: buildLogRowKey(row, index),
    }));
    total.value = Number(response.totalCount) || 0;
  } catch {
    ElMessage.error('加载执行记录失败');
    tableData.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

/** 底栏分页 */
function handlePagination(pagination: { limit: number; page: number }) {
  queryParams.value.pageNo = pagination.page;
  queryParams.value.pageSize = pagination.limit;
  void loadData();
}

/** 查询回第一页 */
function handleSearch() {
  queryParams.value.pageNo = 1;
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

/** 重置筛选（保留从任务列表带入的 JobKey） */
function handleReset() {
  queryParams.value = {
    pageNo: 1,
    pageSize: 20,
    keyword: '',
    jobName: props.presetJobName || '',
    jobGroup: props.presetJobGroup || '',
    tenantId: '',
    success: undefined,
  };
  void loadData();
}

/** 从任务列表跳转时带入 JobKey 筛选 */
function applyPresetFilter(jobName: string, jobGroup: string) {
  queryParams.value.jobName = jobName;
  queryParams.value.jobGroup = jobGroup;
  queryParams.value.pageNo = 1;
  void loadData();
}

defineExpose({ applyPresetFilter, loadData });

onMounted(async () => {
  if (props.presetJobName) {
    queryParams.value.jobName = props.presetJobName;
  }
  if (props.presetJobGroup) {
    queryParams.value.jobGroup = props.presetJobGroup;
  }
  await loadTenantOptions();
  await loadData();
});
</script>

<template>
  <div class="execution-log-panel">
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
              placeholder="任务名/显示名"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="任务标识">
            <ElInput
              v-model="queryParams.jobName"
              clearable
              placeholder="JobName"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="任务组">
            <ElInput
              v-model="queryParams.jobGroup"
              clearable
              placeholder="JobGroup"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="租户">
            <ElSelect
              v-model="queryParams.tenantId"
              clearable
              filterable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="item in tenantOptions"
                :key="item.id"
                :label="`${item.name} (${item.code})`"
                :value="item.id"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="结果">
            <ElSelect
              v-model="queryParams.success"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption label="成功" value="true" />
              <ElOption label="失败" value="false" />
            </ElSelect>
          </L2QueryField>
        </L2QueryBar>
      </template>

      <ElTable
        v-loading="loading"
        class="h-full"
        height="100%"
        :data="tableData"
        border
        stripe
        row-key="_logRowKey"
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
        <ElTableColumn prop="finishedAt" label="执行时间" width="170" align="center">
          <template #default="{ row }">
            {{ row.finishedAt ? formatDateTime(row.finishedAt) : '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="displayName" label="任务" min-width="140" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.displayName || row.jobName) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="jobGroup" label="分组" width="90" align="center">
          <template #default="{ row }">
            {{ cellText(row.jobGroup) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="tenantName" label="租户" width="120" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.tenantName) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="executionTypeLabel" label="触发方式" width="100" align="center">
          <template #default="{ row }">
            {{ cellText(row.executionTypeLabel) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="success" label="结果" width="80" align="center">
          <template #default="{ row }">
            <ElTag :type="row.success ? 'success' : 'danger'" effect="plain">
              {{ row.successLabel || (row.success ? '成功' : '失败') }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="durationMs" label="耗时(ms)" width="90" align="right" header-align="right">
          <template #default="{ row }">
            {{ row.durationMs ?? '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="errorMessage"
          label="错误信息"
          min-width="200"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.errorMessage) }}
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>
  </div>
</template>

<style scoped>
.execution-log-panel {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
}

.execution-log-panel :deep(.l2-list-shell) {
  height: 100%;
}
</style>
