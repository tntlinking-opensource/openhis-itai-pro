<script setup lang="ts">
/**
 * 电子发票列表（L2）：L2ListShell + L2QueryBar。
 */
import type {
  BossDocumentDetailDto,
  BossDocumentListItemDto,
  PageDocumentsRequest,
} from '#/api/einvoice-boss/document';

import { computed, onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';

import { Page } from '@zxplat/common-ui';
import { useAccess } from '@zxplat/access';

import {
  ElAlert,
  ElButton,
  ElDatePicker,
  ElDescriptions,
  ElDescriptionsItem,
  ElDrawer,
  ElImage,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
  ElTimeline,
  ElTimelineItem,
  ElInput,
} from 'element-plus';

import {
  getDocumentByIdApi,
  getAccountStatusApi,
  pageDocumentsApi,
} from '#/api/einvoice-boss/document';
import { manualWriteOffAndReissueApi } from '#/api/einvoice-boss/writeoff';
import { useRequest } from '#/hooks/use-request';
import { formatMoneyDisplay } from '#/utils/format/money-scale';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

defineOptions({
  name: 'EinvoiceList',
});

const router = useRouter();
const { hasAccessByCodes } = useAccess();
const canAdjust = computed(() => hasAccessByCodes(['einvoice-boss.document.adjust']));
const canAccount = computed(() => hasAccessByCodes(['einvoice-boss.account.view']));
const canWriteOff = computed(() => hasAccessByCodes(['einvoice-boss.writeoff.operate']));

const tableData = ref<BossDocumentListItemDto[]>([]);
const total = ref(0);
const keywordTruncated = ref(false);
const drawerOpen = ref(false);
const drawerDetail = ref<BossDocumentDetailDto | null>(null);
const accountStatus = ref<Awaited<ReturnType<typeof getAccountStatusApi>> | null>(null);

const queryParams = reactive<
  PageDocumentsRequest & {
    dateRange?: string[];
    keyword?: string;
    billNo?: string;
    invoiceStatus?: string;
    issueKind?: string;
  }
>({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  billNo: '',
  invoiceStatus: '',
  issueKind: '',
  dateRange: undefined,
});

const { run: runList, loading: listLoading } = useRequest(pageDocumentsApi, { manual: true });
const { run: runDetail, loading: detailLoading } = useRequest(getDocumentByIdApi, { manual: true });
const { run: runAccountStatus, loading: accountLoading } = useRequest(getAccountStatusApi, {
  manual: true,
});
const { run: runWriteOffAndReissue, loading: reissueLoading } = useRequest(
  manualWriteOffAndReissueApi,
  { manual: true },
);

const listOperating = computed(() => listLoading.value || reissueLoading.value);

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

/** 冲红状态文案 */
function writeOffStatusLabel(row: BossDocumentListItemDto) {
  if (row.invoiceStatus !== 'CANCELLED') {
    return '--';
  }
  return row.writeOffStatusLabel || '待确认';
}

/** 冲红状态标签类型 */
function writeOffStatusType(row: { invoiceStatus?: string; writeOffStatus?: string }) {
  switch (row.writeOffStatus) {
    case 'SUCCESS':
      return 'success';
    case 'FAILED':
      return 'danger';
    case 'SKIPPED':
      return 'info';
    default:
      return row.invoiceStatus === 'CANCELLED' ? 'warning' : 'info';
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

/** 分页拉列表 */
async function getList() {
  const result = await runList({
    keyword: queryParams.keyword?.trim() || undefined,
    billNo: queryParams.billNo?.trim() || undefined,
    invoiceStatus: queryParams.invoiceStatus || undefined,
    issueKind: queryParams.issueKind || undefined,
    dateFrom: queryParams.dateRange?.[0],
    dateTo: queryParams.dateRange?.[1],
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
  queryParams.invoiceStatus = '';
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

/** 新窗口打开内网票面 */
async function openIntranetDetail(row: BossDocumentListItemDto) {
  if (!row.documentId) {
    return;
  }
  const data = await runDetail(row.documentId);
  const url = data?.pictureUrl?.trim();
  if (!url) {
    ElMessage.warning(
      data?.invoiceStatus === 'ISSUED' ? '暂无内网票面链接，请稍后在补偿页查票' : '票据尚未开具',
    );
    return;
  }
  window.open(url, '_blank', 'noopener,noreferrer');
}

/** 打开二维码/冲红详情抽屉 */
async function openQrDrawer(row: BossDocumentListItemDto) {
  if (!row.documentId) {
    return;
  }
  drawerOpen.value = true;
  accountStatus.value = null;
  const data = await runDetail(row.documentId);
  drawerDetail.value = data ?? null;
}

/** 查询入账状态 */
async function queryAccountStatus() {
  if (!drawerDetail.value?.documentId) {
    return;
  }
  accountStatus.value = await runAccountStatus(drawerDetail.value.documentId);
}

/** 跳转调额页 */
function goAdjust(row: BossDocumentListItemDto) {
  if (!row.documentId) {
    return;
  }
  router.push(`/finance/einvoice/document/${row.documentId}/amount`);
}

/** 冲销重开 */
async function handleWriteOffAndReissue(row: BossDocumentListItemDto) {
  if (!row.documentId) {
    return;
  }
  try {
    const { value } = await ElMessageBox.prompt(
      '将冲红后按最新明细重开蓝票（补齐药品单位、甲乙丙类），请输入原因',
      '确认冲销重开',
      {
        confirmButtonText: '冲销重开',
        cancelButtonText: '取消',
        inputValue: '明细纠错，冲销重开',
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
    const reason = (value || '').trim() || '明细纠错，冲销重开';
    const result = await runWriteOffAndReissue({ documentId: row.documentId, reason });
    if (result?.success) {
      ElMessage.success(result.message || '冲销重开已提交');
      await getList();
    } else {
      ElMessage.error(result?.message || '冲销重开失败');
    }
  } catch {
    // 用户取消
  }
}

const qrSrc = computed(() => {
  const code = drawerDetail.value?.billQrCode?.trim();
  if (!code) {
    return '';
  }
  if (code.startsWith('data:') || code.startsWith('http')) {
    return code;
  }
  return `data:image/png;base64,${code}`;
});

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
      v-if="keywordTruncated"
      class="mb-2 shrink-0"
      title="关键词匹配结果过多，仅展示部分记录，请缩小筛选范围"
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
              placeholder="billNo"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="状态">
            <ElSelect
              v-model="queryParams.invoiceStatus"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption label="草稿" value="DRAFT" />
              <ElOption label="已开具" value="ISSUED" />
              <ElOption label="已作废" value="CANCELLED" />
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
              <ElOption label="住院" value="IMP" />
              <ElOption label="通用票" value="COM" />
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
          label="票号"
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
              v-if="row.invoiceStatus === 'CANCELLED'"
              :type="writeOffStatusType(row)"
              effect="plain"
            >
              {{ writeOffStatusLabel(row) }}
            </ElTag>
            <span v-else class="text-[var(--el-text-color-placeholder)]">--</span>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="issuedAt" label="开票时间" min-width="150" align="center">
          <template #default="{ row }">
            {{ formatDateTime(row.issuedAt) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="280" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton
              v-if="row.invoiceStatus === 'ISSUED'"
              link
              type="primary"
              @click="openIntranetDetail(row)"
            >
              详情
            </ElButton>
            <ElButton
              v-if="row.invoiceStatus === 'ISSUED'"
              link
              type="primary"
              @click="openQrDrawer(row)"
            >
              QR
            </ElButton>
            <ElButton
              v-if="canWriteOff && row.invoiceStatus === 'ISSUED'"
              link
              type="warning"
              @click="handleWriteOffAndReissue(row)"
            >
              冲销重开
            </ElButton>
            <ElButton
              v-if="row.invoiceStatus === 'CANCELLED'"
              link
              type="primary"
              @click="openQrDrawer(row)"
            >
              冲红详情
            </ElButton>
            <ElButton
              v-if="canAdjust && row.invoiceStatus === 'DRAFT'"
              link
              type="warning"
              @click="goAdjust(row)"
            >
              调额
            </ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <ElDrawer
      v-model="drawerOpen"
      :title="drawerDetail?.invoiceStatus === 'CANCELLED' ? '冲红详情' : '电子发票二维码'"
      size="480px"
    >
      <div v-loading="detailLoading">
        <template v-if="drawerDetail">
          <ElDescriptions :column="1" border class="mb-4">
            <ElDescriptionsItem label="患者">{{ drawerDetail.patientName }}</ElDescriptionsItem>
            <ElDescriptionsItem label="就诊号">{{
              drawerDetail.encounterBusNo
            }}</ElDescriptionsItem>
            <ElDescriptionsItem label="busNo">{{ drawerDetail.busNo }}</ElDescriptionsItem>
            <ElDescriptionsItem label="票号">{{
              drawerDetail.bossBillNo || '--'
            }}</ElDescriptionsItem>
            <ElDescriptionsItem label="批次号">{{
              drawerDetail.bossBatchCode || '--'
            }}</ElDescriptionsItem>
            <ElDescriptionsItem label="开具时间">
              {{ formatDateTime(drawerDetail.issuedAt) }}
            </ElDescriptionsItem>
            <ElDescriptionsItem v-if="drawerDetail.invoiceStatus === 'CANCELLED'" label="冲红状态">
              <ElTag :type="writeOffStatusType(drawerDetail)" effect="plain">
                {{ drawerDetail.writeOffStatusLabel || '待确认' }}
              </ElTag>
            </ElDescriptionsItem>
            <ElDescriptionsItem
              v-if="drawerDetail.writeOffBillNo || drawerDetail.invoiceStatus === 'CANCELLED'"
              label="红票号"
            >
              {{ drawerDetail.writeOffBillNo || '--' }}
            </ElDescriptionsItem>
            <ElDescriptionsItem v-if="drawerDetail.writeOffBatchCode" label="红票批次">
              {{ drawerDetail.writeOffBatchCode }}
            </ElDescriptionsItem>
            <ElDescriptionsItem
              v-if="drawerDetail.writeOffAt || drawerDetail.invoiceStatus === 'CANCELLED'"
              label="冲红时间"
            >
              {{ formatDateTime(drawerDetail.writeOffAt) }}
            </ElDescriptionsItem>
          </ElDescriptions>

          <div
            v-if="drawerDetail.invoiceStatus === 'CANCELLED' && drawerDetail.writeOffMessage"
            class="mb-4 text-sm text-[var(--el-color-danger)]"
          >
            冲红说明：{{ drawerDetail.writeOffMessage }}
          </div>

          <div v-if="drawerDetail.pictureUrl || drawerDetail.pictureNetUrl" class="mb-4 text-sm">
            <div class="mb-2 font-medium">票面链接</div>
            <div v-if="drawerDetail.pictureUrl">
              内网：<a :href="drawerDetail.pictureUrl" target="_blank" rel="noopener">打开票面</a>
            </div>
            <div v-if="drawerDetail.pictureNetUrl">
              外网：<a :href="drawerDetail.pictureNetUrl" target="_blank" rel="noopener"
                >打开票面</a
              >
            </div>
          </div>

          <div class="mb-4">
            <div class="mb-2 text-sm font-medium">二维码</div>
            <ElImage
              v-if="drawerDetail.invoiceStatus === 'ISSUED' && qrSrc"
              :src="qrSrc"
              fit="contain"
              class="h-40 w-40"
            />
            <div
              v-else-if="drawerDetail.invoiceStatus === 'CANCELLED'"
              class="text-sm text-[var(--el-text-color-secondary)]"
            >
              已冲红/作废，请查看上方红票号与票面链接
            </div>
            <div v-else class="text-sm text-[var(--el-text-color-placeholder)]">开票中</div>
          </div>

          <div v-if="drawerDetail.task" class="mb-4 text-sm">
            <div class="mb-1 font-medium">任务</div>
            <div>状态：{{ drawerDetail.task.status }}</div>
            <div v-if="drawerDetail.task.lastErrorMsg">
              错误：{{ drawerDetail.task.lastErrorMsg }}
            </div>
            <div>重试：{{ drawerDetail.task.attemptCount ?? 0 }}</div>
          </div>

          <div v-if="canAccount && drawerDetail.invoiceStatus === 'ISSUED'" class="mb-4">
            <ElButton :loading="accountLoading" @click="queryAccountStatus">
              查询入账状态
            </ElButton>
            <div v-if="accountStatus" class="mt-2 text-sm">
              <div>
                入账状态：{{
                  accountStatus.accountStatusLabel || accountStatus.accountStatus || '--'
                }}
              </div>
              <div>入账日期：{{ accountStatus.accountDate || '--' }}</div>
            </div>
          </div>

          <div v-if="drawerDetail.adjustLogs?.length" class="text-sm">
            <div class="mb-2 font-medium">调额记录</div>
            <ElTimeline>
              <ElTimelineItem
                v-for="log in drawerDetail.adjustLogs"
                :key="log.id"
                :timestamp="formatDateTime(log.createdAt)"
              >
                {{ formatMoneyDisplay(log.beforeTotal) }} →
                {{ formatMoneyDisplay(log.afterTotal) }}：{{ log.reason }}
              </ElTimelineItem>
            </ElTimeline>
          </div>
        </template>
      </div>
    </ElDrawer>
  </Page>
</template>
