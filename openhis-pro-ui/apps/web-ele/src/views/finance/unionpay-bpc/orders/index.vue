<script setup lang="ts">
/**
 * 银联 BPC 订单列表（L2）：L2ListShell + L2QueryBar。
 */
import type { BpcOrderListItemDto, PageBpcOrdersRequest } from '#/api/payment/union-pay-bpc';

import { onMounted, reactive, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import {
  ElButton,
  ElDatePicker,
  ElDescriptions,
  ElDescriptionsItem,
  ElDrawer,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import { isUnionPayWinReady } from '#/api/local/zxplatWin';
import { queryOrderApi, refundApi, toClientRefundResultDto } from '#/api/local/unionPayWin';
import { formatMoneyDisplay } from '#/utils/format/money-scale';
import {
  httpConfirmOrphanClientRefund,
  httpPageBpcOrders,
  httpQueryBpcOrder,
  httpRetrySettleFromBpcOrder,
} from '#/api/payment/union-pay-bpc';
import { useRequest } from '#/hooks/use-request';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

defineOptions({
  name: 'UnionPayBpcOrders',
});

function defaultDateRange(): string[] {
  const end = new Date();
  const start = new Date();
  start.setDate(end.getDate() - 6);
  const fmt = (d: Date) =>
    `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
  return [fmt(start), fmt(end)];
}

const tableData = ref<BpcOrderListItemDto[]>([]);
const total = ref(0);
const drawerOpen = ref(false);
const drawerRow = ref<BpcOrderListItemDto | null>(null);
const drawerSnapshot = ref<Awaited<ReturnType<typeof httpQueryBpcOrder>> | null>(null);
const settleCheck = ref<Awaited<ReturnType<typeof httpRetrySettleFromBpcOrder>> | null>(null);
const winReady = ref(false);
const posQueryLoading = ref(false);
const settleCheckLoading = ref(false);
const orphanRefundLoading = ref(false);

const queryParams = reactive<
  PageBpcOrdersRequest & {
    dateRange?: string[];
    merTradeNo?: string;
    tradeNo?: string;
    status?: string;
    payType?: string;
    tranType?: string;
    paymentId?: string | number;
  }
>({
  pageNo: 1,
  pageSize: 20,
  dateRange: defaultDateRange(),
  merTradeNo: '',
  tradeNo: '',
  status: '',
  payType: '',
  tranType: '',
  paymentId: '',
});

const { run: runList, loading: listLoading } = useRequest(httpPageBpcOrders, { manual: true });
const { run: runSnapshot, loading: snapshotLoading } = useRequest(httpQueryBpcOrder, {
  manual: true,
});

/** 跨页连续序号 */
function rowIndexMethod(index: number) {
  return (queryParams.pageNo - 1) * (queryParams.pageSize || 20) + index + 1;
}

/** 空单元格统一 -- */
function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

/** 格式化列表时间 */
function formatDateTime(value?: string) {
  if (!value) {
    return '--';
  }
  return value.replace('T', ' ').slice(0, 19);
}

/** 分转元展示 */
function formatAmountYuan(fen?: number) {
  if (fen == null || Number.isNaN(fen)) {
    return '--';
  }
  return formatMoneyDisplay(fen / 100);
}

function statusLabel(status?: string) {
  switch (status) {
    case 'PENDING':
      return '待支付';
    case 'SUCCESS':
      return '成功';
    case 'FAILED':
      return '失败';
    case 'REFUNDED':
      return '已退货';
    default:
      return status ? String(status) : '--';
  }
}

function statusTagType(status?: string) {
  switch (status) {
    case 'SUCCESS':
      return 'success';
    case 'FAILED':
      return 'danger';
    case 'REFUNDED':
      return 'info';
    case 'PENDING':
      return 'warning';
    default:
      return 'info';
  }
}

function payTypeLabel(payType?: string) {
  switch (payType) {
    case 'WEIX':
      return '微信';
    case 'ZFBA':
      return '支付宝';
    case 'UPAY':
      return '银联';
    default:
      return payType ? String(payType) : '--';
  }
}

function tranTypeLabel(tranType?: string) {
  switch (tranType) {
    case 'C':
      return '消费';
    case 'G':
      return '查单';
    case 'R':
      return '退货';
    default:
      return tranType ? String(tranType) : '--';
  }
}

function paymentStatusLabel(status?: string) {
  switch (status) {
    case 'DRAFT':
      return '草稿';
    case 'SUCCESS':
      return '已结算';
    case 'FAILED':
      return '失败';
    default:
      return status ? String(status) : '--';
  }
}

function paymentStatusTagType(status?: string) {
  switch (status) {
    case 'SUCCESS':
      return 'success';
    case 'DRAFT':
      return 'warning';
    case 'FAILED':
      return 'danger';
    default:
      return 'info';
  }
}

/** 分页拉列表 */
async function getList() {
  const result = await runList({
    dateFrom: queryParams.dateRange?.[0],
    dateTo: queryParams.dateRange?.[1],
    pendingSettleOnly: queryParams.pendingSettleOnly === true ? true : undefined,
    orphanRefundOnly: queryParams.orphanRefundOnly === true ? true : undefined,
    paymentId: queryParams.paymentId
      ? String(queryParams.paymentId).trim() || undefined
      : undefined,
    merTradeNo: queryParams.merTradeNo?.trim() || undefined,
    tradeNo: queryParams.tradeNo?.trim() || undefined,
    status: queryParams.status || undefined,
    payType: queryParams.payType || undefined,
    tranType: queryParams.tranType || undefined,
    pageNo: queryParams.pageNo,
    pageSize: queryParams.pageSize,
  });
  tableData.value = result?.rows ?? [];
  total.value = Number(result?.total ?? 0);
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
  queryParams.paymentId = '';
  queryParams.merTradeNo = '';
  queryParams.tradeNo = '';
  queryParams.status = '';
  queryParams.payType = '';
  queryParams.tranType = '';
  queryParams.pendingSettleOnly = undefined;
  queryParams.orphanRefundOnly = undefined;
  queryParams.dateRange = defaultDateRange();
  queryParams.pageNo = 1;
  void getList();
}

/** 底栏分页 */
function handlePagination(pagination: { page: number; limit: number }) {
  queryParams.pageNo = pagination.page;
  queryParams.pageSize = pagination.limit;
  void getList();
}

async function openDetail(row: BpcOrderListItemDto) {
  drawerRow.value = row;
  drawerSnapshot.value = null;
  settleCheck.value = null;
  drawerOpen.value = true;
  if (row.merTradeNo || row.tradeNo || row.paymentId) {
    drawerSnapshot.value = await runSnapshot({
      merTradeNo: row.merTradeNo,
      tradeNo: row.tradeNo,
      paymentId: row.paymentId,
    });
  }
  if (row.pendingSettle && row.paymentId && row.merTradeNo) {
    settleCheckLoading.value = true;
    try {
      settleCheck.value = await httpRetrySettleFromBpcOrder({
        paymentId: row.paymentId,
        merTradeNo: row.merTradeNo,
      });
    } catch {
      settleCheck.value = null;
    } finally {
      settleCheckLoading.value = false;
    }
  }
}

async function refreshLocalSnapshot() {
  const row = drawerRow.value;
  if (!row) {
    return;
  }
  drawerSnapshot.value = await runSnapshot({
    merTradeNo: row.merTradeNo,
    tradeNo: row.tradeNo,
    paymentId: row.paymentId,
  });
  ElMessage.success('已刷新本地订单快照');
}

async function queryFromPos() {
  const row = drawerRow.value;
  if (!row?.merTradeNo) {
    return;
  }
  if (!winReady.value) {
    ElMessage.warning('本机未检测到 Zxplat.Win 银联组件，无法 POS 查单');
    return;
  }
  posQueryLoading.value = true;
  try {
    const result = await queryOrderApi({
      merTradeNo: row.merTradeNo,
      tradeNo: row.tradeNo,
    });
    ElMessage.success(
      result.success
        ? `POS 查单：${result.respMsg || '成功'}`
        : `POS 查单：${result.respMsg || '失败'}`,
    );
  } catch (error) {
    const message = error instanceof Error ? error.message : 'POS 查单失败';
    ElMessage.error(message);
  } finally {
    posQueryLoading.value = false;
  }
}

/**
 * 孤儿补退：Win 银联退货成功后，仅确认落 BPC，不重做 HIS 本地退费。
 */
async function compensateOrphanRefund() {
  const row = drawerRow.value;
  if (!row?.orphanRefund) {
    return;
  }
  let channelFen = 0;
  if (row.paidAmtFen != null && Number(row.paidAmtFen) > 0) {
    channelFen = Number(row.paidAmtFen);
  } else if (row.txnAmtFen != null && Number(row.txnAmtFen) > 0) {
    channelFen = Number(row.txnAmtFen);
  }
  if (
    !row.paymentId ||
    !row.merTradeNo ||
    !row.tradeNo ||
    !Number.isFinite(channelFen) ||
    channelFen <= 0
  ) {
    ElMessage.warning('订单信息不完整，无法补退');
    return;
  }
  if (!winReady.value) {
    ElMessage.warning('本机未检测到 Zxplat.Win 银联组件，无法补退');
    return;
  }
  // 银联 Win 按渠道患者实付；医院账仍是原下单金额，互不混用
  const refundAmountYuan = formatMoneyDisplay(channelFen / 100);
  try {
    await ElMessageBox.confirm(
      `确认为支付单 ${row.paymentId} 发起银联补退 ¥${refundAmountYuan}？\n（HIS 已退费，仅补退银联，不会再次冲账）`,
      '银联孤儿补退',
      { type: 'warning', confirmButtonText: '确认补退', cancelButtonText: '取消' },
    );
  } catch {
    return;
  }

  orphanRefundLoading.value = true;
  try {
    let winRespCode = '00';
    let winRespMsg: string | undefined;
    try {
      const winResult = await refundApi({
        merTradeNo: row.merTradeNo,
        tradeNo: row.tradeNo,
        refundAmountYuan,
      });
      const clientRefund = toClientRefundResultDto(winResult, refundAmountYuan);
      winRespCode = clientRefund.respCode || '00';
      winRespMsg = clientRefund.respMsg;
    } catch (winError) {
      const winMessage = winError instanceof Error ? winError.message : '银联退货失败';
      try {
        await ElMessageBox.confirm(
          `${winMessage}\n\n若确认银联侧已退款成功，可仅同步 BPC 状态（不会再次发起银联退货）。是否继续？`,
          '银联补退未确认',
          { type: 'warning', confirmButtonText: '仅同步状态', cancelButtonText: '取消' },
        );
      } catch {
        throw winError instanceof Error ? winError : new Error(winMessage);
      }
      winRespMsg = winMessage;
    }
    // confirm 契约：merTradeNo/tradeNo 为原消费单号（勿用 Win 退货回传的新单号）
    await httpConfirmOrphanClientRefund({
      paymentId: row.paymentId,
      merTradeNo: row.merTradeNo,
      tradeNo: row.tradeNo,
      refundAmount: refundAmountYuan,
      respCode: winRespCode,
      respMsg: winRespMsg,
    });
    ElMessage.success('银联补退成功');
    drawerOpen.value = false;
    await getList();
  } catch (error) {
    const message = error instanceof Error ? error.message : '银联补退失败';
    ElMessage.error(message);
  } finally {
    orphanRefundLoading.value = false;
  }
}

async function copyText(text?: string) {
  const value = String(text ?? '').trim();
  if (!value) {
    return;
  }
  try {
    await navigator.clipboard.writeText(value);
    ElMessage.success('已复制');
  } catch {
    ElMessage.warning('复制失败');
  }
}

onMounted(() => {
  void (async () => {
    winReady.value = await isUnionPayWinReady();
    await getList();
  })();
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
        <L2QueryBar :searching="listLoading" @search="handleSearch" @reset="handleReset">
          <L2QueryField label="交易日期" wide>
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
          <L2QueryField label="支付单号">
            <ElInput
              v-model="queryParams.paymentId"
              clearable
              placeholder="paymentId"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="商户流水">
            <ElInput
              v-model="queryParams.merTradeNo"
              clearable
              placeholder="merTradeNo"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="银联流水">
            <ElInput
              v-model="queryParams.tradeNo"
              clearable
              placeholder="tradeNo"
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
              <ElOption label="待支付" value="PENDING" />
              <ElOption label="成功" value="SUCCESS" />
              <ElOption label="失败" value="FAILED" />
              <ElOption label="已退货" value="REFUNDED" />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="渠道">
            <ElSelect
              v-model="queryParams.payType"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption label="微信" value="WEIX" />
              <ElOption label="支付宝" value="ZFBA" />
              <ElOption label="银联" value="UPAY" />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="交易类型">
            <ElSelect
              v-model="queryParams.tranType"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption label="消费 C" value="C" />
              <ElOption label="查单 G" value="G" />
              <ElOption label="退货 R" value="R" />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="待补结算">
            <ElSelect
              v-model="queryParams.pendingSettleOnly"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption label="仅待补结算" :value="true" />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="孤儿补退">
            <ElSelect
              v-model="queryParams.orphanRefundOnly"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption label="仅 HIS已退·银联未退" :value="true" />
            </ElSelect>
          </L2QueryField>
        </L2QueryBar>
      </template>

      <ElTable
        v-loading="listLoading"
        class="h-full"
        height="100%"
        :data="tableData"
        border
        stripe
        row-key="orderId"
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
        <ElTableColumn prop="createdAt" label="创建时间" min-width="160" align="center">
          <template #default="{ row }">
            {{ formatDateTime(row.createdAt) }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="merTradeNo"
          label="商户流水号"
          min-width="180"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.merTradeNo) }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="tradeNo"
          label="银联交易号"
          min-width="180"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.tradeNo) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="paymentId" label="支付单号" width="120" align="center">
          <template #default="{ row }">
            {{ cellText(row.paymentId) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="txnAmtFen" label="金额(元)" width="100" align="right" header-align="right">
          <template #default="{ row }">
            {{ formatAmountYuan(row.txnAmtFen) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="payType" label="渠道" width="90" align="center">
          <template #default="{ row }">
            {{ payTypeLabel(row.payType) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="tranType" label="类型" width="72" align="center">
          <template #default="{ row }">
            {{ tranTypeLabel(row.tranType) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="status" label="BPC状态" width="96" align="center">
          <template #default="{ row }">
            <ElTag :type="statusTagType(row.status)" effect="plain">
              {{ statusLabel(row.status) }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="paymentStatus" label="HIS支付" width="96" align="center">
          <template #default="{ row }">
            <ElTag :type="paymentStatusTagType(row.paymentStatus)" effect="plain">
              {{ paymentStatusLabel(row.paymentStatus) }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="pendingSettle" label="补结算" width="88" align="center">
          <template #default="{ row }">
            <ElTag v-if="row.pendingSettle" type="warning" effect="plain">待补</ElTag>
            <span v-else>--</span>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="orphanRefund" label="孤儿补退" width="100" align="center">
          <template #default="{ row }">
            <ElTag v-if="row.orphanRefund" type="danger" effect="plain">待补退</ElTag>
            <span v-else>--</span>
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="100" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton link type="primary" @click="openDetail(row)">详情</ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <ElDrawer v-model="drawerOpen" title="银联订单详情" size="480px">
      <template v-if="drawerRow">
        <ElDescriptions :column="1" border class="mb-4">
          <ElDescriptionsItem label="订单 ID">{{ drawerRow.orderId ?? '--' }}</ElDescriptionsItem>
          <ElDescriptionsItem label="支付单号">
            <span>{{ drawerRow.paymentId ?? '-' }}</span>
            <ElButton
              v-if="drawerRow.paymentId"
              link
              type="primary"
              class="ml-2"
              @click="copyText(String(drawerRow.paymentId))"
            >
              复制
            </ElButton>
          </ElDescriptionsItem>
          <ElDescriptionsItem label="商户流水号">
            <span>{{ drawerRow.merTradeNo ?? '-' }}</span>
            <ElButton
              v-if="drawerRow.merTradeNo"
              link
              type="primary"
              class="ml-2"
              @click="copyText(drawerRow.merTradeNo)"
            >
              复制
            </ElButton>
          </ElDescriptionsItem>
          <ElDescriptionsItem label="银联交易号">
            <span>{{ drawerRow.tradeNo ?? '-' }}</span>
            <ElButton
              v-if="drawerRow.tradeNo"
              link
              type="primary"
              class="ml-2"
              @click="copyText(drawerRow.tradeNo)"
            >
              复制
            </ElButton>
          </ElDescriptionsItem>
          <ElDescriptionsItem label="金额(元)">
            {{ formatAmountYuan(drawerRow.txnAmtFen) }}
          </ElDescriptionsItem>
          <ElDescriptionsItem label="渠道">{{
            payTypeLabel(drawerRow.payType)
          }}</ElDescriptionsItem>
          <ElDescriptionsItem label="交易类型">{{
            tranTypeLabel(drawerRow.tranType)
          }}</ElDescriptionsItem>
          <ElDescriptionsItem label="BPC 状态">
            <ElTag :type="statusTagType(drawerRow.status)" effect="plain">
              {{ statusLabel(drawerRow.status) }}
            </ElTag>
          </ElDescriptionsItem>
          <ElDescriptionsItem label="HIS 支付状态">
            <ElTag :type="paymentStatusTagType(drawerRow.paymentStatus)" effect="plain">
              {{ paymentStatusLabel(drawerRow.paymentStatus) }}
            </ElTag>
            <ElTag v-if="drawerRow.pendingSettle" type="warning" effect="plain" class="ml-2">
              待补结算
            </ElTag>
          </ElDescriptionsItem>
          <ElDescriptionsItem label="终端号">{{ drawerRow.posNo ?? '-' }}</ElDescriptionsItem>
          <ElDescriptionsItem label="响应码">{{ drawerRow.respCode ?? '-' }}</ElDescriptionsItem>
          <ElDescriptionsItem label="响应信息">{{ drawerRow.respMsg ?? '-' }}</ElDescriptionsItem>
          <ElDescriptionsItem label="创建时间">{{
            formatDateTime(drawerRow.createdAt)
          }}</ElDescriptionsItem>
          <ElDescriptionsItem label="更新时间">{{
            formatDateTime(drawerRow.updatedAt)
          }}</ElDescriptionsItem>
        </ElDescriptions>

        <div
          v-if="drawerRow.orphanRefund"
          class="mb-4 rounded border border-red-200 bg-red-50 p-3 text-sm text-red-900"
        >
          <div class="mb-1 font-medium">孤儿单：HIS 已退费，银联尚未退货</div>
          <p class="text-xs">
            请在本机启动 Zxplat.Win 后点击「银联补退」。只会向银联发起退货并更新 BPC
            状态，不会再次冲 HIS 账。
          </p>
        </div>

        <div
          v-if="drawerRow.pendingSettle"
          class="mb-4 rounded border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900"
        >
          <div class="mb-1 font-medium">半成功：银联已扣款，HIS 尚未结算</div>
          <div v-if="settleCheckLoading">正在校验是否可补结算…</div>
          <template v-else-if="settleCheck">
            <div>
              {{ settleCheck.message || (settleCheck.eligible ? '可补结算' : '不可补结算') }}
            </div>
          </template>
          <p class="mt-2 text-xs">
            补结算需在<strong>原收银窗口</strong>触发（重传
            clientScanResult），财务页仅查询与对账，请勿对已成功 merTradeNo 再次发起 consumer-scan。
          </p>
        </div>

        <div v-if="drawerSnapshot" class="mb-4 rounded border border-dashed p-3 text-sm">
          <div class="mb-2 font-medium">本地快照</div>
          <div>状态：{{ statusLabel(drawerSnapshot.status) }}</div>
          <div>银联号：{{ drawerSnapshot.tradeNo ?? '-' }}</div>
          <div>金额(元)：{{ formatAmountYuan(drawerSnapshot.txnAmtFen) }}</div>
        </div>

        <div class="flex flex-wrap gap-2">
          <ElButton :loading="snapshotLoading" @click="refreshLocalSnapshot">刷新本地快照</ElButton>
          <ElButton :loading="posQueryLoading" type="primary" plain @click="queryFromPos">
            POS 查单（本机 Win）
          </ElButton>
          <ElButton
            v-if="drawerRow.orphanRefund"
            :loading="orphanRefundLoading"
            type="danger"
            @click="compensateOrphanRefund"
          >
            银联补退
          </ElButton>
        </div>
        <p v-if="!winReady" class="mt-3 text-xs text-gray-500">
          POS 查单 / 银联补退需在本机启动 Zxplat.Win；财务 PC 未安装时可仅用上方列表与 ZXPlat
          快照对账。
        </p>
      </template>
    </ElDrawer>
  </Page>
</template>
