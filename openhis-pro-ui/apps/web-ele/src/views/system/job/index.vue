<script lang="ts" setup>
/**
 * 定时任务（L2）：任务配置 Tab 用 L2ListShell；执行记录 Tab 不变。
 */
import type {
  ScheduledJobInfo,
  ScheduledJobListParams,
  ScheduledJobTenantOption,
} from '#/api/core/system/scheduled-job';

import { onMounted, ref } from 'vue';

import { Page } from '@zxplat/common-ui';
import { formatDateTime } from '@zxplat/utils';

import {
  ElButton,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTabPane,
  ElTabs,
  ElTag,
} from 'element-plus';

import {
  changeScheduledJobStatusApi,
  deleteScheduledJobApi,
  getScheduledJobListApi,
  listScheduledJobTenantOptionsApi,
  runScheduledJobNowApi,
} from '#/api/core/system/scheduled-job';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import EditDialog from './edit-dialog.vue';
import ExecutionLogPanel from './execution-log-panel.vue';

defineOptions({
  name: 'ScheduledJobList',
});

type ScheduledJobTableRow = ScheduledJobInfo & { _jobRowKey: string };

const activeTab = ref('jobs');
const executionLogPanelRef = ref<InstanceType<typeof ExecutionLogPanel> | null>(null);
const tenantOptions = ref<ScheduledJobTenantOption[]>([]);

const queryParams = ref<ScheduledJobListParams>({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  jobGroup: '',
  status: '',
  tenantId: '',
});

const tableData = ref<ScheduledJobTableRow[]>([]);
const loading = ref(false);
const total = ref(0);

const dialogVisible = ref(false);
const dialogFormData = ref<Partial<ScheduledJobInfo>>({});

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

/** 列表行唯一键（Quartz JobKey） */
function buildJobRowKey(row: ScheduledJobInfo, index: number) {
  const name = row.jobName?.trim();
  const group = row.jobGroup?.trim() || 'DEFAULT';
  if (!name) {
    return `row-${index}`;
  }
  return `${group}/${name}`;
}

/** 仅运行中展示下次执行时间 */
function formatNextFireTime(row: ScheduledJobInfo) {
  if (row.status !== 'NORMAL') {
    return '--';
  }
  return row.nextFireTime ? formatDateTime(row.nextFireTime) : '--';
}

/** 任务显示名 */
function jobDisplayName(row: ScheduledJobInfo) {
  return row.displayName || row.jobName || '--';
}

/** 执行计划文案 */
function cronPlanText(row: ScheduledJobInfo) {
  return row.cronDescription || row.cronExpression || '--';
}

/** 加载租户下拉 */
async function loadTenantOptions() {
  try {
    tenantOptions.value = (await listScheduledJobTenantOptionsApi()) || [];
  } catch {
    tenantOptions.value = [];
  }
}

