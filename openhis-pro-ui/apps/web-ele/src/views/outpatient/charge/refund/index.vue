<script setup lang="ts">
import type { PreSettleChargeLinePreviewDto } from '#/api/outpatient-charge/outpatient-charge.types';
import type {
  OutpatientRefundLineItemDto,
  OutpatientRefundPaymentGroupDto,
  OutpatientRefundQueueRowDto,
} from '#/api/outpatient-refund/outpatient-refund.types';
import type { BillingPatientCardPatient } from '#/components/charge/billing-patient-card.types';
import type {
  PayChannelOption,
  RefundChannelDisplayItem,
} from '#/utils/payment/payment-channel-options';

import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue';

import { RotateCw } from '@zxplat/icons';

import { useDebounceFn } from '@vueuse/core';
import dayjs from 'dayjs';
import type { TableColumnCtx, TableInstance } from 'element-plus';
import {
  ElAlert,
  ElButton,
  ElDatePicker,
  ElMessage,
  ElMessageBox,
  ElPagination,
  ElRadio,
  ElRadioGroup,
  ElTable,
  ElTableColumn,
  ElTabPane,
  ElTabs,
  ElTag,
} from 'element-plus';

import {
  httpExecuteOutpatientBillRefundByPayment,
  httpLoadOutpatientRefundExecutionDetail,
  httpLoadOutpatientRefundPageInit,
  httpPageOutpatientRefundQueue,
  httpVerifyRefundableBeforeExecution,
} from '#/api/outpatient-refund/outpatient-refund.http';
import { runWorkInjuryRefundReverse } from '#/chs/work-injury/use-work-injury-settle';
import DetailAuditRemindDialog from '#/chs/components/detail-audit-remind-dialog.vue';
import InsutypeCashierTag from '#/chs/components/insutype-cashier-tag.vue';
import BillingPatientCard from '#/components/charge/billing-patient-card.vue';

import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import SectionTitle from '#/components/layouts/section-title.vue';
import StationTriPaneLayout from '#/components/layouts/station-tri-pane-layout.vue';
import SelectFuzzyInput from '#/components/select-fuzzy-input.vue';
import { useUnionPayScanPay } from '#/composables/payment/useUnionPayScanPay';
import { useRequest } from '#/hooks/use-request';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { buildDefaultDateRangeShortcuts } from '#/utils/format/date-picker-shortcuts';
import { sumMoneyThenSettle } from '#/utils/format/money-scale';
import {
  buildRefundChannelDisplayItems,
  optionDtosToPayChannelOptions,
  resolvePayChannelDisplayLabel,
} from '#/utils/payment/payment-channel-options';
import {
  clearCachedClientRefundResult,
  submitScanRefund,
} from '#/utils/payment/submit-scan-refund';

import { OUTPATIENT_CHARGE_PAY_CHANNEL_OPTIONS } from '../charge/outpatient-charge.constants';
import {
  formatPatientFeeMoney,
  summarizeOutpatientRefundFeeAmounts,
} from '../services/patient-fee-summary.service';
import '../charge-workbench-panel.css';
import ChargeProgressDialog from '../charge/charge-progress-dialog.vue';
import type { ChargeProgressStep } from '../charge/charge-progress-dialog.vue';
import ChargeSettlementDialog from '../charge/settlement-dialog.vue';
import { OUTPATIENT_HALF_REFUND_ENABLED } from '#/views/outpatient/charge/refund/half-refund-feature.config';

import {
  REFUND_LINE_STATUS_LABEL_TAG,
  REFUND_REJECT_REASON_MESSAGES,
} from './outpatient-refund.constants';
import { useHalfRefundRechargeSettle } from './use-half-refund-recharge-settle';

defineOptions({
  name: 'ChargeOpRefund',
});

/** 产品半退开关（院点 overrides 可打开） */
const halfRefundEnabled = OUTPATIENT_HALF_REFUND_ENABLED;

/** 办理模式：全退 / 半退（仅开关开启时展示） */
const refundWorkMode = ref<'FULL' | 'HALF'>('FULL');

/** 表格展平后的退费明细行（拟退 + 半退保留待重收；数量半退同主键拆两行） */
interface RefundDetailTableRow {
  chargeItemId: string;
  chargeItemStatusEnum: string;
  chargeItemStatusEnumText?: null | string;
  /** 原支付收款人（收费员；同组合并） */
  collectorName?: null | string;
  hasRefundingLinesInPaymentGroup?: boolean;
  isFirstLineInPaymentGroup?: boolean;
  itemDisplayName?: null | string;
  /** REFUNDING=拟退；RECHARGE=待重收 */
  lineRoleEnum: 'RECHARGE' | 'REFUNDING';
  lineTotalAmount?: null | number | string;
  /** 原支付方式展示（同组合并；优先后端文案） */
  originalPayChannelDisplayText?: null | string;
  paymentBusNo?: null | string;
  paymentGroupLineCount?: number;
  paymentId: string;
  /** 拟退量或保留量 */
  quantityValue?: null | number | string;
  /** 数量单位展示 */
  quantityUnit?: null | string;
  /** 申请/开单医生（款台先回落就诊医生；同组合并） */
  requestingDoctorName?: null | string;
  /** 行键：角色+收费主键，避免数量半退同 id 冲突 */
  rowKey: string;
}

/** 同一原支付分组内纵向合并：仅勾选列 + 原支付单号（支付方式/医生/收费人按行展示，避免与金额列网格错位） */
const PAYMENT_GROUP_MERGE_FIELDS = new Set(['paymentBusNo']);

const QUEUE_TAB = {
  ALL: 'ALL',
  PENDING: 'PENDING',
  SETTLED: 'SETTLED',
} as const;

const queueTabCode = ref<string>(QUEUE_TAB.PENDING);
const keyword = ref('');

/**
 * 队列默认日期窗：当天（筛拟退/已退 ChargeItem.occurrence_time）。
 * 以前端组装为准，不读 init 下发日期。
 */
function buildDefaultDateWindow(): [string, string] {
  const today = dayjs().format('YYYY-MM-DD');
  return [today, today];
}

/** 产生退日区间；进页默认当天，避免无窗全库拉队列 */
const dateRange = ref<[string, string] | null>(buildDefaultDateWindow());
/** 区间查询：展开面板默认快捷时间范围 */
const dateRangeShortcuts = buildDefaultDateRangeShortcuts();
const queuePager = reactive({
  pageNo: 1,
  pageSize: 20,
});
const queueRecords = ref<OutpatientRefundQueueRowDto[]>([]);
const queueTotal = ref(0);
const queueLoading = ref(false);

const selectedEncounterId = ref('');
const paymentGroups = ref<OutpatientRefundPaymentGroupDto[]>([]);
const detailTableRows = ref<RefundDetailTableRow[]>([]);
const selectedDetailRows = ref<RefundDetailTableRow[]>([]);

const settlementVisible = ref(false);
const openSettlementLoading = ref(false);
const confirmRefundLoading = ref(false);

/** 退费执行进度（半退步骤多，允许较慢；失败院内整笔回滚） */
const refundProgressVisible = ref(false);
const refundProgressTitle = ref('退费处理中');
const refundProgressSteps = ref<ChargeProgressStep[]>([]);
const refundProgressActiveIndex = ref(0);
const refundProgressDetail = ref('');
const refundProgressHint = ref('请勿关闭窗口或重复点击。');
let refundProgressTimer: null | ReturnType<typeof setInterval> = null;

/**
 * 打开退费进度窗并按节拍推进步骤（院内为一笔请求，前端示意阶段）。
 *
 * @param title 标题
 * @param steps 步骤
 * @param hint 顶部提示
 * @param detail 当前说明
 */
function openRefundProgress(
  title: string,
  steps: ChargeProgressStep[],
  hint: string,
  detail = '',
) {
  refundProgressTitle.value = title;
  refundProgressSteps.value = steps;
  refundProgressActiveIndex.value = 0;
  refundProgressDetail.value = detail;
  refundProgressHint.value = hint;
  refundProgressVisible.value = true;
  if (refundProgressTimer) {
    clearInterval(refundProgressTimer);
    refundProgressTimer = null;
  }
  // 单请求无法细分后端阶段：按节拍推进到倒数第二步，成功后再收口最后一步。
  const lastAdvanceIndex = Math.max(0, steps.length - 2);
  refundProgressTimer = setInterval(() => {
    if (refundProgressActiveIndex.value < lastAdvanceIndex) {
      refundProgressActiveIndex.value += 1;
      const step = refundProgressSteps.value[refundProgressActiveIndex.value];
      if (step) {
        refundProgressDetail.value = `正在${step.label}…`;
      }
    }
  }, 2200);
}

/** 关闭退费进度窗并清理节拍 */
function closeRefundProgress() {
  if (refundProgressTimer) {
    clearInterval(refundProgressTimer);
    refundProgressTimer = null;
  }
  refundProgressVisible.value = false;
  refundProgressDetail.value = '';
}

/**
 * 将进度推到最后一步并短暂停留后关闭。
 *
 * @param detail 完成说明
 */
async function finishRefundProgress(detail: string) {
  if (refundProgressTimer) {
    clearInterval(refundProgressTimer);
    refundProgressTimer = null;
  }
  const last = Math.max(0, refundProgressSteps.value.length - 1);
  refundProgressActiveIndex.value = last;
  refundProgressDetail.value = detail;
  await new Promise((resolve) => setTimeout(resolve, 400));
  closeRefundProgress();
}

/** 确认退费弹窗快照（锁定原支付与拟退行，避免弹窗打开后勾选变化） */
const settlementSnapshot = ref<null | {
  /**
   * 弹窗高亮金额：半退=净退（全退−重收）；全退=应退。
   */
  displayAmount: number | string;
  /** 半退：全退合计（原支付整单冲退） */
  halfFullRefundSum: number;
  /** 半退：待重收合计 */
  halfRechargeSum: number;
  /** 半退确认窗：按全退/重收/净退分开展示 */
  halfRefundOnPayment: boolean;
  /** 半退：拟退明细合计（与净退同额，供对照） */
  halfRefundSum: number;
  originalPaymentId: string;
  originalPayChannelCodes?: string[];
  preservedNewChargeItemIds: string[];
  /** 拟退明细（与重收分表） */
  previews: PreSettleChargeLinePreviewDto[];
  /** 待重收明细；半退时单独一张表 */
  rechargePreviews: PreSettleChargeLinePreviewDto[];
  refundingChargeItemIds: string[];
  selfPayAmount: number;
  ybAcctPay: number;
  ybFundPaySumamt: number;
  /** 与后端 IF-REF-05 同源：存在医保结算事实则半退拆两步 */
  hadInsuranceSettlement: boolean;
}>(null);

