<script setup lang="ts">
/**
 * 电子发票冲红列表（L2）：L2ListShell + L2QueryBar。
 */
import type { BossDocumentDetailDto, BossDocumentListItemDto } from '#/api/einvoice-boss/document';
import type { PageWriteOffDocumentsRequest, WriteOffScope } from '#/api/einvoice-boss/writeoff';

import { computed, onMounted, reactive, ref } from 'vue';

import { Page } from '@zxplat/common-ui';
import { useAccess } from '@zxplat/access';

import {
  ElAlert,
  ElButton,
  ElDatePicker,
  ElDescriptions,
  ElDescriptionsItem,
  ElDrawer,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElRadioButton,
  ElRadioGroup,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import {
  getWriteOffDetailApi,
  manualWriteOffAndReissueApi,
  manualWriteOffApi,
  pageWriteOffDocumentsApi,
} from '#/api/einvoice-boss/writeoff';
import { useRequest } from '#/hooks/use-request';
import { formatMoneyDisplay } from '#/utils/format/money-scale';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

defineOptions({
  name: 'EinvoiceWriteOff',
});

const { hasAccessByCodes } = useAccess();
const canOperate = computed(() => hasAccessByCodes(['einvoice-boss.writeoff.operate']));

const scope = ref<WriteOffScope>('CANDIDATE');
const tableData = ref<BossDocumentListItemDto[]>([]);
const total = ref(0);
const keywordTruncated = ref(false);

const queryParams = reactive<
  PageWriteOffDocumentsRequest & {
    dateRange?: string[];
    keyword?: string;
    billNo?: string;
    issueKind?: string;
  }
>({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  billNo: '',
  issueKind: '',
  dateRange: undefined,
});

const drawerOpen = ref(false);
const drawerDetail = ref<BossDocumentDetailDto | null>(null);
const writeOffReason = ref('手动冲红');

const { run: runList, loading: listLoading } = useRequest(pageWriteOffDocumentsApi, {
  manual: true,
});
const { run: runDetail, loading: detailLoading } = useRequest(getWriteOffDetailApi, {
  manual: true,
});
const { run: runWriteOff, loading: writeOffLoading } = useRequest(manualWriteOffApi, {
  manual: true,
});
const { run: runWriteOffAndReissue, loading: reissueLoading } = useRequest(
  manualWriteOffAndReissueApi,
  {
    manual: true,
  },
);

const listOperating = computed(
  () => listLoading.value || writeOffLoading.value || reissueLoading.value,
);

const isHistoryScope = computed(() => scope.value === 'HISTORY');

/** 空单元格统一 -- */
function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

/** 发票状态文案 */
function invoiceStatusLabel(status?: string) {
  switch (status) {
    case 'ISSUED':
      return '已开具';
    case 'CANCELLED':
      return '已作废';
    default:
      return '草稿';
  }
}

/** 发票状态标签类型 */
function invoiceStatusType(status?: string) {
  switch (status) {
    case 'ISSUED':
      return 'success';
    case 'CANCELLED':
      return 'info';
    default:
      return 'warning';
  }
}

/** 冲红状态文案 */
function writeOffStatusLabel(row: BossDocumentListItemDto) {
  return row.writeOffStatusLabel || (row.writeOffStatus ? row.writeOffStatus : '--');
}

/** 冲红状态标签类型 */
function writeOffStatusType(row: { writeOffStatus?: string }) {
  switch (row.writeOffStatus) {
    case 'SUCCESS':
      return 'success';
    case 'FAILED':
      return 'danger';
    case 'SKIPPED':
      return 'info';
    case 'PROCESSING':
      return 'warning';
    default:
      return 'info';
  }
}

/** 格式化列表时间 */
function formatDateTime(value?: string) {
  if (!value) {
    return '--';
  }
  return value.replace('T', ' ').slice(0, 16);
}

/** 是否可手动冲红 */
function canManualWriteOff(row: BossDocumentListItemDto) {
  if (!canOperate.value || !row.documentId) {
    return false;
  }
  if (row.writeOffStatus === 'SUCCESS') {
    return false;
  }
  return row.invoiceStatus === 'ISSUED' || row.writeOffStatus === 'FAILED';
}

/** 分页拉列表 */
async function getList() {
  const result = await runList({
    keyword: queryParams.keyword?.trim() || undefined,
    billNo: queryParams.billNo?.trim() || undefined,
    issueKind: queryParams.issueKind || undefined,
    dateFrom: queryParams.dateRange?.[0],
    dateTo: queryParams.dateRange?.[1],
    scope: scope.value,
    pageNo: queryParams.pageNo,
    pageSize: queryParams.pageSize,
  });
  tableData.value = result?.rows ?? [];
  total.value = Number(result?.total ?? 0);
  keywordTruncated.value = Boolean(result?.keywordTruncated);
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

/** 下拉/日期变更即搜 */
function handleFilterChange() {
  handleSearch();
}

/** 重置筛选 */
function handleReset() {
  queryParams.keyword = '';
  queryParams.billNo = '';
  queryParams.issueKind = '';
  queryParams.dateRange = undefined;
  queryParams.pageNo = 1;
  void getList();
}

/** 底栏分页 */
function handlePagination(pagination: { page: number; limit: number }) {
  queryParams.pageNo = pagination.page;
  queryParams.pageSize = pagination.limit;
  void getList();
}

/** 切换待冲红/历史 */
async function handleScopeChange() {
  queryParams.pageNo = 1;
  await getList();
}

/** 打开详情抽屉 */
async function openDetail(row: BossDocumentListItemDto) {
  if (!row.documentId) {
    return;
  }
  drawerOpen.value = true;
  const data = await runDetail(row.documentId);
  drawerDetail.value = data ?? null;
}

/** 仅冲红 */
async function handleWriteOff(row: BossDocumentListItemDto) {
  await confirmWriteOff(row, false);
}

/** 冲销重开 */
async function handleWriteOffAndReissue(row: BossDocumentListItemDto) {
  await confirmWriteOff(row, true);
}

/** 冲红确认与提交 */
async function confirmWriteOff(row: BossDocumentListItemDto, reissue: boolean) {
  if (!row.documentId) {
    return;
  }
  writeOffReason.value = reissue ? '明细纠错，冲销重开' : '手动冲红';
  try {
    const { value } = await ElMessageBox.prompt(
      reissue ? '将冲红后按最新明细重开蓝票，请输入原因' : '请输入冲红原因',
      reissue ? '确认冲销重开' : '确认手动冲红',
      {
        confirmButtonText: reissue ? '冲销重开' : '冲红',
        cancelButtonText: '取消',
        inputValue: writeOffReason.value,
        inputPlaceholder: '冲红原因',
        type: 'warning',
        beforeClose: (action, instance, done) => {
          if (action === 'confirm' && !instance.inputValue?.trim()) {
            ElMessage.warning('请填写冲红原因');
            return;
          }
          done();
        },
      },
    );
    const reason = (value || '').trim() || writeOffReason.value;
    const result = reissue
      ? await runWriteOffAndReissue({ documentId: row.documentId, reason })
      : await runWriteOff({ documentId: row.documentId, reason });
    if (result?.success) {
      ElMessage.success(
        reissue
          ? result.message || '冲销重开已提交'
          : result.writeOffBillNo
            ? `冲红成功，红票号 ${result.writeOffBillNo}`
            : result.message || '冲红成功',
      );
      await getList();
    } else {
      ElMessage.error(result?.message || (reissue ? '冲销重开失败' : '冲红失败'));
    }
  } catch {
    // 用户取消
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
    <div class="mb-2 flex shrink-0 flex-wrap items-center gap-3">
      <ElRadioGroup v-model="scope" @change="handleScopeChange">
        <ElRadioButton value="CANDIDATE">待冲红</ElRadioButton>
        <ElRadioButton value="HISTORY">冲红记录</ElRadioButton>
      </ElRadioGroup>
      <span class="text-sm text-[var(--el-text-color-secondary)]">
        {{
          scope === 'CANDIDATE'
            ? '已开具蓝票且尚未冲红成功的票据；冲红失败可重试'
            : '已作废/已冲红票据，可查看红票信息'
        }}
      </span>
    </div>

    <ElAlert
      v-if="keywordTruncated"
      class="mb-2 shrink-0"
      title="扫描命中上限，列表可能不完整，请缩小筛选范围"
      type="warning"
      show-icon
      :closable="false"
    />

    <L2ListShell
      class="min-h-0 flex-1"
      :total="total"
      :page-no="queryParams.pageNo"
      :page-size="queryParams.pageSize"
      :page-sizes="[10, 20, 50]"
      @pagination="handlePagination"
    >
      <template #query>
        <L2QueryBar :searching="listOperating" @search="handleSearch" @reset="handleReset">
          <L2QueryField label="日期" wide>
            <ElDatePicker
              v-model="queryParams.dateRange"
              clearable
              end-placeholder="结束日期"
              range-separator="至"
              start-placeholder="开始日期"
              type="daterange"
              value-format="YYYY-MM-DD"
              @change="handleFilterChange"
            />
          </L2QueryField>
          <L2QueryField label="患者">
            <ElInput
              v-model="queryParams.keyword"
              clearable
              placeholder="姓名或就诊号"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="票号">
            <ElInput
              v-model="queryParams.billNo"
              clearable
              placeholder="蓝票号/红票号"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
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
              <ElOption label="住院" value="IMP" />
            </ElSelect>
          </L2QueryField>
        </L2QueryBar>
      </template>

      <ElTable
        v-loading="listOperating"
        class="h-full"
        height="100%"
        :data="tableData"
        border
        stripe
        row-key="documentId"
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
        <ElTableColumn prop="issueKindLabel" label="业务线" width="80" align="center">
          <template #default="{ row }">
            {{ cellText(row.issueKindLabel) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="paymentAmt" label="支付金额" width="100" align="right" header-align="right">
          <template #default="{ row }">
            {{ row.paymentAmt != null ? formatMoneyDisplay(row.paymentAmt) : '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="bossBillNo"
          label="蓝票号"
          min-width="120"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.bossBillNo) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="invoiceStatus" label="发票状态" width="100" align="center">
          <template #default="{ row }">
            <ElTag :type="invoiceStatusType(row.invoiceStatus)" effect="plain">
              {{ invoiceStatusLabel(row.invoiceStatus) }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="writeOffStatus" label="冲红状态" width="110" align="center">
          <template #default="{ row }">
            <ElTag
              v-if="row.writeOffStatus || row.invoiceStatus === 'CANCELLED'"
              :type="writeOffStatusType(row)"
              effect="plain"
            >
              {{ writeOffStatusLabel(row) }}
            </ElTag>
            <span v-else class="text-[var(--el-text-color-placeholder)]">--</span>
          </template>
        </ElTableColumn>
        <template v-if="isHistoryScope">
          <ElTableColumn
            prop="writeOffBillNo"
            label="红票号"
            min-width="120"
            align="center"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              {{ cellText(row.writeOffBillNo) }}
            </template>
          </ElTableColumn>
          <ElTableColumn prop="writeOffAt" label="冲红时间" min-width="150" align="center">
            <template #default="{ row }">
              {{ formatDateTime(row.writeOffAt) }}
            </template>
          </ElTableColumn>
        </template>
        <ElTableColumn v-else prop="issuedAt" label="开票时间" min-width="150" align="center">
          <template #default="{ row }">
            {{ formatDateTime(row.issuedAt) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="220" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton v-if="canManualWriteOff(row)" link type="danger" @click="handleWriteOff(row)">
              冲红
            </ElButton>
            <ElButton
              v-if="canManualWriteOff(row)"
              link
              type="warning"
              @click="handleWriteOffAndReissue(row)"
            >
              冲销重开
            </ElButton>
            <ElButton link type="primary" @click="openDetail(row)">查看</ElButton>
          </template>
        </ElTableColumn>
        <template #empty>
          <div class="py-10 text-center text-sm text-[var(--el-text-color-secondary)]">
            <p v-if="scope === 'CANDIDATE'">暂无待冲红票据</p>
            <p v-else>暂无冲红记录</p>
          </div>
        </template>
      </ElTable>
    </L2ListShell>

    <ElDrawer v-model="drawerOpen" title="冲红详情" size="480px">
      <div v-loading="detailLoading">
        <template v-if="drawerDetail">
          <ElDescriptions :column="1" border class="mb-4">
            <ElDescriptionsItem label="患者">{{
              drawerDetail.patientName || '--'
            }}</ElDescriptionsItem>
            <ElDescriptionsItem label="就诊号">
              {{ drawerDetail.encounterBusNo || '--' }}
            </ElDescriptionsItem>
            <ElDescriptionsItem label="busNo">{{ drawerDetail.busNo || '--' }}</ElDescriptionsItem>
            <ElDescriptionsItem label="蓝票号">
              {{ drawerDetail.bossBillNo || '--' }}
            </ElDescriptionsItem>
            <ElDescriptionsItem label="蓝票批次">
              {{ drawerDetail.bossBatchCode || '--' }}
            </ElDescriptionsItem>
            <ElDescriptionsItem label="开具时间">
              {{ formatDateTime(drawerDetail.issuedAt) }}
            </ElDescriptionsItem>
            <ElDescriptionsItem label="冲红状态">
              <ElTag :type="writeOffStatusType(drawerDetail)" effect="plain">
                {{ drawerDetail.writeOffStatusLabel || drawerDetail.writeOffStatus || '待确认' }}
              </ElTag>
            </ElDescriptionsItem>
            <ElDescriptionsItem label="红票号">
              {{ drawerDetail.writeOffBillNo || '--' }}
            </ElDescriptionsItem>
            <ElDescriptionsItem label="红票批次">
              {{ drawerDetail.writeOffBatchCode || '--' }}
            </ElDescriptionsItem>
            <ElDescriptionsItem label="冲红时间">
              {{ formatDateTime(drawerDetail.writeOffAt) }}
            </ElDescriptionsItem>
          </ElDescriptions>

          <div
            v-if="drawerDetail.writeOffMessage"
            class="mb-4 text-sm text-[var(--el-color-danger)]"
          >
            冲红说明：{{ drawerDetail.writeOffMessage }}
          </div>

          <div v-if="drawerDetail.pictureUrl || drawerDetail.pictureNetUrl" class="mb-4 text-sm">
            <div class="mb-2 font-medium">票面链接</div>
            <div v-if="drawerDetail.pictureUrl">
              内网：
              <a :href="drawerDetail.pictureUrl" target="_blank" rel="noopener">打开</a>
            </div>
            <div v-if="drawerDetail.pictureNetUrl">
              外网：
              <a :href="drawerDetail.pictureNetUrl" target="_blank" rel="noopener">打开</a>
            </div>
          </div>

          <div
            v-if="
              canOperate &&
              drawerDetail.documentId &&
              drawerDetail.writeOffStatus !== 'SUCCESS' &&
              (drawerDetail.invoiceStatus === 'ISSUED' || drawerDetail.writeOffStatus === 'FAILED')
            "
            class="mt-4"
          >
            <ElInput
              v-model="writeOffReason"
              type="textarea"
              :rows="2"
              placeholder="冲红原因"
              class="mb-2"
            />
            <ElButton
              type="danger"
              :loading="writeOffLoading"
              @click="
                handleWriteOff({
                  documentId: drawerDetail.documentId,
                  invoiceStatus: drawerDetail.invoiceStatus,
                  writeOffStatus: drawerDetail.writeOffStatus,
                })
              "
            >
              重新冲红
            </ElButton>
          </div>
        </template>
      </div>
    </ElDrawer>
  </Page>
</template>