/** 加载定时任务分页列表 */
async function loadData() {
  loading.value = true;
  try {
    const tenantIdRaw = queryParams.value.tenantId;
    let tenantId: number | string | undefined;
    if (tenantIdRaw) {
      tenantId = preserveApiIdForRequest(tenantIdRaw);
    }
    const response = await getScheduledJobListApi({
      pageNo: queryParams.value.pageNo,
      pageSize: queryParams.value.pageSize,
      keyword: queryParams.value.keyword || undefined,
      jobGroup: queryParams.value.jobGroup || undefined,
      status: queryParams.value.status || undefined,
      tenantId: tenantId as string | undefined,
    });
    const { content, totalCount } = parsePagedRowsFromApiData<ScheduledJobInfo>(response);
    tableData.value = content.map((row, index) => ({
      ...row,
      _jobRowKey: buildJobRowKey(row, index),
    }));
    total.value = totalCount;
  } catch {
    ElMessage.error('加载定时任务失败，请稍后重试');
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

/** 下拉筛选变更即搜 */
function handleFilterChange() {
  handleSearch();
}

/** 重置筛选 */
function handleReset() {
  queryParams.value = {
    pageNo: 1,
    pageSize: 20,
    keyword: '',
    jobGroup: '',
    status: '',
    tenantId: '',
  };
  void loadData();
}

/** 底栏分页 */
function handlePagination(payload: { page: number; limit: number }) {
  queryParams.value.pageNo = payload.page;
  queryParams.value.pageSize = payload.limit;
  void loadData();
}

/** 打开新增任务 */
function handleAdd() {
  dialogFormData.value = {};
  dialogVisible.value = true;
}

/** 打开编辑任务 */
function handleEdit(row: ScheduledJobInfo) {
  dialogFormData.value = { ...row, parameters: row.parameters ? [...row.parameters] : [] };
  dialogVisible.value = true;
}

/** 跳转执行记录 Tab 并带入 JobKey */
function handleViewLogs(row: ScheduledJobInfo) {
  activeTab.value = 'logs';
  executionLogPanelRef.value?.applyPresetFilter(row.jobName, row.jobGroup);
}

/** 删除 Quartz 任务 */
async function handleDelete(row: ScheduledJobInfo) {
  try {
    await ElMessageBox.confirm(
      `确定删除任务「${row.displayName || row.jobName}」吗？删除后无法恢复。`,
      '提示',
      { type: 'warning', confirmButtonText: '确定', cancelButtonText: '取消' },
    );
    await deleteScheduledJobApi({ jobName: row.jobName, jobGroup: row.jobGroup });
    ElMessage.success('删除成功');
    void loadData();
  } catch (error: unknown) {
    if (error !== 'cancel') {
      ElMessage.error('删除失败，请稍后重试');
    }
  }
}

/** 切换暂停/运行 */
async function handleToggleStatus(row: ScheduledJobInfo) {
  const nextStatus = row.status === 'NORMAL' ? 'PAUSE' : 'NORMAL';
  const actionLabel = nextStatus === 'PAUSE' ? '暂停' : '启用';
  try {
    const updated = await changeScheduledJobStatusApi({
      jobName: row.jobName,
      jobGroup: row.jobGroup,
      status: nextStatus,
    });
    if (updated?.status !== nextStatus) {
      ElMessage.error(`${actionLabel}未生效，请刷新后重试`);
      await loadData();
      return;
    }
    ElMessage.success(`${actionLabel}成功`);
    if (updated?.jobName && updated?.jobGroup) {
      const index = tableData.value.findIndex(
        (item) => item.jobName === updated.jobName && item.jobGroup === updated.jobGroup,
      );
      if (index >= 0) {
        tableData.value[index] = { ...tableData.value[index], ...updated };
      }
    }
    await loadData();
  } catch {
    ElMessage.error(`${actionLabel}失败，请稍后重试`);
  }
}

/** 立即触发一次执行 */
async function handleRunNow(row: ScheduledJobInfo) {
  try {
    await ElMessageBox.confirm(
      `确定立即执行任务「${row.displayName || row.jobName}」吗？`,
      '立即执行',
      { type: 'info', confirmButtonText: '执行', cancelButtonText: '取消' },
    );
    await runScheduledJobNowApi({ jobName: row.jobName, jobGroup: row.jobGroup });
    ElMessage.success('已触发执行，可在执行记录查看结果');
  } catch (error: unknown) {
    if (error !== 'cancel') {
      ElMessage.error('触发失败，请稍后重试');
    }
  }
}

/** 弹窗保存成功后刷新 */
function handleDialogSuccess() {
  void loadData();
}

onMounted(async () => {
  await loadTenantOptions();
  await loadData();
});
</script>

<template>
  <Page
    auto-content-height
    content-class="relative flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0"
  >
    <ElTabs v-model="activeTab" class="job-tabs flex min-h-0 flex-1 flex-col">
      <ElTabPane label="任务配置" name="jobs" class="min-h-0 flex-1">
        <L2ListShell
          class="h-full min-h-0"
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
                  placeholder="任务名/显示名/处理器"
                  @keyup.enter="handleKeywordEnter"
                  @clear="handleSearch"
                />
              </L2QueryField>
              <L2QueryField label="租户">
                <ElSelect
                  v-model="queryParams.tenantId"
                  clearable
                  placeholder="全部"
                  @change="handleFilterChange"
                >
                  <ElOption
                    v-for="item in tenantOptions"
                    :key="String(item.id)"
                    :label="`${item.name} (${item.code})`"
                    :value="String(item.id ?? '')"
                  />
                </ElSelect>
              </L2QueryField>
              <L2QueryField label="任务组">
                <ElInput
                  v-model="queryParams.jobGroup"
                  clearable
                  placeholder="如 DEFAULT"
                  @keyup.enter="handleKeywordEnter"
                  @clear="handleSearch"
                />
              </L2QueryField>
              <L2QueryField label="状态">
                <ElSelect
                  v-model="queryParams.status"
                  clearable
                  placeholder="全部"
                  @change="handleFilterChange"
                >
                  <ElOption label="运行中" value="NORMAL" />
                  <ElOption label="已暂停" value="PAUSE" />
                </ElSelect>
              </L2QueryField>
            </L2QueryBar>
          </template>

          <template #toolbar>
            <ElButton type="primary" @click="handleAdd">新增任务</ElButton>
          </template>

          <ElTable
            v-loading="loading"
            class="h-full"
            height="100%"
            :data="tableData"
            border
            stripe
            row-key="_jobRowKey"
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
              label="任务名称"
              min-width="140"
              align="center"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                {{ jobDisplayName(row) }}
              </template>
            </ElTableColumn>
            <ElTableColumn
              prop="jobName"
              label="任务标识"
              min-width="120"
              align="center"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                {{ cellText(row.jobName) }}
              </template>
            </ElTableColumn>
            <ElTableColumn
              prop="jobGroup"
              label="分组"
              width="90"
              align="center"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                {{ cellText(row.jobGroup) }}
              </template>
            </ElTableColumn>
            <ElTableColumn
              prop="tenantName"
              label="租户"
              width="110"
              align="center"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                {{ cellText(row.tenantName) }}
              </template>
            </ElTableColumn>
            <ElTableColumn
              prop="jobBeanName"
              label="处理器"
              min-width="120"
              align="center"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                {{ cellText(row.jobBeanName) }}
              </template>
            </ElTableColumn>
            <ElTableColumn
              label="执行计划"
              min-width="160"
              align="center"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                {{ cronPlanText(row) }}
              </template>
            </ElTableColumn>
            <ElTableColumn prop="status" label="状态" width="90" align="center">
              <template #default="{ row }">
                <ElTag :type="row.status === 'NORMAL' ? 'success' : 'info'" effect="plain">
                  {{ row.statusLabel || (row.status === 'NORMAL' ? '运行中' : '已暂停') }}
                </ElTag>
              </template>
            </ElTableColumn>
            <ElTableColumn label="下次执行" width="165" align="center">
              <template #default="{ row }">
                {{ formatNextFireTime(row) }}
              </template>
            </ElTableColumn>
            <ElTableColumn label="操作" width="300" align="center" fixed="right">
              <template #default="{ row }">
                <ElButton type="primary" link @click.stop="handleEdit(row)">编辑</ElButton>
                <ElButton type="primary" link @click.stop="handleViewLogs(row)">执行记录</ElButton>
                <ElButton
                  :type="row.status === 'NORMAL' ? 'warning' : 'primary'"
                  link
                  @click.stop="handleToggleStatus(row)"
                >
                  {{ row.status === 'NORMAL' ? '暂停' : '启用' }}
                </ElButton>
                <ElButton type="primary" link @click.stop="handleRunNow(row)">立即执行</ElButton>
                <ElButton type="danger" link @click.stop="handleDelete(row)">删除</ElButton>
              </template>
            </ElTableColumn>
          </ElTable>
        </L2ListShell>
      </ElTabPane>

      <ElTabPane label="执行记录" name="logs">
        <ExecutionLogPanel ref="executionLogPanelRef" />
      </ElTabPane>
    </ElTabs>

    <EditDialog
      v-model:visible="dialogVisible"
      :form-data="dialogFormData"
      @success="handleDialogSuccess"
    />
  </Page>
</template>

<style scoped>
.job-tabs {
  min-height: 0;
}

.job-tabs :deep(.el-tabs__header) {
  margin-bottom: 12px;
}

.job-tabs :deep(.el-tabs__content) {
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

.job-tabs :deep(.el-tab-pane) {
  height: 100%;
  min-height: 0;
}
</style>