const payChannelOptions = ref<PayChannelOption[]>([...OUTPATIENT_CHARGE_PAY_CHANNEL_OPTIONS]);

const { refreshUnionPayCapabilities, scanPayEnabled } = useUnionPayScanPay(
  () => payChannelOptions.value,
);

const detailAuditDialogRef = ref<InstanceType<typeof DetailAuditRemindDialog> | null>(null);

/**
 * 确认窗费用明细：半退只摆「全退 / 重收 / 净退」；全退沿用原支付冲退拆分。
 * 净退 = 全退 − 重收（禁止用拟退 − 重收）。
 */
const settlementInsuranceBreakdown = computed(() => {
  const snap = settlementSnapshot.value;
  if (!snap) {
    return [];
  }
  if (snap.halfRefundOnPayment && halfRefundEnabled) {
    return [
      { key: 'cashPay', label: '应退', value: snap.halfFullRefundSum },
      { key: 'accountPay', label: '需重收', value: snap.halfRechargeSum },
      {
        key: 'finalReceivable',
        label: '净退患者（应退−需重收）',
        value: Number(snap.displayAmount ?? 0),
      },
    ];
  }
  const fundPay = snap.ybFundPaySumamt + snap.ybAcctPay;
  return [
    { key: 'fundPay', label: '基金支出', value: fundPay },
    { key: 'poolingPay', label: '统筹基金支付', value: snap.ybFundPaySumamt },
    { key: 'accountPay', label: '个人账户支付', value: snap.ybAcctPay },
    { key: 'cashPay', label: '现金退回', value: snap.selfPayAmount },
    { key: 'finalReceivable', label: '应退', value: Number(snap.displayAmount ?? 0) },
  ];
});

/**
 * 金额小结第一行（弹窗模板先渲染 insurance 槽）：半退=全退合计；全退=医保分桶。
 */
const settlementSummaryInsurance = computed(() => {
  const snap = settlementSnapshot.value;
  if (!snap) {
    return 0;
  }
  if (snap.halfRefundOnPayment && halfRefundEnabled) {
    return snap.halfFullRefundSum;
  }
  return Number(snap.ybFundPaySumamt ?? 0) + Number(snap.ybAcctPay ?? 0);
});

/**
 * 金额小结第二行（self-pay 槽）：半退=重收合计；全退=原支付自付。
 * 半退第三行高亮为净退，顺序固定：退多少 → 收多少 → 净退。
 */
const settlementSummarySelfPay = computed(() => {
  const snap = settlementSnapshot.value;
  if (!snap) {
    return 0;
  }
  if (snap.halfRefundOnPayment && halfRefundEnabled) {
    return snap.halfRechargeSum;
  }
  return Number(snap.selfPayAmount ?? 0);
});

/** 半退确认窗右侧/底部高亮：净退患者；全退：应退金额。 */
const settlementReceivableAmountLabel = computed(() => {
  if (settlementSnapshot.value?.halfRefundOnPayment && halfRefundEnabled) {
    return '净退患者';
  }
  return '应退金额';
});

/** 退费确认弹窗：原路渠道 + 金额拆分（半退渠道金额对齐净退，避免再亮整单冲退）。 */
const settlementRefundChannelItems = computed((): RefundChannelDisplayItem[] => {
  const snap = settlementSnapshot.value;
  if (!snap) {
    return [];
  }
  if (snap.halfRefundOnPayment && halfRefundEnabled) {
    return buildRefundChannelDisplayItems({
      originalPayChannelCodes: snap.originalPayChannelCodes,
      payChannelOptions: payChannelOptions.value,
      selfPayAmount: Number(snap.displayAmount ?? 0),
      ybAcctPay: 0,
      ybFundPaySumamt: 0,
    });
  }
  return buildRefundChannelDisplayItems({
    originalPayChannelCodes: snap.originalPayChannelCodes,
    payChannelOptions: payChannelOptions.value,
    selfPayAmount: snap.selfPayAmount,
    ybAcctPay: snap.ybAcctPay,
    ybFundPaySumamt: snap.ybFundPaySumamt,
  });
});

/** 拟退明细 L2 ElTable（全退 / 半退拟退表共用） */
const detailTableRef = ref<null | TableInstance>(null);
/** 程序同步勾选时跳过 selection-change 的整组展开，避免递归 */
const syncingDetailSelection = ref(false);

/** 当前可勾选明细表数据源（半退只看拟退表） */
function refundingTableSourceRows(): RefundDetailTableRow[] {
  if (refundWorkMode.value === 'HALF' && halfRefundEnabled) {
    return detailTableRows.value.filter((row) => row.lineRoleEnum === 'REFUNDING');
  }
  return detailTableRows.value.filter(
    (row) => !halfRefundEnabled || row.lineRoleEnum === 'REFUNDING',
  );
}

/** 拟退行才可勾选执行退费（重收行只展示、不单独勾选） */
function isRefundingLineSelectable(row: RefundDetailTableRow) {
  if (row.lineRoleEnum === 'RECHARGE') {
    return false;
  }
  return (row.chargeItemStatusEnum ?? '').toString().trim().toUpperCase() === 'REFUNDING';
}

/**
 * 同一原支付须整单退：仅每组首行可勾选。
 */
function detailRowSelectionSelectable(row: RefundDetailTableRow) {
  return (
    row.isFirstLineInPaymentGroup === true &&
    row.hasRefundingLinesInPaymentGroup === true &&
    isRefundingLineSelectable(row)
  );
}

/** 按组首行勾选结果展开为整单拟退行 */
function expandSelectionToWholePaymentGroups(selection: RefundDetailTableRow[]) {
  const selectedGroupIds = new Set<string>();
  const sourceRows = refundingTableSourceRows();
  for (const row of sourceRows) {
    if (!row.isFirstLineInPaymentGroup || !row.hasRefundingLinesInPaymentGroup) {
      continue;
    }
    const checked = selection.some((item) => item.rowKey === row.rowKey);
    if (checked) {
      selectedGroupIds.add(row.paymentId);
    }
  }
  return sourceRows.filter(
    (row) => selectedGroupIds.has(row.paymentId) && isRefundingLineSelectable(row),
  );
}

/** 将勾选状态同步到 L2 ElTable（整单拟退行一并勾选） */
function applyDetailElTableSelection(rows: RefundDetailTableRow[]) {
  const table = detailTableRef.value;
  if (!table) {
    return;
  }
  const selectedKeys = new Set(rows.map((row) => row.rowKey));
  table.clearSelection();
  for (const row of refundingTableSourceRows()) {
    if (!isRefundingLineSelectable(row)) {
      continue;
    }
    if (selectedKeys.has(row.rowKey)) {
      table.toggleRowSelection(row, true);
    }
  }
}

/**
 * 组装原支付方式展示文案：优先后端 IF-REF-03 文案，缺省时用渠道码+下拉选项回落。
 *
 * @param group 原支付分组
 */
function resolveOriginalPayChannelDisplayText(
  group: OutpatientRefundPaymentGroupDto,
): string {
  const fromBackend = (group.originalPayChannelDisplayText ?? '').trim();
  if (fromBackend) {
    return fromBackend;
  }
  const codes = group.originalPayChannelCodes ?? [];
  const labels: string[] = [];
  const seen = new Set<string>();
  // 按原支付落库顺序去重展示；跳过折扣旁证
  for (const raw of codes) {
    const code = String(raw ?? '').trim();
    if (!code || code === 'DISCOUNT') {
      continue;
    }
    const label = resolvePayChannelDisplayLabel(code, payChannelOptions.value);
    if (!label || seen.has(label)) {
      continue;
    }
    seen.add(label);
    labels.push(label);
  }
  return labels.join('、');
}

/**
 * 按办理模式过滤支付分组：半退 Tab 只展示 halfRefundOnPayment 组。
 *
 * @param groups 后端返回的全部支付分组
 */
function filterPaymentGroupsByWorkMode(
  groups: OutpatientRefundPaymentGroupDto[],
): OutpatientRefundPaymentGroupDto[] {
  if (!halfRefundEnabled) {
    return groups;
  }
  // 半退办理：仅半退支付组；全退办理：排除半退组，避免混操作
  if (refundWorkMode.value === 'HALF') {
    return groups.filter((group) => group.halfRefundOnPayment === true);
  }
  return groups.filter((group) => group.halfRefundOnPayment !== true);
}

/**
 * 按本就诊支付组自动对齐办理页签：仅有半退时切半退，仅有全退时切全退。
 *
 * @param groups 后端返回的全部支付分组
 */
function syncRefundWorkModeToGroups(groups: OutpatientRefundPaymentGroupDto[]) {
  if (!halfRefundEnabled) {
    return;
  }
  const hasHalf = groups.some((group) => group.halfRefundOnPayment === true);
  const hasFull = groups.some((group) => group.halfRefundOnPayment !== true);
  // 全退页签空、半退有数 → 自动切半退，避免「有待退却暂无数据」
  if (refundWorkMode.value === 'FULL' && !hasFull && hasHalf) {
    refundWorkMode.value = 'HALF';
    return;
  }
  // 半退页签空、全退有数 → 自动切全退
  if (refundWorkMode.value === 'HALF' && !hasHalf && hasFull) {
    refundWorkMode.value = 'FULL';
  }
}

/**
 * 将支付组写入明细表：先对齐办理页签，再展平勾选。
 *
 * @param groups 后端支付分组
 */
function applyPaymentGroupsToDetail(groups: OutpatientRefundPaymentGroupDto[]) {
  paymentGroups.value = groups;
  syncRefundWorkModeToGroups(groups);
  const rows = flattenPaymentGroupsToTableRows(groups);
  detailTableRows.value = rows;
  void selectAllRefundingRowsInGrid(rows);
}

/** 清空右侧就诊明细与勾选（切队列页签时防脏数据） */
function clearSelectedEncounterDetail() {
  selectedEncounterId.value = null;
  paymentGroups.value = [];
  detailTableRows.value = [];
  selectedDetailRows.value = [];
  settlementSnapshot.value = null;
}

