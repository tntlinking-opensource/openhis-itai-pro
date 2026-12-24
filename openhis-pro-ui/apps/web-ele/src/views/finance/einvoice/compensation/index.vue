<script setup lang="ts">
/**
 * 开票补偿列表（L2）：L2ListShell + L2QueryBar。
 */
import type {
  BossCompensationRowDto,
  BossPendingCompensationStatsDto,
  CompensationExceptionType,
  EinvoiceConfirmAction,
} from '#/api/einvoice-boss/compensation';

import { computed, onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';

import { Page } from '@zxplat/common-ui';
import { useAccess } from '@zxplat/access';

import {
  ElAlert,
  ElButton,
  ElDropdown,
  ElDropdownItem,
  ElDropdownMenu,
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
  batchCompensateRequeueApi,
  batchIssueNowApi,
  compensateRequeueApi,
  issueNowApi,
  listPendingCompensationApi,
  recoverByBusNoApi,
} from '#/api/einvoice-boss/compensation';
import EinvoiceConfirmDialog from '#/components/einvoice/EinvoiceConfirmDialog.vue';
import { refreshEinvoiceCompensationMenuBadge } from '#/composables/use-einvoice-compensation-badge';
import { useRequest } from '#/hooks/use-request';
import { formatMoneyDisplay } from '#/utils/format/money-scale';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

defineOptions({
  name: 'EinvoiceCompensation',
});

const { hasAccessByCodes } = useAccess();
const router = useRouter();
const canOperate = computed(() => hasAccessByCodes(['einvoice-boss.compensation.operate']));
const canAdjust = computed(() => hasAccessByCodes(['einvoice-boss.document.adjust']));

const tableData = ref<BossCompensationRowDto[]>([]);
const stats = ref<BossPendingCompensationStatsDto>({});
const total = ref(0);

const queryParams = reactive<{
  keyword?: string;
  exceptionType?: CompensationExceptionType | '';
  issueKind?: string;
  pageNo: number;
  pageSize: number;
}>({
  keyword: '',
  exceptionType: '',
  issueKind: '',
  pageNo: 1,
  pageSize: 20,
});

const confirmOpen = ref(false);
const confirmAction = ref<EinvoiceConfirmAction | null>(null);
const activeRow = ref<BossCompensationRowDto | null>(null);
const selectedRows = ref<BossCompensationRowDto[]>([]);

const { run: runList, loading: listLoading } = useRequest(listPendingCompensationApi, {
  manual: true,
});
const { run: runRequeue, loading: requeueLoading } = useRequest(compensateRequeueApi, {
  manual: true,
});
const { run: runIssueNow, loading: issueNowLoading } = useRequest(issueNowApi, { manual: true });
const { run: runRecover, loading: recoverLoading } = useRequest(recoverByBusNoApi, {
  manual: true,
});
const { run: runBatchRequeue, loading: batchRequeueLoading } = useRequest(
  batchCompensateRequeueApi,
  {
    manual: true,
  },
);
const { run: runBatchIssue, loading: batchIssueLoading } = useRequest(batchIssueNowApi, {
  manual: true,
});

const operating = computed(
  () =>
    listLoading.value ||
    requeueLoading.value ||
    issueNowLoading.value ||
    recoverLoading.value ||
    batchRequeueLoading.value ||
    batchIssueLoading.value,
);

const selectedCount = computed(() => selectedRows.value.length);
const batchRequeueCount = computed(
  () => selectedRows.value.filter((row) => row.canRequeue && row.invoiceId).length,
);
const batchIssueCount = computed(
  () => selectedRows.value.filter((row) => row.canIssueNow && row.invoiceId).length,
);

const scanTruncated = computed(() => Boolean(stats.value.scanTruncated));

const statsSummary = computed(() => {
  const s = stats.value;
  return [
    { label: '待处理', value: s.pendingCount ?? 0 },
    { label: '事件丢失', value: s.lostCount ?? 0 },
    { label: '金额待调整', value: s.amountCount ?? 0 },
    { label: '开票失败', value: s.failedCount ?? 0 },
    { label: '超时待查', value: s.staleCount ?? 0 },
  ];
});

/** 空单元格统一 -- */
function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

/** 异常类型标签 */
function exceptionTagType(type?: CompensationExceptionType) {
  switch (type) {
    case 'LOST':
      return 'danger';
    case 'AMOUNT':
      return 'warning';
    case 'FAILED':
      return 'danger';
    case 'STALE':
      return 'info';
    default:
      return 'info';
  }
}

/** 行是否可勾选 */
function rowSelectable(row: BossCompensationRowDto) {
  return !!(row.canRequeue || row.canIssueNow);
}

/** 分页拉列表 */
async function getList() {
  const result = await runList({
    keyword: queryParams.keyword?.trim() || undefined,
    exceptionType: queryParams.exceptionType || undefined,
    issueKind: queryParams.issueKind || undefined,
    pageNo: queryParams.pageNo,
    pageSize: queryParams.pageSize,
  });
  tableData.value = result?.rows ?? [];
  stats.value = result?.stats ?? {};
  total.value = Number(result?.total ?? 0);
  await refreshEinvoiceCompensationMenuBadge(stats.value.pendingCount);
}

/** 查询回到第一页 */
function handleSearch() {
  queryParams.pageNo = 1;
  void getList();
}

/** Input 回车搜索 */
function handleKeywordEnter() {
  handleSearch();
}

/** 下拉变更即搜 */
function handleFilterChange() {
  handleSearch();
}

/** 重置筛选 */
function handleReset() {
  queryParams.keyword = '';
  queryParams.exceptionType = '';
  queryParams.issueKind = '';
  queryParams.pageNo = 1;
  void getList();
}

/** 底栏分页 */
function handlePagination(pagination: { page: number; limit: number }) {
  queryParams.pageNo = pagination.page;
  queryParams.pageSize = pagination.limit;
  void getList();
}

/** 表格多选 */
function handleSelectionChange(rows: BossCompensationRowDto[]) {
  selectedRows.value = rows;
}

/** 批量重新入队 */
async function handleBatchRequeue() {
  const invoiceIds = selectedRows.value
    .filter((row) => row.canRequeue && row.invoiceId)
    .map((row) => row.invoiceId!);
  if (invoiceIds.length === 0) {
    ElMessage.warning('请选择可重新入队的记录');
    return;
  }
  await ElMessageBox.confirm(
    `将对 ${invoiceIds.length} 笔待补偿票据重新入队，是否继续？`,
    '批量重新入队',
    { type: 'warning' },
  );
  const batchResult = await runBatchRequeue(invoiceIds);
  ElMessage.success(
    `成功 ${batchResult?.successCount ?? 0} 笔，失败 ${batchResult?.failCount ?? 0} 笔`,
  );
  selectedRows.value = [];
  await getList();
}

/** 批量立即开具 */
async function handleBatchIssue() {
  const invoiceIds = selectedRows.value
    .filter((row) => row.canIssueNow && row.invoiceId)
    .map((row) => row.invoiceId!);
  if (invoiceIds.length === 0) {
    ElMessage.warning('请选择可立即开具的记录');
    return;
  }
  await ElMessageBox.confirm(
    `将向博思平台批量发起 ${invoiceIds.length} 笔开具，请确认金额已核对。是否继续？`,
    '批量立即开具',
    { type: 'warning' },
  );
  const batchResult = await runBatchIssue(invoiceIds);
  ElMessage.success(
    `成功 ${batchResult?.successCount ?? 0} 笔，失败 ${batchResult?.failCount ?? 0} 笔`,
  );
  selectedRows.value = [];
  await getList();
}

/** 打开二次确认弹窗 */
function openConfirm(action: EinvoiceConfirmAction, row: BossCompensationRowDto) {
  activeRow.value = row;
  confirmAction.value = action;
  confirmOpen.value = true;
}

/** 跳转调额 */
function goAdjustAmount(row: BossCompensationRowDto) {
  if (!row.documentId) {
    ElMessage.warning('暂无电子发票单据，请先重新入队');
    return;
  }
  router.push(`/finance/einvoice/document/${row.documentId}/amount`);
}

/** 确认执行补偿操作 */
async function handleConfirm() {
  const row = activeRow.value;
  const action = confirmAction.value;
  if (!row?.invoiceId || !action) {
    confirmOpen.value = false;
    return;
  }
  try {
    if (action === 'requeue') {
      await runRequeue(row.invoiceId);
      ElMessage.success('操作已提交');
    } else if (action === 'issueNow') {
      await runIssueNow(row.invoiceId);
      ElMessage.success('操作已提交');
    } else if (action === 'recoverByBusNo') {
      const result = await runRecover(row.invoiceId);
      if (result?.billNo) {
        ElMessage.success(`已查回票面，票号 ${result.billNo}`);
      } else {
        ElMessage.success('查票完成，博思侧暂无开票记录');
      }
    }
    confirmOpen.value = false;
    await getList();
  } catch (error: unknown) {
    const message = (error as { message?: string })?.message;
    if (message) {
      ElMessage.error(message);
    }
  }
}

onMounted(() => {
  void getList();
});
</script>

<template>
  <Page
    auto-content-height
    content-class="relative flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0"
  >
    <ElAlert
      v-if="scanTruncated"
      class="mb-2 shrink-0"
      title="待补偿扫描命中上限，统计与列表可能不完整，请缩小筛选范围"
      type="warning"
      show-icon
      :closable="false"
    />
    <div class="mb-2 flex shrink-0 flex-wrap gap-4 text-sm text-[var(--el-text-color-regular)]">
      <span v-for="item in statsSummary" :key="item.label">
        {{ item.label }}
        <strong class="ml-1 text-[var(--el-text-color-primary)]">{{ item.value }}</strong>
      </span>
    </div>

    <L2ListShell
      class="min-h-0 flex-1"
      :total="total"
      :page-no="queryParams.pageNo"
      :page-size="queryParams.pageSize"
      :page-sizes="[10, 20, 50]"
      @pagination="handlePagination"
    >
      <template #query>
        <L2QueryBar :searching="operating" @search="handleSearch" @reset="handleReset">
          <L2QueryField label="患者/就诊号">
            <ElInput
              v-model="queryParams.keyword"
              clearable
              placeholder="姓名或就诊号"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="异常类型">
            <ElSelect
              v-model="queryParams.exceptionType"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption label="事件丢失" value="LOST" />
              <ElOption label="金额待调整" value="AMOUNT" />
              <ElOption label="开票失败" value="FAILED" />
              <ElOption label="超时待查" value="STALE" />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="业务线">
            <ElSelect
              v-model="queryParams.issueKind"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption label="挂号" value="REG" />
              <ElOption label="门诊" value="AMB" />
            </ElSelect>
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template v-if="canOperate" #toolbar>
        <span v-if="selectedCount > 0" class="mr-2 text-sm text-[var(--el-text-color-regular)]">
          已选 {{ selectedCount }} 笔
        </span>
        <ElButton
          :disabled="batchRequeueCount === 0"
          :loading="batchRequeueLoading"
          @click="handleBatchRequeue"
        >
          批量重新入队
        </ElButton>
        <ElButton
          type="primary"
          :disabled="batchIssueCount === 0"
          :loading="batchIssueLoading"
          @click="handleBatchIssue"
        >
          批量立即开具
        </ElButton>
      </template>

      <ElTable
        v-loading="operating"
        class="h-full"
        height="100%"
        :data="tableData"
        border
        stripe
        row-key="invoiceId"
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
        <ElTableColumn
          type="selection"
          width="48"
          fixed="left"
          align="center"
          :selectable="rowSelectable"
        />
        <ElTableColumn
          prop="patientName"
          label="患者"
          min-width="100"
          align="center"
          fixed="left"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.patientName) }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="encounterBusNo"
          label="就诊号"
          min-width="140"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.encounterBusNo) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="issueKindLabel" label="业务线" width="80" align="center">
          <template #default="{ row }">
            {{ cellText(row.issueKindLabel) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="totalAmt" label="开票金额" width="100" align="right" header-align="right">
          <template #default="{ row }">
            {{ row.totalAmt != null ? formatMoneyDisplay(row.totalAmt) : '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="busNo"
          label="busNo"
          min-width="160"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.busNo) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="exceptionTypeLabel" label="异常类型" width="110" align="center">
          <template #default="{ row }">
            <ElTag :type="exceptionTagType(row.exceptionType)" effect="plain">
              {{ cellText(row.exceptionTypeLabel || row.exceptionType) }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="waitingMinutes" label="等待时长" width="100" align="center">
          <template #default="{ row }"> {{ row.waitingMinutes ?? 0 }} 分钟 </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="120" align="center" fixed="right">
          <template #default="{ row }">
            <ElDropdown v-if="canOperate" trigger="click">
              <ElButton link type="primary">操作</ElButton>
              <template #dropdown>
                <ElDropdownMenu>
                  <ElDropdownItem v-if="row.canAdjustAmount && canAdjust" @click="goAdjustAmount(row)">
                    调整金额
                  </ElDropdownItem>
                  <ElDropdownItem v-if="row.canRequeue" @click="openConfirm('requeue', row)">
                    重新入队
                  </ElDropdownItem>
                  <ElDropdownItem v-if="row.canIssueNow" @click="openConfirm('issueNow', row)">
                    立即开具
                  </ElDropdownItem>
                  <ElDropdownItem
                    v-if="row.canRecoverByBusNo"
                    @click="openConfirm('recoverByBusNo', row)"
                  >
                    流水号查票
                  </ElDropdownItem>
                </ElDropdownMenu>
              </template>
            </ElDropdown>
            <span v-else class="text-[var(--el-text-color-placeholder)]">无权限</span>
          </template>
        </ElTableColumn>
        <template #empty>
          <div class="py-10 text-center text-sm text-[var(--el-text-color-secondary)]">
            <p>暂无待补偿开票记录</p>
            <p class="mt-1">后台开票正常时，患者可在收费窗扫码取票。</p>
          </div>
        </template>
      </ElTable>
    </L2ListShell>

    <EinvoiceConfirmDialog
      v-model:open="confirmOpen"
      :action="confirmAction"
      :bus-no="activeRow?.busNo"
      @confirm="handleConfirm"
    />
  </Page>
</template>
