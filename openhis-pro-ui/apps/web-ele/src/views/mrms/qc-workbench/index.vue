<script setup lang="ts">
/** 病案质控工作台（L2 主表 + 抽屉缺陷表） */
import type {
  CaseRecordListItemDto,
  QcDefectDto,
  QcRunSummaryDto,
  QueryCaseRecordParams,
} from '#/api/mrms/types';

import { computed, onMounted, reactive, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';

import { Page } from '@zxplat/common-ui';
import { formatDateTime } from '@zxplat/utils';

import {
  ElButton,
  ElDatePicker,
  ElDescriptions,
  ElDescriptionsItem,
  ElDrawer,
  ElForm,
  ElFormItem,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import {
  addManualDefectApi,
  archiveCaseRecordApi,
  closeDefectApi,
  listDefectsApi,
  listQcRunsApi,
  queryCaseRecordPageApi,
  rerunQcApi,
  startQcApi,
} from '#/api/mrms';
import AppDialog from '#/components/app-dialog.vue';
import { useRequest } from '#/hooks/use-request';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

import {
  CASE_RECORD_STATUS_LABEL,
  CASE_RECORD_STATUS_OPTIONS,
  CASE_RECORD_STATUS_TAG,
} from '../mrms.constants';
import {
  QC_DEFECT_SEVERITY_LABEL,
  QC_DEFECT_SEVERITY_OPTIONS,
  QC_DEFECT_SEVERITY_TAG,
  QC_DEFECT_STATUS_LABEL,
  QC_DEFECT_STATUS_TAG,
  QC_WORKBENCH_DEFAULT_STATUSES,
  QUALITY_GRADE_OPTIONS,
} from './qc.constants';

defineOptions({ name: 'MrmsQcWorkbench' });

const router = useRouter();
const route = useRoute();
const tableData = ref<CaseRecordListItemDto[]>([]);
const total = ref(0);
const loading = ref(false);

const queryParams = reactive<QueryCaseRecordParams & { dischargeRange?: string[] }>({
  pageNo: 1,
  pageSize: 20,
  statusCodes: [...QC_WORKBENCH_DEFAULT_STATUSES],
});

const drawerVisible = ref(false);
const activeRow = ref<CaseRecordListItemDto | null>(null);
const defects = ref<QcDefectDto[]>([]);
const qcRuns = ref<QcRunSummaryDto[]>([]);
const lastRunSummary = ref<{ openBlockCount?: number; openWarnCount?: number; passed?: boolean }>(
  {},
);

const manualDefectVisible = ref(false);
const manualSeverity = ref('warn');
const manualMessage = ref('');

const archiveVisible = ref(false);
const qualityGradeCode = ref('');

const activeCaseRecordId = computed(() => preserveApiIdForRequest(activeRow.value?.caseRecordId));

const activeStatus = computed(() => activeRow.value?.statusCode ?? '');

const canStartQc = computed(() => false /* 质控未开放 */);
const canRerunOrArchive = computed(() => activeStatus.value === 'PENDING_ARCHIVE');
const canOpenVolume = computed(() => activeStatus.value === 'ARCHIVED');

const { run: runPage, loading: pageLoading } = useRequest(queryCaseRecordPageApi, {
  manual: true,
  onSuccess: (data) => {
    const parsed = parsePagedRowsFromApiData<CaseRecordListItemDto>(data);
    tableData.value = parsed.content;
    total.value = parsed.totalCount;
  },
});

watch(pageLoading, (v) => {
  loading.value = v ?? false;
});

const { run: runListDefects, loading: defectsLoading } = useRequest(listDefectsApi, {
  manual: true,
  onSuccess: (data) => {
    defects.value = data ?? [];
  },
});

const { run: runListRuns, loading: runsLoading } = useRequest(listQcRunsApi, {
  manual: true,
  onSuccess: (data) => {
    qcRuns.value = data ?? [];
  },
});

const { run: runStartQc, loading: startingQc } = useRequest(startQcApi, {
  manual: true,
  onSuccess: (data) => {
    ElMessage.success('已开始质控');
    applyRunResult(data);
    refreshActiveRow();
  },
});

const { run: runRerunQc, loading: rerunningQc } = useRequest(rerunQcApi, {
  manual: true,
  onSuccess: (data) => {
    ElMessage.success('质控已重新执行');
    applyRunResult(data);
    loadDetail();
  },
});

const { run: runCloseDefect, loading: closingDefect } = useRequest(closeDefectApi, {
  manual: true,
  onSuccess: () => {
    ElMessage.success('缺陷已关闭');
    loadDetail();
  },
});

const { run: runAddManual, loading: addingManual } = useRequest(addManualDefectApi, {
  manual: true,
  onSuccess: () => {
    manualDefectVisible.value = false;
    manualMessage.value = '';
    ElMessage.success('已登记手工缺陷');
    loadDetail();
  },
});

const { run: runArchive, loading: archiving } = useRequest(archiveCaseRecordApi, {
  manual: true,
  onSuccess: () => {
    archiveVisible.value = false;
    ElMessage.success('归档成功');
    drawerVisible.value = false;
    getList();
  },
});

const L2_TABLE_HEADER = {
  background: '#f5f7fa',
  color: '#303133',
  fontWeight: '600',
  borderColor: '#b0b5bf',
} as const;

const L2_TABLE_CELL = { borderColor: '#b0b5bf' } as const;

const statusFilterOptions = computed(() =>
  CASE_RECORD_STATUS_OPTIONS.filter((o) => QC_WORKBENCH_DEFAULT_STATUSES.includes(o.value as never)),
);

function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

function rowIndexMethod(index: number) {
  return (queryParams.pageNo - 1) * (queryParams.pageSize || 20) + index + 1;
}

function handleSearch() {
  queryParams.pageNo = 1;
  void getList();
}

function fmtTime(v?: string): string {
  if (!v) {
    return '';
  }
  return formatDateTime(v);
}

function buildQuery(): QueryCaseRecordParams {
  const range = queryParams.dischargeRange;
  const singleStatus = queryParams.statusCode?.trim();
  return {
    pageNo: queryParams.pageNo,
    pageSize: queryParams.pageSize,
    keyword: queryParams.keyword?.trim() || undefined,
    statusCode: singleStatus || undefined,
    statusCodes: singleStatus ? undefined : queryParams.statusCodes,
    dscgFrom: range?.[0],
    dscgTo: range?.[1],
  };
}

async function getList() {
  await runPage(buildQuery());
}

function handleReset() {
  queryParams.pageNo = 1;
  queryParams.pageSize = 20;
  queryParams.keyword = undefined;
  queryParams.statusCode = undefined;
  queryParams.statusCodes = [...QC_WORKBENCH_DEFAULT_STATUSES];
  queryParams.dischargeRange = undefined;
  getList();
}

/** 分页变更（L2ListShell 契约为 page/limit） */
function handlePagination(pagination: { page: number; limit: number }) {
  queryParams.pageNo = pagination.page;
  queryParams.pageSize = pagination.limit;
  getList();
}

function statusText(row: CaseRecordListItemDto): string {
  return row.statusLabel || CASE_RECORD_STATUS_LABEL[row.statusCode ?? ''] || row.statusCode || '';
}

function applyRunResult(data: {
  openBlockCount?: number;
  openWarnCount?: number;
  passed?: boolean;
  defects?: QcDefectDto[];
  caseRecord?: { statusCode?: string; statusLabel?: string };
}) {
  lastRunSummary.value = {
    openBlockCount: data.openBlockCount,
    openWarnCount: data.openWarnCount,
    passed: data.passed,
  };
  if (data.defects) {
    defects.value = data.defects;
  }
  if (data.caseRecord?.statusCode && activeRow.value) {
    activeRow.value = {
      ...activeRow.value,
      statusCode: data.caseRecord.statusCode,
      statusLabel: data.caseRecord.statusLabel,
    };
  }
}

function refreshActiveRow() {
  const id = activeCaseRecordId.value;
  if (!id) {
    return;
  }
  const found = tableData.value.find((r) => preserveApiIdForRequest(r.caseRecordId) === id);
  if (found) {
    activeRow.value = { ...found };
  }
  getList();
  loadDetail();
}

async function loadDetail() {
  const id = activeCaseRecordId.value;
  if (!id) {
    return;
  }
  await Promise.all([runListDefects({ caseRecordId: id }), runListRuns({ caseRecordId: id })]);
}

function openWorkbench(row: CaseRecordListItemDto) {
  activeRow.value = row;
  drawerVisible.value = true;
  lastRunSummary.value = {};
  loadDetail();
}

async function onStartQc() {
  const id = activeCaseRecordId.value;
  if (!id) {
    return;
  }
  await ElMessageBox.confirm('确认开始质控？状态将变为「质控中」并执行规则。', '开始质控', {
    type: 'warning',
  });
  await runStartQc({ caseRecordId: id });
}

async function onRerunQc() {
  const id = activeCaseRecordId.value;
  if (!id) {
    return;
  }
  await runRerunQc({ caseRecordId: id });
}

function openManualDefect() {
  manualSeverity.value = 'warn';
  manualMessage.value = '';
  manualDefectVisible.value = true;
}

async function confirmManualDefect() {
  const id = activeCaseRecordId.value;
  const message = manualMessage.value.trim();
  if (!id || !message) {
    ElMessage.warning('请填写缺陷描述');
    return;
  }
  await runAddManual({
    caseRecordId: id,
    severityCode: manualSeverity.value,
    defectMessage: message,
  });
}

async function onCloseDefect(row: QcDefectDto) {
  const defectId = preserveApiIdForRequest(row.defectId);
  if (!defectId) {
    return;
  }
  await runCloseDefect({ defectId });
}

function openArchiveDialog() {
  qualityGradeCode.value = '';
  archiveVisible.value = true;
}

async function confirmArchive() {
  const id = activeCaseRecordId.value;
  if (!id) {
    return;
  }
  await ElMessageBox.confirm(
    '确认归档？归档前将复检规则，存在阻断级开放缺陷时将拒绝归档。',
    '归档',
    { type: 'warning' },
  );
  await runArchive({
    caseRecordId: id,
    qualityGradeCode: qualityGradeCode.value || undefined,
  });
}

function openVolume() {
  const id = activeCaseRecordId.value;
  if (!id) {
    return;
  }
  router.push({ name: 'MrmsCaseRecordVolume', params: { caseRecordId: id } });
}

function openHomepage() {
  const id = activeCaseRecordId.value;
  if (!id) {
    return;
  }
  router.push({
    name: 'MrmsCaseRecordHomepageDetail',
    params: { caseRecordId: id },
  });
}

onMounted(async () => {
  await getList();
  const queryId = preserveApiIdForRequest(String(route.query.caseRecordId ?? ''));
  if (queryId) {
    const found = tableData.value.find((r) => preserveApiIdForRequest(r.caseRecordId) === queryId);
    if (found) {
      openWorkbench(found);
    } else {
      activeRow.value = { caseRecordId: queryId, statusCode: 'DRAFT' };
      drawerVisible.value = true;
      loadDetail();
    }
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
              placeholder="姓名/病案号/住院号"
              @keyup.enter="handleSearch"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="状态">
            <ElSelect
              v-model="queryParams.statusCode"
              clearable
              placeholder="全部"
              @change="handleSearch"
            >
              <ElOption
                v-for="opt in statusFilterOptions"
                :key="String(opt.value)"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="出院日期" wide>
            <ElDatePicker
              v-model="queryParams.dischargeRange"
              type="daterange"
              value-format="YYYY-MM-DD"
              range-separator="至"
              start-placeholder="开始"
              end-placeholder="结束"
              clearable
              @change="handleSearch"
            />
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
        row-key="caseRecordId"
        :header-cell-style="L2_TABLE_HEADER"
        :cell-style="L2_TABLE_CELL"
      >
        <ElTableColumn type="index" label="序号" width="56" align="center" :index="rowIndexMethod" />
        <ElTableColumn
          prop="medcasno"
          label="病案号"
          width="120"
          align="center"
          header-align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">{{ cellText(row.medcasno) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="psnName" label="姓名" width="90" align="center" header-align="center">
          <template #default="{ row }">{{ cellText(row.psnName) }}</template>
        </ElTableColumn>
        <ElTableColumn
          prop="iptNo"
          label="住院号"
          width="120"
          align="center"
          header-align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">{{ cellText(row.iptNo) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="statusCode" label="状态" width="100" align="center" header-align="center">
          <template #default="{ row }">
            <ElTag :type="CASE_RECORD_STATUS_TAG[row.statusCode ?? ''] ?? 'info'" effect="plain">
              {{ statusText(row) }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="dscgTime" label="出院时间" width="168" align="center" header-align="center">
          <template #default="{ row }">{{ fmtTime(row.dscgTime) || '--' }}</template>
        </ElTableColumn>
        <ElTableColumn
          prop="mainDiagName"
          label="主诊断"
          min-width="160"
          align="center"
          header-align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">{{ cellText(row.mainDiagName) }}</template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="100" align="center" header-align="center" fixed="right">
          <template #default="{ row }">
            <ElButton link type="primary" @click="openWorkbench(row)">质控</ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <ElDrawer v-model="drawerVisible" title="病案质控" size="720px" destroy-on-close>
      <template v-if="activeRow">
        <ElDescriptions :column="2" border class="mb-4">
          <ElDescriptionsItem label="病案号">{{ activeRow.medcasno }}</ElDescriptionsItem>
          <ElDescriptionsItem label="姓名">{{ activeRow.psnName }}</ElDescriptionsItem>
          <ElDescriptionsItem label="住院号">{{ activeRow.iptNo }}</ElDescriptionsItem>
          <ElDescriptionsItem label="状态">
            <ElTag :type="CASE_RECORD_STATUS_TAG[activeStatus] ?? 'info'" effect="plain">
              {{ CASE_RECORD_STATUS_LABEL[activeStatus] || activeStatus }}
            </ElTag>
          </ElDescriptionsItem>
          <ElDescriptionsItem v-if="lastRunSummary.openBlockCount !== undefined" label="开放阻断">
            {{ lastRunSummary.openBlockCount ?? 0 }}
          </ElDescriptionsItem>
          <ElDescriptionsItem v-if="lastRunSummary.openWarnCount !== undefined" label="开放警告">
            {{ lastRunSummary.openWarnCount ?? 0 }}
          </ElDescriptionsItem>
        </ElDescriptions>

        <div class="mb-3 flex flex-wrap gap-2">
          <ElButton v-if="canStartQc" type="primary" :loading="startingQc" @click="onStartQc">
            开始质控
          </ElButton>
          <ElButton v-if="canRerunOrArchive" :loading="rerunningQc" @click="onRerunQc">
            重新质控
          </ElButton>
          <ElButton v-if="canRerunOrArchive" type="success" @click="openArchiveDialog">
            归档
          </ElButton>
          <ElButton v-if="canRerunOrArchive" @click="openManualDefect">登记缺陷</ElButton>
          <ElButton v-if="canOpenVolume" @click="openVolume">卷宗预览</ElButton>
          <ElButton link type="primary" @click="openHomepage">病案首页</ElButton>
        </div>

        <div class="mb-2 font-medium">质控缺陷</div>
        <ElTable
          v-loading="defectsLoading || closingDefect"
          :data="defects"
          border
          stripe
          row-key="defectId"
          max-height="280"
          :header-cell-style="L2_TABLE_HEADER"
          :cell-style="L2_TABLE_CELL"
        >
          <ElTableColumn prop="severityCode" label="级别" width="80" align="center" header-align="center">
            <template #default="{ row }">
              <ElTag :type="QC_DEFECT_SEVERITY_TAG[row.severityCode ?? ''] ?? 'info'" effect="plain">
                {{ QC_DEFECT_SEVERITY_LABEL[row.severityCode ?? ''] || row.severityCode || '--' }}
              </ElTag>
            </template>
          </ElTableColumn>
          <ElTableColumn prop="statusCode" label="状态" width="90" align="center" header-align="center">
            <template #default="{ row }">
              <ElTag :type="QC_DEFECT_STATUS_TAG[row.statusCode ?? ''] ?? 'info'" effect="plain">
                {{ QC_DEFECT_STATUS_LABEL[row.statusCode ?? ''] || row.statusCode || '--' }}
              </ElTag>
            </template>
          </ElTableColumn>
          <ElTableColumn
            prop="ruleCode"
            label="规则"
            width="140"
            align="center"
            header-align="center"
            show-overflow-tooltip
          >
            <template #default="{ row }">{{ cellText(row.ruleCode) }}</template>
          </ElTableColumn>
          <ElTableColumn
            prop="defectMessage"
            label="描述"
            min-width="200"
            align="center"
            header-align="center"
            show-overflow-tooltip
          >
            <template #default="{ row }">{{ cellText(row.defectMessage) }}</template>
          </ElTableColumn>
          <ElTableColumn label="操作" width="90" align="center" header-align="center">
            <template #default="{ row }">
              <ElButton
                v-if="row.statusCode === 'open' || row.statusCode === 'rectified'"
                link
                type="primary"
                @click="onCloseDefect(row)"
              >
                关闭
              </ElButton>
            </template>
          </ElTableColumn>
        </ElTable>

        <div class="mb-2 mt-4 font-medium">质控批次</div>
        <ElTable v-loading="runsLoading" :data="qcRuns" border>
          <ElTableColumn prop="finishedAt" label="执行时间" width="168">
            <template #default="{ row }">{{ fmtTime(row.finishedAt) }}</template>
          </ElTableColumn>
          <ElTableColumn prop="triggerCode" label="触发" width="100" />
          <ElTableColumn prop="passed" label="通过" width="70">
            <template #default="{ row }">
              <ElTag :type="row.passed ? 'success' : 'danger'" effect="plain">
                {{ row.passed ? '是' : '否' }}
              </ElTag>
            </template>
          </ElTableColumn>
          <ElTableColumn prop="defectOpenCount" label="阻断" width="70" />
          <ElTableColumn prop="defectWarnCount" label="警告" width="70" />
        </ElTable>
      </template>
    </ElDrawer>

    <AppDialog v-model="manualDefectVisible" title="登记手工缺陷" width="480px">
      <ElForm label-width="88px">
        <ElFormItem label="严重级别">
          <ElSelect v-model="manualSeverity" style="width: 100%">
            <ElOption
              v-for="opt in QC_DEFECT_SEVERITY_OPTIONS"
              :key="String(opt.value)"
              :label="opt.label"
              :value="opt.value"
            />
          </ElSelect>
        </ElFormItem>
        <ElFormItem label="缺陷描述">
          <ElInput
            v-model="manualMessage"
            type="textarea"
            :rows="4"
            maxlength="500"
            show-word-limit
          />
        </ElFormItem>
      </ElForm>
      <template #footer>
        <ElButton @click="manualDefectVisible = false">取消</ElButton>
        <ElButton type="primary" :loading="addingManual" @click="confirmManualDefect"
          >确定</ElButton
        >
      </template>
    </AppDialog>

    <AppDialog v-model="archiveVisible" title="病案归档" width="400px">
      <ElForm label-width="88px">
        <ElFormItem label="质量等级">
          <ElSelect v-model="qualityGradeCode" clearable placeholder="可选" style="width: 100%">
            <ElOption
              v-for="opt in QUALITY_GRADE_OPTIONS"
              :key="String(opt.value)"
              :label="opt.label"
              :value="opt.value"
            />
          </ElSelect>
        </ElFormItem>
      </ElForm>
      <template #footer>
        <ElButton @click="archiveVisible = false">取消</ElButton>
        <ElButton type="primary" :loading="archiving" @click="confirmArchive">确认归档</ElButton>
      </template>
    </AppDialog>
  </Page>
</template>