/**
 * 解析行角色：优先后端 lineRoleEnum；缺省时按所在数组回落。
 *
 * @param line 后端行
 * @param fallback 数组语义回落
 */
function resolveLineRoleEnum(
  line: OutpatientRefundLineItemDto,
  fallback: 'RECHARGE' | 'REFUNDING',
): 'RECHARGE' | 'REFUNDING' {
  const raw = (line.lineRoleEnum ?? '').toString().trim().toUpperCase();
  if (raw === 'RECHARGE') {
    return 'RECHARGE';
  }
  if (raw === 'REFUNDING') {
    return 'REFUNDING';
  }
  return fallback;
}

/**
 * 将同一支付下某一角色的行写入展平行（合并单元格按角色表内行数计算）。
 *
 * @param rows 输出数组
 * @param entries 同角色行
 * @param role 拟退或重收
 * @param groupCtx 支付组公共字段
 */
function pushRoleLinesForPaymentGroup(
  rows: RefundDetailTableRow[],
  entries: OutpatientRefundLineItemDto[],
  role: 'RECHARGE' | 'REFUNDING',
  groupCtx: {
    collectorName: string;
    hasRefundingLinesInPaymentGroup: boolean;
    originalPayChannelDisplayText: string;
    paymentBusNo: string;
    paymentId: string;
    requestingDoctorName: string;
  },
) {
  entries.forEach((line, lineIndex) => {
    rows.push({
      chargeItemId: line.chargeItemId,
      chargeItemStatusEnum: line.chargeItemStatusEnum,
      chargeItemStatusEnumText: line.chargeItemStatusEnumText,
      itemDisplayName: line.itemDisplayName,
      lineRoleEnum: role,
      lineTotalAmount: line.lineTotalAmount,
      quantityValue: line.quantityValue,
      quantityUnit: line.quantityUnit,
      originalPayChannelDisplayText: groupCtx.originalPayChannelDisplayText,
      collectorName: groupCtx.collectorName,
      requestingDoctorName: groupCtx.requestingDoctorName,
      paymentId: groupCtx.paymentId,
      paymentBusNo: groupCtx.paymentBusNo,
      hasRefundingLinesInPaymentGroup: groupCtx.hasRefundingLinesInPaymentGroup,
      // 分表展示：各角色表内各自合并，避免拟退/重收混算 rowspan
      isFirstLineInPaymentGroup: lineIndex === 0,
      paymentGroupLineCount: entries.length,
      rowKey: `${role}-${line.chargeItemId}`,
    });
  });
}

/** 将按支付分组的明细展平为表格行（拟退与重收分行，便于分表） */
function flattenPaymentGroupsToTableRows(
  groups: OutpatientRefundPaymentGroupDto[],
): RefundDetailTableRow[] {
  const rows: RefundDetailTableRow[] = [];
  // 申请医生：明细暂无开立人字段时回落当前就诊医生（与队列同口径）
  const requestingDoctorName = (currentQueueRow.value?.doctorName ?? '').trim();
  for (const group of filterPaymentGroupsByWorkMode(groups)) {
    const refundingLines: OutpatientRefundLineItemDto[] = [];
    for (const line of group.refundingLines ?? []) {
      // 仅纳入拟退角色，防止后端误标污染重收表
      if (resolveLineRoleEnum(line, 'REFUNDING') === 'REFUNDING') {
        refundingLines.push(line);
      }
    }
    const groupCtx = {
      paymentId: group.paymentId,
      paymentBusNo: group.paymentBusNo,
      originalPayChannelDisplayText: resolveOriginalPayChannelDisplayText(group),
      collectorName: (group.collectorName ?? '').trim(),
      requestingDoctorName,
      hasRefundingLinesInPaymentGroup: refundingLines.length > 0,
    };
    pushRoleLinesForPaymentGroup(rows, refundingLines, 'REFUNDING', groupCtx);
    // 未开半退：不读 preservedLines / lineRole，只走全退拟退行（数量+单位仍展示）
    if (!halfRefundEnabled) {
      continue;
    }
    const rechargeLines: OutpatientRefundLineItemDto[] = [];
    for (const line of group.preservedLines ?? []) {
      if (resolveLineRoleEnum(line, 'RECHARGE') === 'RECHARGE') {
        rechargeLines.push(line);
      }
    }
    pushRoleLinesForPaymentGroup(rows, rechargeLines, 'RECHARGE', groupCtx);
  }
  return rows;
}

/** ElTable span-method：勾选列、原支付单号按 paymentId 分组纵向合并 */
function handleRefundDetailSpanMethod(params: {
  column: TableColumnCtx<RefundDetailTableRow>;
  row: RefundDetailTableRow;
}) {
  const { row, column } = params;
  const prop = column.property;
  const shouldMerge =
    (prop && PAYMENT_GROUP_MERGE_FIELDS.has(prop)) || column.type === 'selection';
  if (!shouldMerge) {
    return undefined;
  }
  if (row.isFirstLineInPaymentGroup) {
    return { rowspan: row.paymentGroupLineCount ?? 1, colspan: 1 };
  }
  return { rowspan: 0, colspan: 0 };
}

/** 加载明细后默认勾选全部可退原支付整单 */
async function selectAllRefundingRowsInGrid(items: RefundDetailTableRow[]) {
  const selectable = items.filter((r) => isRefundingLineSelectable(r));
  syncingDetailSelection.value = true;
  selectedDetailRows.value = selectable.length > 0 ? [...selectable] : [];
  try {
    await nextTick();
    applyDetailElTableSelection(selectable);
    await nextTick();
    applyDetailElTableSelection(selectable);
  } finally {
    selectedDetailRows.value = selectable.length > 0 ? [...selectable] : [];
    syncingDetailSelection.value = false;
  }
}

/** 按原支付 id 查找分组 */
function findPaymentGroupById(paymentId: string) {
  return paymentGroups.value.find((g) => g.paymentId === paymentId) ?? null;
}

/** 门禁拒绝码转用户可读文案 */
function resolveRejectMessage(code: null | string | undefined) {
  const key = (code ?? '').trim();
  if (key && REFUND_REJECT_REASON_MESSAGES[key]) {
    return REFUND_REJECT_REASON_MESSAGES[key];
  }
  return key ? `无法退费：${key}` : '当前所选项目暂不可退费';
}

/** 将金额安全格式化为两位小数字符串 */
const formatMoney = formatPatientFeeMoney;

/** 表格文本列：空串/空白统一「—」 */
function dashText(value: null | number | string | undefined): string {
  if (value === null || value === undefined || value === '') {
    return '—';
  }
  const s = String(value).trim();
  return s.length > 0 ? s : '—';
}

/** 当前选中队列行 */
const currentQueueRow = computed(
  () => queueRecords.value.find((r) => r.encounterId === selectedEncounterId.value) ?? null,
);

/** 性别展示：优先接口文本字段 */
function queueGenderDisplay(row: null | OutpatientRefundQueueRowDto | undefined): string {
  if (!row) return '—';
  const text = (row.genderEnumText ?? '').trim();
  if (text) return text;
  const code = (row.genderCode ?? '').trim();
  return code || '—';
}

/** 已选原支付单数（全退办理 / 待执行勾选口径） */
const selectedPaymentGroupCount = computed(() => {
  const ids = new Set<string>();
  for (const row of selectedDetailRows.value) {
    ids.add(row.paymentId);
  }
  return ids.size;
});

/** 已选拟退行金额合计（展示用，实退以支付组 refundableAmount 为准） */
const selectedRefundingSum = computed(() =>
  sumMoneyThenSettle(selectedDetailRows.value.map((row) => row.lineTotalAmount ?? 0)),
);

/** 半退：拟退行单独成表（可勾选） */
const refundingDetailRows = computed(() =>
  detailTableRows.value.filter((row) => row.lineRoleEnum === 'REFUNDING'),
);

/** 半退：待重收行单独成表（只读展示） */
const rechargeDetailRows = computed(() =>
  detailTableRows.value.filter((row) => row.lineRoleEnum === 'RECHARGE'),
);

/** 患者信息栏费用摘要：与明细表同源，避免队列行空金额 */
const refundPatientFeeSummary = computed(() => {
  if (!selectedEncounterId.value) {
    return null;
  }
  return summarizeOutpatientRefundFeeAmounts(paymentGroups.value);
});

const { run: runLoadExecutionDetail, loading: tableLoading } = useRequest(
  httpLoadOutpatientRefundExecutionDetail,
  {
    manual: true,
    onSuccess: (data) => {
      applyPaymentGroupsToDetail(data.paymentGroups ?? []);
    },
  },
);

/** 解析当前队列日期窗：缺省回落近一个月（只读回落，不写回控件以免 watch 重入） */
function resolveQueueDateWindow(): [string, string] {
  const range = dateRange.value;
  if (range?.[0] && range[1]) {
    return [range[0], range[1]];
  }
  return buildDefaultDateWindow();
}

/** 拉取待退费患者队列 */
const loadRefundQueue = async () => {
  queueLoading.value = true;
  try {
    const [startDay, endDay] = resolveQueueDateWindow();
    const body = {
      endDate: `${endDay} 23:59:59`,
      keyword: keyword.value.trim() || undefined,
      pageNo: queuePager.pageNo,
      pageSize: queuePager.pageSize,
      queueTabCode: queueTabCode.value,
      startDate: `${startDay} 00:00:00`,
    };
    const res = await httpPageOutpatientRefundQueue(body);
    const { content, totalCount } = parsePagedRowsFromApiData<OutpatientRefundQueueRowDto>(res);
    queueRecords.value = content;
    queueTotal.value = totalCount;
  } finally {
    queueLoading.value = false;
  }
};

/** 明细查询口径：页签为 ALL 时跟随队列行标签，否则与左侧页签一致 */
function resolveDetailViewCode(override?: string) {
  if (override) {
    return override;
  }
  if (queueTabCode.value === QUEUE_TAB.SETTLED) {
    return QUEUE_TAB.SETTLED;
  }
  if (queueTabCode.value === QUEUE_TAB.PENDING) {
    return QUEUE_TAB.PENDING;
  }
  const label = (currentQueueRow.value?.queueLabelCode ?? '').trim().toUpperCase();
  if (label === QUEUE_TAB.SETTLED || label === QUEUE_TAB.PENDING) {
    return label;
  }
  return QUEUE_TAB.PENDING;
}

/** 当前是否为已退费只读明细（不展示执行退费动作） */
const isSettledDetailView = computed(() => resolveDetailViewCode() === QUEUE_TAB.SETTLED);

/**
 * 半退底栏汇总范围：已退费页签无勾选，取当前可见已退+已重收全表
 *（已退含保留源冲退行；全退口径见 halfFooterFullRefundSum）；
 * 待执行按已选原支付收窄重收，避免多笔支付串台。
 */
const halfRefundFooterScope = computed(() => {
  if (isSettledDetailView.value) {
    return {
      paymentIds: new Set(
        detailTableRows.value
          .map((row) => row.paymentId)
          .filter((id): id is string => Boolean(id)),
      ),
      rechargeRows: rechargeDetailRows.value,
      refundingRows: refundingDetailRows.value,
    };
  }
  const paymentIds = new Set<string>();
  for (const row of selectedDetailRows.value) {
    if (row.paymentId) {
      paymentIds.add(row.paymentId);
    }
  }
  return {
    paymentIds,
    rechargeRows: rechargeDetailRows.value.filter((row) => paymentIds.has(row.paymentId)),
    refundingRows: selectedDetailRows.value,
  };
});

/** 半退底栏：原支付笔数 */
const halfFooterPaymentCount = computed(() => halfRefundFooterScope.value.paymentIds.size);

/**
 * 半退底栏：拟退/已退合计。
 * 已退费：已退表含全部冲退源行（含保留源）；待执行：拟退不含保留源。
 */
const halfFooterRefundingSum = computed(() =>
  sumMoneyThenSettle(
    halfRefundFooterScope.value.refundingRows.map((row) => row.lineTotalAmount ?? 0),
  ),
);

/** 半退底栏：重收/已重收合计 */
const halfFooterRechargeSum = computed(() =>
  sumMoneyThenSettle(
    halfRefundFooterScope.value.rechargeRows.map((row) => row.lineTotalAmount ?? 0),
  ),
);

/** 半退底栏：重收项数 */
const halfFooterRechargeCount = computed(
  () => halfRefundFooterScope.value.rechargeRows.length,
);

/**
 * 半退底栏：全退（整单冲退口径）。
 * 已退费：已退表已含保留源 → 全退=已退合计；待执行：拟退不含保留 → 须加回待重收额。
 */
const halfFooterFullRefundSum = computed(() => {
  // 已退费只读：全退直接取已退合计，禁止再加已重收（否则与已退源行双计）
  if (isSettledDetailView.value) {
    return halfFooterRefundingSum.value;
  }
  return sumMoneyThenSettle([halfFooterRefundingSum.value, halfFooterRechargeSum.value]);
});

/** 半退底栏：净退 = 全退 − 重收 */
const halfFooterNetRefundSum = computed(() =>
  sumMoneyThenSettle([halfFooterFullRefundSum.value, -halfFooterRechargeSum.value]),
);

/** 当前办理页签过滤后无数据时的提示（手动切错页签时） */
const workModeEmptyHint = computed(() => {
  if (!halfRefundEnabled || !selectedEncounterId.value || tableLoading.value) {
    return '';
  }
  if (detailTableRows.value.length > 0) {
    return '';
  }
  const hasHalf = paymentGroups.value.some((group) => group.halfRefundOnPayment === true);
  const hasFull = paymentGroups.value.some((group) => group.halfRefundOnPayment !== true);
  if (refundWorkMode.value === 'FULL' && hasHalf && !hasFull) {
    return '当前就诊仅有半退待办，请切换到「半退办理」。';
  }
  if (refundWorkMode.value === 'HALF' && hasFull && !hasHalf) {
    return '当前就诊仅有全退待办，请切换到「全退办理」。';
  }
  if (isSettledDetailView.value) {
    return '当前就诊在本页签下暂无已退明细。';
  }
  return '当前办理页签下暂无明细。';
});

/** 按当前选中就诊刷新退费明细 */
const loadExecutionDetailForSelectedEncounter = async (detailViewCodeOverride?: string) => {
  const eid = selectedEncounterId.value;
  if (!eid) {
    paymentGroups.value = [];
    detailTableRows.value = [];
    selectedDetailRows.value = [];
    void nextTick(() => {
      detailTableRef.value?.clearSelection();
    });
    return;
  }
  await runLoadExecutionDetail({
    encounterId: eid,
    detailViewCode: resolveDetailViewCode(detailViewCodeOverride),
  });
};

/** 关键字/日期变更后回到第一页再查队列 */
const resetQueuePageAndLoad = () => {
  queuePager.pageNo = 1;
  void loadRefundQueue();
};

const debouncedQueueReload = useDebounceFn(resetQueuePageAndLoad, 400);

watch(keyword, () => {
  debouncedQueueReload();
});

watch(dateRange, () => {
  debouncedQueueReload();
});

/** 半退/全退办理切换时，按已加载分组重展平明细 */
watch(refundWorkMode, () => {
  if (!selectedEncounterId.value) {
    return;
  }
  const rows = flattenPaymentGroupsToTableRows(paymentGroups.value);
  detailTableRows.value = rows;
  void selectAllRefundingRowsInGrid(rows);
});

/** 左侧待退/已退切换：清空右侧脏明细，再拉对应队列 */
watch(queueTabCode, () => {
  clearSelectedEncounterDetail();
  resetQueuePageAndLoad();
});

watch(selectedEncounterId, () => {
  settlementSnapshot.value = null;
  selectedDetailRows.value = [];
  void loadExecutionDetailForSelectedEncounter();
});

/** 队列金额转数字（与收费队列同口径，防字符串/空） */
function toQueueMoneyNumber(value: null | number | string | undefined): number {
  if (value == null || value === '') {
    return 0;
  }
  const n = typeof value === 'number' ? value : Number(value);
  return Number.isFinite(n) ? n : 0;
}

/** 队列行映射为患者卡片（金额/费用性质与收费队列同壳） */
const mapToBillingPatientCard = (row: OutpatientRefundQueueRowDto): BillingPatientCardPatient => {
  const settled = row.queueLabelCode === QUEUE_TAB.SETTLED;
  const paid = toQueueMoneyNumber(row.paidAmount);
  const total = toQueueMoneyNumber(row.totalAmount);
  const feeLines: BillingPatientCardPatient['feeLines'] = [];
  // 已退费：右侧主视线为已退；待退费：待退优先，有实收时补已收便于对照
  if (settled) {
    feeLines.push({
      label: '已退',
      amountText: `¥${formatPatientFeeMoney(paid > 0.000001 ? paid : total)}`,
      tone: 'settled',
    });
  } else {
    feeLines.push({
      label: '待退',
      amountText: `¥${formatPatientFeeMoney(paid > 0.000001 ? paid : total)}`,
      tone: 'refund',
    });
  }
  return {
    id: row.encounterId,
    patientName: row.patientName,
    gender: queueGenderDisplay(row),
    ageText: row.ageText ?? undefined,
    chargeStatusCode: settled ? 'SETTLED' : 'REFUNDING',
    chargeStatus: settled ? '已退费' : '待退费',
    visitDepartment: row.organizationName ?? '—',
    visitTime: row.startTime ?? '—',
    visitType: 'outpatient',
    doctorName: row.doctorName ?? undefined,
    insuranceType: row.contractDisplay?.trim() || undefined,
    insutype: row.insutype ?? undefined,
    feeLines,
  };
};

/** 选中卡片切换当前就诊；再次点击已选患者仍刷新明细 */
const handleChoosePatient = (patient: BillingPatientCardPatient) => {
  const id = patient.id;
  if (selectedEncounterId.value === id) {
    settlementSnapshot.value = null;
    selectedDetailRows.value = [];
    void loadExecutionDetailForSelectedEncounter();
    return;
  }
  selectedEncounterId.value = id;
};

/** 手工刷新队列 */
const handlePatientQueueRefresh = () => {
  void loadRefundQueue();
};

/** 分页切换 */
const handleQueuePageChange = () => {
  void loadRefundQueue();
};

/** 表格勾选变更：按原支付整单展开，不支持单条拟退行单独勾选 */
const handleDetailSelectionChange = (selection: RefundDetailTableRow[]) => {
  if (syncingDetailSelection.value) {
    return;
  }
  const expanded = expandSelectionToWholePaymentGroups(selection);
  selectedDetailRows.value = expanded;

  const expandedKeys = new Set(expanded.map((row) => row.rowKey));
  const rawRefundingKeys = new Set(
    selection.filter((row) => isRefundingLineSelectable(row)).map((row) => row.rowKey),
  );
  const needsSync =
    expandedKeys.size !== rawRefundingKeys.size ||
    [...expandedKeys].some((key) => !rawRefundingKeys.has(key));
  if (needsSync) {
    syncingDetailSelection.value = true;
    applyDetailElTableSelection(expanded);
    void nextTick(() => {
      syncingDetailSelection.value = false;
    });
  }
};

/** 半退主表标题：已退费只读用「已退」，待执行用「拟退」 */
const halfRefundRefundingSectionTitle = computed(() =>
  isSettledDetailView.value ? '已退项目' : '拟退项目',
);

/** 半退重收表标题：已退费只读用「已重收」，待执行用「待重收」 */
const halfRefundRechargeSectionTitle = computed(() =>
  isSettledDetailView.value ? '已重收项目' : '待重收项目',
);

/** 明细状态标签 */
const refundLineStatusTag = (row: RefundDetailTableRow) => {
  // 重收行：已退费看「已重收」，待执行看「待重收」，禁止回落字典文案串台
  if (row.lineRoleEnum === 'RECHARGE') {
    const settledText = (row.chargeItemStatusEnumText ?? '').trim();
    if (isSettledDetailView.value) {
      return { label: settledText || '已重收', tagType: 'success' as const };
    }
    return { label: '待重收', tagType: 'success' as const };
  }
  const code = (row.chargeItemStatusEnum ?? '').trim().toUpperCase();
  const mapped = code ? REFUND_LINE_STATUS_LABEL_TAG[code] : undefined;
  if (mapped) {
    return mapped;
  }
  if (code) {
    return { label: code, tagType: 'info' as const };
  }
  return { label: '—', tagType: 'info' as const };
};

/**
 * 数量 + 单位展示（与医生站申请退费同口径：有单位则紧挨数量；无数量占位 —）。
 */
/**
 * 行单价：金额÷数量（接口无单价字段时前端推算，仅展示）。
 */
function formatLineUnitPrice(row: RefundDetailTableRow): string {
  const qty = Number(row.quantityValue);
  const total = Number(row.lineTotalAmount);
  if (!Number.isFinite(qty) || qty <= 0 || !Number.isFinite(total)) {
    return '—';
  }
  return `¥${formatMoney(total / qty)}`;
}

function formatQuantityDisplay(
  quantity: null | number | string | undefined,
  quantityUnit?: null | string,
): string {
  if (quantity === null || quantity === undefined || quantity === '') {
    return '—';
  }
  const unit = String(quantityUnit ?? '').trim();
  if (unit) {
    return `${quantity}${unit}`;
  }
  return String(quantity);
}

/** 打开退费确认窗：校验同笔原支付并做执行前门禁 */
const handleOpenSettlement = async () => {
  const eid = selectedEncounterId.value;
  if (!eid) {
    ElMessage.warning('请先选择就诊');
    return;
  }
  const selected = selectedDetailRows.value;
  if (selected.length === 0) {
    ElMessage.warning('请选择拟退原支付单');
    return;
  }
  const paymentIds = [...new Set(selected.map((r) => r.paymentId))];
  if (paymentIds.length > 1) {
    ElMessage.warning('请选择同一笔原支付单，多笔支付请分次退费');
    return;
  }
  const originalPaymentId = paymentIds[0] ?? '';
  const group = findPaymentGroupById(originalPaymentId);
  if (!group) {
    ElMessage.warning('未找到对应原支付分组，请刷新后重试');
    return;
  }
  const groupRefundingLines = group.refundingLines ?? [];
  const selectedIds = new Set(selected.map((row) => row.chargeItemId));
  const wholeGroupSelected = groupRefundingLines.every((line) =>
    selectedIds.has(line.chargeItemId),
  );
  if (!wholeGroupSelected) {
    ElMessage.warning('同一笔原支付须整单退费，不支持单独勾选某一项');
    return;
  }

  openSettlementLoading.value = true;
  try {
    const refundingChargeItemIds = groupRefundingLines.map((line) => line.chargeItemId);
    const verifyRes = await httpVerifyRefundableBeforeExecution({
      encounterId: eid,
      refundingChargeItemIds,
    });
    if (!verifyRes.allowed) {
      ElMessage.warning(resolveRejectMessage(verifyRes.rejectReasonCode));
      return;
    }

    // 确认窗：项目名与数量分列；数量走 quantityDisplay/Unit，禁止拼进 itemLabel。
    const refundingPreviews: PreSettleChargeLinePreviewDto[] = groupRefundingLines.map((line) => {
      const preview: PreSettleChargeLinePreviewDto = {
        chargeItemId: line.chargeItemId,
        itemLabel: line.itemDisplayName ?? '未命名项目',
        lineAmount: line.lineTotalAmount ?? 0,
        quantityDisplay:
          line.quantityValue === null ||
          line.quantityValue === undefined ||
          line.quantityValue === ''
            ? undefined
            : String(line.quantityValue),
        quantityUnit: line.quantityUnit ?? undefined,
      };
      if (halfRefundEnabled) {
        preview.feeNatureDisplay = '拟退';
      }
      return preview;
    });
    const rechargePreviews: PreSettleChargeLinePreviewDto[] = halfRefundEnabled
      ? (group.preservedLines ?? []).map((line) => ({
          chargeItemId: `${line.chargeItemId}-RECHARGE`,
          itemLabel: line.itemDisplayName ?? '未命名项目',
          lineAmount: line.lineTotalAmount ?? 0,
          quantityDisplay:
            line.quantityValue === null ||
            line.quantityValue === undefined ||
            line.quantityValue === ''
              ? undefined
              : String(line.quantityValue),
          quantityUnit: line.quantityUnit ?? undefined,
          feeNatureDisplay: '重收',
        }))
      : [];
    const refundSum = Number(group.refundableAmount ?? 0);
    const rechargeSum = halfRefundEnabled
      ? Number(
          group.rechargeAmount ??
            sumMoneyThenSettle((group.preservedLines ?? []).map((l) => l.lineTotalAmount ?? 0)),
        )
      : 0;
    // 半退资金侧：全退=拟退+重收；净退=全退−重收（款台高亮净退，禁止再亮整单冲退）。
    const fullRefundSum = sumMoneyThenSettle([refundSum, rechargeSum]);
    const netRefundSum = sumMoneyThenSettle([fullRefundSum, -rechargeSum]);
    const useHalfSettlement = halfRefundEnabled && Boolean(group.halfRefundOnPayment);
    const displayAmount = useHalfSettlement ? netRefundSum : group.refundableAmount;

    settlementSnapshot.value = {
      displayAmount,
      halfFullRefundSum: fullRefundSum,
      halfRechargeSum: rechargeSum,
      halfRefundOnPayment: useHalfSettlement,
      halfRefundSum: refundSum,
      originalPaymentId,
      originalPayChannelCodes: group.originalPayChannelCodes,
      preservedNewChargeItemIds: useHalfSettlement
        ? (group.preservedLines ?? []).map((l) => l.chargeItemId)
        : [],
      previews: refundingPreviews,
      rechargePreviews,
      refundingChargeItemIds,
      selfPayAmount: Number(group.selfPayAmount ?? 0),
      ybAcctPay: Number(group.ybAcctPay ?? 0),
      ybFundPaySumamt: Number(group.ybFundPaySumamt ?? 0),
      // 与后端 isInsuranceHalfRefundSplit 同源，禁止用分桶金额猜；未开半退不消费该字段
      hadInsuranceSettlement: useHalfSettlement
        ? Boolean(group.hadInsuranceSettlement)
        : false,
    };
    settlementVisible.value = true;
  } catch (error: unknown) {
    const message =
      error instanceof Error ? error.message : '打开确认退费失败，请稍后重试';
    ElMessage.error(message);
  } finally {
    openSettlementLoading.value = false;
  }
};

/** 按原支付执行退费（渠道原路返回由后端装配；含半退保留行再结算由后端编排） */
const buildRefundRequest = (snap: NonNullable<typeof settlementSnapshot.value>, eid: string) => ({
  billDate: dayjs().format('YYYY-MM-DD HH:mm:ss'),
  encounterId: eid,
  originalPaymentId: snap.originalPaymentId,
  refundingChargeItemIds: snap.refundingChargeItemIds,
  preservedNewChargeItemIds:
    snap.preservedNewChargeItemIds.length > 0 ? snap.preservedNewChargeItemIds : undefined,
});

/**
 * 退费成功文案：自费半退再结 / 医保半退仅全退须再点重收 / 普通全退。
 */
const resolveRefundSuccessMessage = (
  res: Awaited<ReturnType<typeof httpExecuteOutpatientBillRefundByPayment>>,
) => {
  if (res.needManualRecharge) {
    return '医保半退：全退已完成。请再点「重收」完成自动重开与读卡收费';
  }
  if (res.halfRefundExecuted) {
    return '退费已完成（含保留项再结算）';
  }
  return '退费已完成';
};

/** 退费成功后的列表刷新与引导 */
const finalizeRefundSuccess = async (
  res: Awaited<ReturnType<typeof httpExecuteOutpatientBillRefundByPayment>>,
  originalPaymentId?: string,
) => {
  if (res.success) {
    ElMessage.success(resolveRefundSuccessMessage(res));
    // 医保半退：弹窗强调第二步款台点「重收」（系统自动重开+读卡收费），禁止医生手开。
    if (res.needManualRecharge) {
      await ElMessageBox.alert(
        '本笔仅完成医保全退（含冲正）。请在本页已退费明细中点「重收」：系统自动重开保留项并读卡预结算收费；不退药的整行保留会自动再发。若暂不重收，本笔即等同一次退费。',
        '医保半退 · 请继续重收',
        { confirmButtonText: '知道了', type: 'warning' },
      );
    }
  }
  if (originalPaymentId) {
    clearCachedClientRefundResult(originalPaymentId);
  }
  settlementVisible.value = false;
  settlementSnapshot.value = null;
  if (queueTabCode.value === QUEUE_TAB.PENDING) {
    queueTabCode.value = QUEUE_TAB.SETTLED;
  }
  await loadRefundQueue();
  await loadExecutionDetailForSelectedEncounter(QUEUE_TAB.SETTLED);
};

/** 已退费页签中待「重收」的医保半退支付组（第一步已完成） */
const pendingRechargePaymentGroup = computed(() => {
  if (!halfRefundEnabled || !isSettledDetailView.value) {
    return null;
  }
  for (const group of paymentGroups.value) {
    if (group.pendingHalfRefundRecharge && group.paymentId) {
      return group;
    }
  }
  return null;
});

const {
  handleConfirmRechargeSettlement,
  handleHalfRefundRecharge: runHalfRefundRechargeSettle,
  rechargeConfirmLoading,
  rechargeInsuranceBalc,
  rechargeLoading,
  rechargeLockedChargeItemIds,
  rechargePaymentDetailRows,
  rechargePreSettleSnapshot,
  rechargeProgressActiveIndex,
  rechargeProgressDetail,
  rechargeProgressSteps,
  rechargeProgressTitle,
  rechargeProgressVisible,
  rechargeScanCode,
  rechargeScanStatusText,
  rechargeSettlementVisible,
} = useHalfRefundRechargeSettle({
  currentQueueRow,
  detailAuditDialogRef,
  loadAfterSuccess: async () => {
    await loadRefundQueue();
    await loadExecutionDetailForSelectedEncounter(QUEUE_TAB.SETTLED);
  },
  payChannelOptions,
  refreshUnionPayCapabilities,
  scanPayEnabled,
  selectedEncounterId,
});

/** 重收确认窗费用分摊（与收费窗同源字段） */
const rechargeInsuranceBreakdown = computed(() => {
  const snap = rechargePreSettleSnapshot.value;
  if (!snap?.insurancePreSettled) {
    return [];
  }
  return [
    { key: 'fundPay', label: '基金支付合计', value: Number(snap.ybFundPaySumamt ?? 0) },
    { key: 'poolingPay', label: '基本医保统筹', value: Number(snap.ybHifpPay ?? 0) },
    { key: 'accountPay', label: '医保个账', value: Number(snap.ybAcctPay ?? 0) },
    { key: 'cashPay', label: '个人现金', value: Number(snap.ybPsnCashPay ?? 0) },
    { key: 'finalReceivable', label: '个人现金（待收）', value: Number(snap.displayAmount ?? 0) },
  ];
});

/**
 * 医保半退第二步：先自动重开签发，再读卡预结算弹窗 → 确认收费（卡密短时效）。
 */
const handleHalfRefundRecharge = async () => {
  const group = pendingRechargePaymentGroup.value;
  if (!group?.paymentId) {
    ElMessage.warning('当前没有待重收的医保半退支付');
    return;
  }
  try {
    await ElMessageBox.confirm(
      '将先自动重开并签发待收，完成后再读卡预结算（卡密/展码有短时效，请在提示读卡时再刷卡或展码）。确认收费后不退药的整行保留会自动再发。',
      '医保半退 · 重收',
      { type: 'warning', confirmButtonText: '开始重收', cancelButtonText: '取消' },
    );
  } catch {
    return;
  }
  await runHalfRefundRechargeSettle({
    insuranceContractId: group.insuranceContractId,
    originalPaymentId: group.paymentId,
  });
};

const handleConfirmRefund = async () => {
  const snap = settlementSnapshot.value;
  const eid = selectedEncounterId.value;
  if (!snap || !eid) {
    return;
  }
  confirmRefundLoading.value = true;
  const isHalf = Boolean(snap.halfRefundOnPayment && halfRefundEnabled);
  // 医保半退：进度只示意全退；判定与后端 hadInsuranceSettlement 同源（收费窗读卡重收）。
  const isInsuranceHalf = isHalf && Boolean(snap.hadInsuranceSettlement);
  let progressSteps: ChargeProgressStep[];
  if (isInsuranceHalf) {
    progressSteps = [
      { key: 'external', label: '第三方/原路校验' },
      { key: 'full-refund', label: '医保冲正+整单全退' },
      { key: 'complete', label: '全退收口' },
    ];
  } else if (isHalf) {
    progressSteps = [
      { key: 'external', label: '第三方/原路校验' },
      { key: 'full-refund', label: '整单全退（院内）' },
      { key: 'reopen', label: '系统自动重开保留项' },
      { key: 'recharge', label: '保留项再收费' },
      { key: 'complete', label: '收口完成' },
    ];
  } else {
    progressSteps = [
      { key: 'external', label: '第三方/原路校验' },
      { key: 'refund', label: '整单退费（院内）' },
      { key: 'complete', label: '收口完成' },
    ];
  }
  let progressTitle = '退费处理中';
  let progressHint = '请勿关闭窗口或重复点击；院内失败将整笔回滚。';
  if (isInsuranceHalf) {
    progressTitle = '医保半退 · 全退办理中';
    progressHint =
      '本步仅做医保冲正与全退；完成后请再点「重收」自动重开并读卡收费。院内失败将整笔回滚。';
  } else if (isHalf) {
    progressTitle = '半退办理中';
    progressHint =
      '半退步骤较多，请耐心等待；院内任一步失败将整笔回滚，请勿关闭或重复点击。';
  }
  openRefundProgress(progressTitle, progressSteps, progressHint, '正在准备…');
  let clientRefundResult: Awaited<ReturnType<typeof submitScanRefund>> | undefined;
  try {
    await runWorkInjuryRefundReverse({
      encounterId: eid,
      originalPaymentId: snap.originalPaymentId,
    });

    try {
      // 银联 Win 按渠道患者实付（paidAmtFen??txnAmtFen）；医院冲账仍按原下单，selfPayAmount 仅无 BPC 时兜底提示
      clientRefundResult =
        (await submitScanRefund({
          originalPaymentId: snap.originalPaymentId,
          originalPayChannelCodes: snap.originalPayChannelCodes,
          refundAmountYuan: snap.selfPayAmount,
        })) ?? undefined;
    } catch (error) {
      const message = error instanceof Error ? error.message : '退费前银联校验失败，请稍后重试';
      ElMessage.error(message);
      return;
    }

    refundProgressActiveIndex.value = Math.min(1, progressSteps.length - 1);
    if (isInsuranceHalf) {
      refundProgressDetail.value = '院内处理中：医保冲正 → 整单全退（不含重开再收）…';
    } else if (isHalf) {
      refundProgressDetail.value =
        '院内处理中：全退 → 自动重开 → 再收费（同一事务，失败全回滚）…';
    } else {
      refundProgressDetail.value = '院内整单退费处理中…';
    }

    const refundBody = {
      ...buildRefundRequest(snap, eid),
      ...(clientRefundResult ? { clientRefundResult } : {}),
    };
    const res = await httpExecuteOutpatientBillRefundByPayment(refundBody);
    let finishLabel = '退费完成';
    if (res.needManualRecharge) {
      finishLabel = '全退完成（请再点「重收」）';
    } else if (res.halfRefundExecuted) {
      finishLabel = '半退完成（已全退并重收保留项）';
    }
    await finishRefundProgress(finishLabel);
    await finalizeRefundSuccess(res, snap.originalPaymentId);
  } catch (error: unknown) {
    closeRefundProgress();
    const message = error instanceof Error ? error.message : '退费失败';
    if (clientRefundResult) {
      ElMessage.error(
        `${message}。银联扫码段可能已退成功，请勿重复人工退货；请直接再次点「确认退费」完成本院收口。`,
      );
    } else {
      ElMessage.error(
        isHalf
          ? `${message}（院内半退已整笔回滚，可核对后重试）`
          : message,
      );
    }
  } finally {
    confirmRefundLoading.value = false;
    if (refundProgressVisible.value) {
      closeRefundProgress();
    }
  }
};

onMounted(() => {
  void (async () => {
    try {
      const init = await httpLoadOutpatientRefundPageInit({});
      payChannelOptions.value = optionDtosToPayChannelOptions(init.paymentChannelOptions);
    } catch {
      payChannelOptions.value = [...OUTPATIENT_CHARGE_PAY_CHANNEL_OPTIONS];
    }
    await refreshUnionPayCapabilities();
    await loadRefundQueue();
  })();
});
</script>

<template>
  <div class="flex h-full min-h-0 flex-col overflow-hidden">
    <StationTriPaneLayout
      :show-right="false"
      :show-footer="false"
      class="charge-outpatient-workbench min-h-0 flex-1"
      left-track="minmax(300px, 320px)"
      left-track-lg="minmax(312px, 328px)"
      center-track="minmax(0, 1fr)"
    >
      <template #left>
        <div class="charge-queue-pane flex h-full min-h-0 flex-col overflow-hidden">
          <div class="charge-queue-head shrink-0">
            <SectionTitle title="待退费患者" />
            <div class="charge-queue-query">
              <SelectFuzzyInput v-model="keyword" placeholder="姓名 / 业务号" full-width />
              <ElRadioGroup v-model="queueTabCode" class="charge-queue-query__status">
                <ElRadio :value="QUEUE_TAB.ALL">全部</ElRadio>
                <ElRadio :value="QUEUE_TAB.PENDING">待退费</ElRadio>
                <ElRadio :value="QUEUE_TAB.SETTLED">已退费</ElRadio>
              </ElRadioGroup>
              <div class="charge-queue-query__date-row">
                <ElDatePicker
                  v-model="dateRange"
                  type="daterange"
                  value-format="YYYY-MM-DD"
                  format="MM-DD"
                  start-placeholder="开始"
                  end-placeholder="结束"
                  unlink-panels
                  :clearable="false"
                  class="charge-queue-query__date"
                  :shortcuts="dateRangeShortcuts"
                />
                <ElButton
                  type="default"
                  title="刷新患者列表"
                  :loading="queueLoading"
                  @click="handlePatientQueueRefresh"
                >
                  <RotateCw class="h-4 w-4" />
                </ElButton>
              </div>
            </div>
          </div>
          <div class="charge-patient-scroll min-h-0 flex-1 overflow-y-auto">
            <template v-if="queueRecords.length === 0">
              <div class="py-8 text-center text-sm text-[var(--el-text-color-placeholder)]">
                暂无就诊记录
              </div>
            </template>
            <BillingPatientCard
              v-for="row in queueRecords"
              :key="row.encounterId"
              :patient="mapToBillingPatientCard(row)"
              :selected="row.encounterId === selectedEncounterId"
              @select="handleChoosePatient"
            />
          </div>
          <div class="charge-queue-pager shrink-0">
            <ElPagination
              v-model:current-page="queuePager.pageNo"
              v-model:page-size="queuePager.pageSize"
              :disabled="queueLoading"
              :pager-count="5"
              :total="queueTotal"
              layout="total, prev, pager, next"
              @current-change="handleQueuePageChange"
            />
          </div>
        </div>
      </template>

      <template #center>
        <div class="charge-center-pane flex h-full min-h-0 flex-col overflow-hidden">
          <div class="charge-center-patient-strip">
            <span class="charge-center-patient-strip__name">
              {{ currentQueueRow?.patientName || '—' }}
            </span>
            <span class="charge-center-patient-strip__meta">
              {{ queueGenderDisplay(currentQueueRow) }}
              <template v-if="currentQueueRow?.ageText">
                · {{ currentQueueRow.ageText }}
              </template>
            </span>
            <span
              v-if="currentQueueRow?.contractDisplay?.trim()"
              class="charge-center-patient-strip__chip"
            >
              {{ currentQueueRow.contractDisplay.trim() }}
            </span>
            <InsutypeCashierTag :insutype="currentQueueRow?.insutype" />
            <span class="charge-center-patient-strip__meta">
              业务号
              <b>{{ currentQueueRow?.encounterBusNo || '—' }}</b>
            </span>
            <span class="charge-center-patient-strip__meta">
              {{ currentQueueRow?.organizationName || '—' }} ·
              {{ currentQueueRow?.doctorName || '—' }}
            </span>
            <span
              v-if="refundPatientFeeSummary"
              class="charge-center-patient-strip__meta"
            >
              待退
              <b>¥{{ formatMoney(refundPatientFeeSummary.pendingRefundAmount) }}</b>
              · 已退
              <b>¥{{ formatMoney(refundPatientFeeSummary.refundedAmount) }}</b>
            </span>
          </div>
          <div class="charge-refund-main min-h-0 flex flex-1 flex-col">
            <ElTabs
              v-if="halfRefundEnabled"
              v-model="refundWorkMode"
              class="outpatient-refund-work-tabs shrink-0"
            >
              <ElTabPane label="全退办理" name="FULL" />
              <ElTabPane label="半退办理" name="HALF" />
            </ElTabs>

            <ElAlert
              v-if="workModeEmptyHint"
              class="charge-refund-mode-hint shrink-0"
              type="info"
              :closable="false"
              show-icon
              :title="workModeEmptyHint"
            />

            <div class="charge-pending-table-bar">
              <span class="charge-pending-table-bar__hint">
                <template v-if="isSettledDetailView">已退费明细只读</template>
                <template v-else-if="selectedDetailRows.length > 0">
                  已选 {{ selectedPaymentGroupCount }} 笔原支付 ·
                  {{ selectedDetailRows.length }} 项
                </template>
                <template v-else>未勾选，请勾选拟退原支付单</template>
              </span>
              <div class="charge-pending-table-bar__acts">
                <ElButton
                  v-if="pendingRechargePaymentGroup"
                  :loading="rechargeLoading"
                  @click="handleHalfRefundRecharge"
                >
                  重收
                </ElButton>
                <ElButton
                  type="primary"
                  :disabled="
                    isSettledDetailView ||
                    !selectedEncounterId ||
                    selectedDetailRows.length === 0
                  "
                  :loading="openSettlementLoading"
                  @click="handleOpenSettlement"
                >
                  确认退费
                </ElButton>
              </div>
            </div>

            <div
              class="charge-refund-detail-stack"
              :class="
                refundWorkMode === 'HALF' && halfRefundEnabled ? 'is-half' : 'is-full'
              "
            >
              <!-- 半退：拟退 / 待重收按内容高度上下排，不均分撑空 -->
              <template v-if="refundWorkMode === 'HALF' && halfRefundEnabled">
                <div class="charge-refund-detail-block">
                  <div class="charge-refund-detail-block__hd">
                    <SectionTitle :title="halfRefundRefundingSectionTitle" />
                  </div>
                  <div class="charge-pending-table">
                    <L2ListShell :show-pagination="false">
                      <ElTable
                        :key="`${selectedEncounterId || 'no-encounter'}-refunding`"
                        ref="detailTableRef"
                        v-loading="tableLoading"
                        border
                        stripe
                        row-key="rowKey"
                        :data="refundingDetailRows"
                        :span-method="handleRefundDetailSpanMethod"
                        :header-cell-style="{
                          background: '#f5f7fa',
                          color: 'var(--el-text-color-primary)',
                          fontWeight: '600',
                          fontSize: '14px',
                          borderColor: '#b0b5bf',
                        }"
                        :cell-style="{
                          borderColor: '#b0b5bf',
                          color: 'var(--el-text-color-primary)',
                          fontSize: '14px',
                        }"
                        @selection-change="handleDetailSelectionChange"
                      >
                        <ElTableColumn
                          type="selection"
                          width="48"
                          align="center"
                          :selectable="detailRowSelectionSelectable"
                        />
                        <ElTableColumn
                          prop="paymentBusNo"
                          label="原支付单号"
                          min-width="140"
                          align="center"
                          header-align="center"
                          show-overflow-tooltip
                        >
                          <template #default="{ row }">
                            {{ dashText(row.paymentBusNo) }}
                          </template>
                        </ElTableColumn>
                        <ElTableColumn
                          prop="itemDisplayName"
                          label="收费项目"
                          min-width="160"
                          align="left"
                          header-align="left"
                          show-overflow-tooltip
                        >
                          <template #default="{ row }">
                            {{ dashText(row.itemDisplayName) }}
                          </template>
                        </ElTableColumn>
                        <ElTableColumn
                          prop="quantityValue"
                          label="数量"
                          width="72"
                          align="right"
                          header-align="right"
                          show-overflow-tooltip
                        >
                          <template #default="{ row }">
                            {{
                              formatQuantityDisplay(
                                row.quantityValue,
                                row.quantityUnit,
                              )
                            }}
                          </template>
                        </ElTableColumn>
                        <ElTableColumn
                          label="单价"
                          width="96"
                          align="right"
                          header-align="right"
                        >
                          <template #default="{ row }">
                            {{ formatLineUnitPrice(row) }}
                          </template>
                        </ElTableColumn>
                        <ElTableColumn
                          prop="chargeItemStatusEnum"
                          label="状态"
                          width="96"
                          align="center"
                          header-align="center"
                        >
                          <template #default="{ row }">
                            <template
                              v-for="st in [refundLineStatusTag(row)]"
                              :key="`${row.rowKey}-${st.label}`"
                            >
                              <ElTag effect="plain" :type="st.tagType">
                                {{ st.label }}
                              </ElTag>
                            </template>
                          </template>
                        </ElTableColumn>
                        <ElTableColumn
                          prop="originalPayChannelDisplayText"
                          label="支付方式"
                          min-width="120"
                          align="center"
                          header-align="center"
                          show-overflow-tooltip
                        >
                          <template #default="{ row }">
                            {{ dashText(row.originalPayChannelDisplayText) }}
                          </template>
                        </ElTableColumn>
                        <ElTableColumn
                          prop="lineTotalAmount"
                          label="金额"
                          width="110"
                          align="right"
                          header-align="right"
                        >
                          <template #default="{ row }">
                            ¥{{ formatMoney(row.lineTotalAmount) }}
                          </template>
                        </ElTableColumn>
                        <ElTableColumn
                          prop="requestingDoctorName"
                          label="申请医生"
                          min-width="110"
                          align="center"
                          header-align="center"
                          show-overflow-tooltip
                        >
                          <template #default="{ row }">
                            {{ dashText(row.requestingDoctorName) }}
                          </template>
                        </ElTableColumn>
                        <ElTableColumn
                          prop="collectorName"
                          label="收费人"
                          min-width="110"
                          align="center"
                          header-align="center"
                          show-overflow-tooltip
                        >
                          <template #default="{ row }">
                            {{ dashText(row.collectorName) }}
                          </template>
                        </ElTableColumn>
                      </ElTable>
                    </L2ListShell>
                  </div>
                </div>

                <div class="charge-refund-detail-block">
                  <div class="charge-refund-detail-block__hd">
                    <SectionTitle :title="halfRefundRechargeSectionTitle" />
                  </div>
                  <div class="charge-pending-table">
                    <L2ListShell :show-pagination="false">
                      <ElTable
                        :key="`${selectedEncounterId || 'no-encounter'}-recharge`"
                        v-loading="tableLoading"
                        border
                        stripe
                        row-key="rowKey"
                        :data="rechargeDetailRows"
                        :span-method="handleRefundDetailSpanMethod"
                        :header-cell-style="{
                          background: '#f5f7fa',
                          color: 'var(--el-text-color-primary)',
                          fontWeight: '600',
                          fontSize: '14px',
                          borderColor: '#b0b5bf',
                        }"
                        :cell-style="{
                          borderColor: '#b0b5bf',
                          color: 'var(--el-text-color-primary)',
                          fontSize: '14px',
                        }"
                      >
                        <!-- 与拟退表勾选列同宽占位，保证上下列对齐 -->
                        <ElTableColumn width="48" align="center" label=" " />
                        <ElTableColumn
                          prop="paymentBusNo"
                          label="原支付单号"
                          min-width="140"
                          align="center"
                          header-align="center"
                          show-overflow-tooltip
                        >
                          <template #default="{ row }">
                            {{ dashText(row.paymentBusNo) }}
                          </template>
                        </ElTableColumn>
                        <ElTableColumn
                          prop="itemDisplayName"
                          label="收费项目"
                          min-width="160"
                          align="left"
                          header-align="left"
                          show-overflow-tooltip
                        >
                          <template #default="{ row }">
                            {{ dashText(row.itemDisplayName) }}
                          </template>
                        </ElTableColumn>
                        <ElTableColumn
                          prop="quantityValue"
                          label="数量"
                          width="72"
                          align="right"
                          header-align="right"
                          show-overflow-tooltip
                        >
                          <template #default="{ row }">
                            {{
                              formatQuantityDisplay(
                                row.quantityValue,
                                row.quantityUnit,
                              )
                            }}
                          </template>
                        </ElTableColumn>
                        <ElTableColumn
                          label="单价"
                          width="96"
                          align="right"
                          header-align="right"
                        >
                          <template #default="{ row }">
                            {{ formatLineUnitPrice(row) }}
                          </template>
                        </ElTableColumn>
                        <ElTableColumn
                          prop="chargeItemStatusEnum"
                          label="状态"
                          width="96"
                          align="center"
                          header-align="center"
                        >
                          <template #default="{ row }">
                            <template
                              v-for="st in [refundLineStatusTag(row)]"
                              :key="`${row.rowKey}-${st.label}`"
                            >
                              <ElTag effect="plain" :type="st.tagType">
                                {{ st.label }}
                              </ElTag>
                            </template>
                          </template>
                        </ElTableColumn>
                        <ElTableColumn
                          prop="originalPayChannelDisplayText"
                          label="支付方式"
                          min-width="120"
                          align="center"
                          header-align="center"
                          show-overflow-tooltip
                        >
                          <template #default="{ row }">
                            {{ dashText(row.originalPayChannelDisplayText) }}
                          </template>
                        </ElTableColumn>
                        <ElTableColumn
                          prop="lineTotalAmount"
                          label="金额"
                          width="110"
                          align="right"
                          header-align="right"
                        >
                          <template #default="{ row }">
                            ¥{{ formatMoney(row.lineTotalAmount) }}
                          </template>
                        </ElTableColumn>
                        <ElTableColumn
                          prop="requestingDoctorName"
                          label="申请医生"
                          min-width="110"
                          align="center"
                          header-align="center"
                          show-overflow-tooltip
                        >
                          <template #default="{ row }">
                            {{ dashText(row.requestingDoctorName) }}
                          </template>
                        </ElTableColumn>
                        <ElTableColumn
                          prop="collectorName"
                          label="收费人"
                          min-width="110"
                          align="center"
                          header-align="center"
                          show-overflow-tooltip
                        >
                          <template #default="{ row }">
                            {{ dashText(row.collectorName) }}
                          </template>
                        </ElTableColumn>
                      </ElTable>
                    </L2ListShell>
                  </div>
                </div>
              </template>

              <div v-else class="charge-refund-detail-block">
                <div class="charge-pending-table">
                  <L2ListShell :show-pagination="false">
                    <ElTable
                      :key="selectedEncounterId || 'no-encounter'"
                      ref="detailTableRef"
                      v-loading="tableLoading"
                      class="h-full"
                      height="100%"
                      border
                      stripe
                      row-key="rowKey"
                      :data="refundingDetailRows"
                      :span-method="handleRefundDetailSpanMethod"
                      :header-cell-style="{
                        background: '#f5f7fa',
                        color: 'var(--el-text-color-primary)',
                        fontWeight: '600',
                        fontSize: '14px',
                        borderColor: '#b0b5bf',
                      }"
                      :cell-style="{
                        borderColor: '#b0b5bf',
                        color: 'var(--el-text-color-primary)',
                        fontSize: '14px',
                      }"
                      @selection-change="handleDetailSelectionChange"
                    >
                      <ElTableColumn
                        type="selection"
                        width="48"
                        align="center"
                        :selectable="detailRowSelectionSelectable"
                      />
                      <ElTableColumn
                        prop="paymentBusNo"
                        label="原支付单号"
                        min-width="140"
                        align="center"
                        header-align="center"
                        show-overflow-tooltip
                      >
                        <template #default="{ row }">
                          {{ dashText(row.paymentBusNo) }}
                        </template>
                      </ElTableColumn>
                      <ElTableColumn
                        prop="itemDisplayName"
                        label="收费项目"
                        min-width="160"
                        align="left"
                        header-align="left"
                        show-overflow-tooltip
                      >
                        <template #default="{ row }">
                          {{ dashText(row.itemDisplayName) }}
                        </template>
                      </ElTableColumn>
                      <ElTableColumn
                        prop="quantityValue"
                        label="数量"
                        width="72"
                        align="right"
                        header-align="right"
                        show-overflow-tooltip
                      >
                        <template #default="{ row }">
                          {{
                            formatQuantityDisplay(
                              row.quantityValue,
                              row.quantityUnit,
                            )
                          }}
                        </template>
                      </ElTableColumn>
                      <ElTableColumn
                        label="单价"
                        width="96"
                        align="right"
                        header-align="right"
                      >
                        <template #default="{ row }">
                          {{ formatLineUnitPrice(row) }}
                        </template>
                      </ElTableColumn>
                      <ElTableColumn
                        prop="chargeItemStatusEnum"
                        label="状态"
                        width="96"
                        align="center"
                        header-align="center"
                      >
                        <template #default="{ row }">
                          <template
                            v-for="st in [refundLineStatusTag(row)]"
                            :key="`${row.rowKey}-${st.label}`"
                          >
                            <ElTag effect="plain" :type="st.tagType">
                              {{ st.label }}
                            </ElTag>
                          </template>
                        </template>
                      </ElTableColumn>
                      <ElTableColumn
                        prop="originalPayChannelDisplayText"
                        label="支付方式"
                        min-width="120"
                        align="center"
                        header-align="center"
                        show-overflow-tooltip
                      >
                        <template #default="{ row }">
                          {{ dashText(row.originalPayChannelDisplayText) }}
                        </template>
                      </ElTableColumn>
                      <ElTableColumn
                        prop="lineTotalAmount"
                        label="金额"
                        width="110"
                        align="right"
                        header-align="right"
                      >
                        <template #default="{ row }">
                          ¥{{ formatMoney(row.lineTotalAmount) }}
                        </template>
                      </ElTableColumn>
                      <ElTableColumn
                        prop="requestingDoctorName"
                        label="申请医生"
                        min-width="110"
                        align="center"
                        header-align="center"
                        show-overflow-tooltip
                      >
                        <template #default="{ row }">
                          {{ dashText(row.requestingDoctorName) }}
                        </template>
                      </ElTableColumn>
                      <ElTableColumn
                        prop="collectorName"
                        label="收费人"
                        min-width="110"
                        align="center"
                        header-align="center"
                        show-overflow-tooltip
                      >
                        <template #default="{ row }">
                          {{ dashText(row.collectorName) }}
                        </template>
                      </ElTableColumn>
                    </ElTable>
                  </L2ListShell>
                </div>
              </div>
            </div>

            <!-- 列表下方横向合计（不跟收费右栏） -->
            <div class="charge-refund-footer" aria-label="退费合计">
              <template v-if="refundWorkMode === 'HALF' && halfRefundEnabled">
                <div class="charge-refund-footer__item">
                  <span>{{ isSettledDetailView ? '已办原支付' : '已选原支付' }}</span>
                  <b>{{ halfFooterPaymentCount }} 笔</b>
                </div>
                <div class="charge-refund-footer__item">
                  <span>全退合计</span>
                  <b>¥{{ formatMoney(halfFooterFullRefundSum) }}</b>
                </div>
                <div
                  v-if="halfFooterRechargeCount > 0"
                  class="charge-refund-footer__item"
                >
                  <span>{{ isSettledDetailView ? '已重收' : '重收合计' }}</span>
                  <b>
                    {{ halfFooterRechargeCount }} 项 · ¥{{
                      formatMoney(halfFooterRechargeSum)
                    }}
                  </b>
                </div>
                <div
                  v-if="halfFooterRechargeCount > 0"
                  class="charge-refund-footer__item is-recv"
                >
                  <span>净退</span>
                  <strong>¥{{ formatMoney(halfFooterNetRefundSum) }}</strong>
                </div>
                <div v-else class="charge-refund-footer__item is-recv">
                  <span>{{ isSettledDetailView ? '已退合计' : '拟退合计' }}</span>
                  <strong>
                    {{ halfRefundFooterScope.refundingRows.length }} 项 · ¥{{
                      formatMoney(halfFooterRefundingSum)
                    }}
                  </strong>
                </div>
                <p
                  v-if="halfFooterRechargeCount > 0"
                  class="charge-refund-footer__formula"
                >
                  净退 = 全退 − 重收
                </p>
              </template>
              <template v-else>
                <div class="charge-refund-footer__item">
                  <span>已选原支付</span>
                  <b>{{ selectedPaymentGroupCount }} 笔</b>
                </div>
                <div class="charge-refund-footer__item">
                  <span>已选项目</span>
                  <b>{{ selectedDetailRows.length }} 项</b>
                </div>
                <div class="charge-refund-footer__item is-recv">
                  <span>拟退合计</span>
                  <strong>¥{{ formatMoney(selectedRefundingSum) }}</strong>
                </div>
                <p
                  v-if="selectedDetailRows.length > 0"
                  class="charge-refund-footer__formula"
                >
                  须整单退费，实退以原支付应退金额为准
                </p>
              </template>
            </div>
          </div>
        </div>
      </template>
    </StationTriPaneLayout>

    <ChargeSettlementDialog
      v-model="settlementVisible"
      dialog-title="确认退费"
      primary-button-text="确认退费"
      :project-table-title="
        settlementSnapshot?.halfRefundOnPayment && halfRefundEnabled ? '拟退项目' : '退费项目'
      "
      :secondary-project-table-title="'待重收项目'"
      :receivable-amount-label="settlementReceivableAmountLabel"
      :show-pay-channel="false"
      :loading="confirmRefundLoading"
      :display-amount="settlementSnapshot?.displayAmount ?? 0"
      :insurance-breakdown-items="settlementInsuranceBreakdown"
      :summary-insurance-amount="settlementSummaryInsurance"
      :summary-insurance-label="'应退'"
      :summary-self-pay-amount="settlementSummarySelfPay"
      :summary-self-pay-label="
        settlementSnapshot?.halfRefundOnPayment && halfRefundEnabled ? '需重收' : '自费金额'
      "
      :refund-channel-items="settlementRefundChannelItems"
      :previews="settlementSnapshot?.previews ?? []"
      :secondary-previews="
        settlementSnapshot?.halfRefundOnPayment && halfRefundEnabled
          ? (settlementSnapshot?.rechargePreviews ?? [])
          : []
      "
      :selected-charge-count="settlementSnapshot?.refundingChargeItemIds.length ?? 0"
      @confirm-charge="handleConfirmRefund"
    />

    <!-- 医保半退重收：与门诊收费同构的确认收费弹窗（读卡预结算后打开） -->
    <ChargeSettlementDialog
      v-model="rechargeSettlementVisible"
      v-model:payment-detail-rows="rechargePaymentDetailRows"
      v-model:scan-code="rechargeScanCode"
      dialog-title="确认重收"
      primary-button-text="确认收费"
      project-table-title="重收项目"
      :loading="rechargeConfirmLoading"
      :display-amount="rechargePreSettleSnapshot?.displayAmount ?? 0"
      :insurance-account-balance="rechargeInsuranceBalc"
      :insurance-breakdown-items="rechargeInsuranceBreakdown"
      :insurance-groups="rechargePreSettleSnapshot?.insuranceGroups ?? []"
      :previews="rechargePreSettleSnapshot?.previews ?? []"
      :selected-charge-count="rechargeLockedChargeItemIds.length"
      :summary-insurance-amount="Number(rechargePreSettleSnapshot?.ybMedfeeSumamt ?? 0)"
      :summary-self-pay-amount="
        Number(rechargePreSettleSnapshot?.selfPayRollup?.totalAmount ?? 0)
      "
      :pay-channel-options="payChannelOptions"
      :scan-pay-enabled="scanPayEnabled"
      :scan-status-text="rechargeScanStatusText"
      :show-pay-channel="true"
      @confirm-charge="handleConfirmRechargeSettlement"
    />

    <ChargeProgressDialog
      v-model="refundProgressVisible"
      :title="refundProgressTitle"
      :steps="refundProgressSteps"
      :active-index="refundProgressActiveIndex"
      :detail="refundProgressDetail"
      :hint="refundProgressHint"
    />

    <ChargeProgressDialog
      v-model="rechargeProgressVisible"
      :title="rechargeProgressTitle"
      :steps="rechargeProgressSteps"
      :active-index="rechargeProgressActiveIndex"
      :detail="rechargeProgressDetail"
      hint="请勿关闭窗口或重复点击。"
    />

    <DetailAuditRemindDialog ref="detailAuditDialogRef" warn-type="1" />
  </div>
</template>

<style scoped>
/* 办理模式仅作页签切换，不占面板内容区 */
.outpatient-refund-work-tabs {
  margin-bottom: 8px;
}
.outpatient-refund-work-tabs :deep(.el-tabs__header) {
  margin-bottom: 0;
  padding: 0 16px;
}
.outpatient-refund-work-tabs :deep(.el-tabs__content) {
  display: none;
}
.outpatient-refund-work-tabs :deep(.el-tabs__nav-wrap::after) {
  height: 1px;
}
</style>
