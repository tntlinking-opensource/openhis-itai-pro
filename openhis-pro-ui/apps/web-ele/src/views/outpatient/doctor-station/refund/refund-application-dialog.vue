<script setup lang="ts">
import type { RefundableChargeLineItemDto } from '#/api/doctor-station/refund-application.types';

import { computed, nextTick, ref } from 'vue';

import {
  ElButton,
  ElCheckbox,
  ElDialog,
  ElInputNumber,
  ElMessage,
  ElMessageBox,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import {
  httpCancelOutpatientRefundApplication,
  httpListRefundableChargeLinesForEncounter,
  httpSubmitOutpatientRefundApplication,
  httpVerifyConsumableExecutionBeforeRefund,
} from '#/api/doctor-station/refund-application.http';
import { useRequest } from '#/hooks/use-request';
import { decimalSub } from '#/utils/format/decimal-util';
import { formatMoneyDisplay, sumMoneyThenSettle } from '#/utils/format/money-scale';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { OUTPATIENT_HALF_REFUND_ENABLED } from '#/views/outpatient/charge/refund/half-refund-feature.config';

defineOptions({ name: 'DoctorStationRefundApplicationDialog' });

/** 产品半退开关（院点 override 为 false） */
const halfRefundEnabled = OUTPATIENT_HALF_REFUND_ENABLED;

/** 收费明细状态 code（与后端 ChargeItemStatus 一致，禁止用文案分支） */
const CHARGE_STATUS_SETTLED = 'SETTLED';
const CHARGE_STATUS_REFUNDING = 'REFUNDING';

/** 选中支付单操作模式：申请 / 撤销 / 混选非法 */
type SelectionActionMode = 'apply' | 'cancel' | 'mixed' | 'empty';

const props = withDefaults(
  defineProps<{
    encounterId?: string;
    modelValue: boolean;
    patientName?: string;
  }>(),
  {
    encounterId: '',
    patientName: '',
  },
);

const emit = defineEmits<{
  submitted: [];
  'update:modelValue': [value: boolean];
}>();

/** 表格行：按原支付分组；半退开启时行级拟退勾选 + 拟退数量 */
type RefundTableRow = RefundableChargeLineItemDto & {
  isFirstLineInPaymentGroup: boolean;
  paymentGroupLineCount: number;
  /** 半退：本行是否拟退（false=整行保留重开） */
  lineRefundChecked: boolean;
  /** 半退：拟退数量；空/未改按原量 */
  refundQuantityInput: null | number;
};

/** 勾选列 + 支付单号列按 paymentId 纵向合并 */
const PAYMENT_GROUP_MERGE_COL_COUNT = 2;

const tableRef = ref<InstanceType<typeof ElTable> | null>(null);
const tableRows = ref<RefundTableRow[]>([]);
/** 表格多选：按支付单整组拟退/拟撤，不支持组内半退/半取消 */
const selectedRows = ref<RefundTableRow[]>([]);
/** 程序同步勾选时跳过 selection-change，避免递归 */
const syncingSelection = ref(false);

const listRequest = useRequest(httpListRefundableChargeLinesForEncounter, { manual: true });
const verifyRequest = useRequest(httpVerifyConsumableExecutionBeforeRefund, {
  manual: true,
  showErrorMessage: false,
});
const submitRequest = useRequest(httpSubmitOutpatientRefundApplication, { manual: true });
const cancelRequest = useRequest(httpCancelOutpatientRefundApplication, { manual: true });

const listLoading = computed(() => listRequest.loading.value);
const submitLoading = computed(
  () => submitRequest.loading.value || verifyRequest.loading.value || cancelRequest.loading.value,
);

/** 规范化收费状态 code */
function normalizeChargeStatus(status: null | string | undefined): string {
  return String(status ?? '')
    .trim()
    .toUpperCase();
}

/**
 * 判断支付单是否已有在途退费申请（组内任一行退款中）。
 * 半退后保留行仍为已结算，不能再当「可申请」混判。
 *
 * @param paymentId 原支付主键
 */
function paymentHasActiveRefund(paymentId: string): boolean {
  // 扫同支付组：任一 REFUNDING 即视为在途申请
  for (const row of tableRows.value) {
    if (row.paymentId !== paymentId) {
      continue;
    }
    if (normalizeChargeStatus(row.chargeItemStatusEnum) === CHARGE_STATUS_REFUNDING) {
      return true;
    }
  }
  return false;
}

/**
 * 按支付单判定操作语义：含退款中→整单只能撤销；仅已结算→可申请。
 *
 * @param paymentId 原支付主键
 */
function resolvePaymentActionKind(paymentId: string): 'apply' | 'cancel' | 'mixed' {
  if (paymentHasActiveRefund(paymentId)) {
    return 'cancel';
  }
  const groupRows = tableRows.value.filter((row) => row.paymentId === paymentId);
  // 组内须均为已结算才可申请；其它状态视为非法
  for (const row of groupRows) {
    const status = normalizeChargeStatus(row.chargeItemStatusEnum);
    if (status !== CHARGE_STATUS_SETTLED) {
      return 'mixed';
    }
  }
  return 'apply';
}

/**
 * 根据已选支付单判定操作模式。
 * 同支付半退后「已结算保留 + 退款中拟退」视为可撤销，不是混选；
 * 混选仅指不同支付单分别属申请/撤销两类。
 *
 * @param rows 已选表格行
 */
function resolveSelectionActionMode(rows: RefundTableRow[]): SelectionActionMode {
  if (rows.length === 0) {
    return 'empty';
  }
  // 按支付单去重后判定类别，避免行级 SETTLED+REFUNDING 误判混选
  const paymentIds = new Set(rows.map((row) => row.paymentId));
  let hasApplyPayment = false;
  let hasCancelPayment = false;
  for (const paymentId of paymentIds) {
    const kind = resolvePaymentActionKind(paymentId);
    if (kind === 'mixed') {
      return 'mixed';
    }
    if (kind === 'cancel') {
      hasCancelPayment = true;
    } else {
      hasApplyPayment = true;
    }
  }
  if (hasApplyPayment && hasCancelPayment) {
    return 'mixed';
  }
  if (hasCancelPayment) {
    return 'cancel';
  }
  return 'apply';
}

/** 操作模式：始终按支付单勾选行判定，避免与拟退行过滤互相依赖 */
const selectionActionMode = computed(() => resolveSelectionActionMode(selectedRows.value));

/**
 * 拟退/拟撤行：
 * - 撤销：仅退款中行（保留 SETTLED 不计入撤销体与金额）
 * - 关半退申请：已选支付单全部行
 * - 开半退申请：行级勾选拟退行
 */
const refundingRows = computed(() => {
  if (selectionActionMode.value === 'cancel') {
    // 撤销只覆盖退款中行；同支付保留行仍 SETTLED，不得塞进撤销体
    return selectedRows.value.filter(
      (row) => normalizeChargeStatus(row.chargeItemStatusEnum) === CHARGE_STATUS_REFUNDING,
    );
  }
  if (!halfRefundEnabled) {
    return selectedRows.value;
  }
  return selectedRows.value.filter((row) => row.lineRefundChecked);
});

/** 已选支付单数 */
const selectedPaymentGroupCount = computed(() => {
  const ids = new Set(selectedRows.value.map((row) => row.paymentId));
  return ids.size;
});

/** 拟退/拟撤行金额合计（6 位加总后 2 位展示） */
const refundingAmountSum = computed(() =>
  sumMoneyThenSettle(refundingRows.value.map((row) => row.lineTotalAmount ?? 0)),
);

/** 主按钮文案随模式变化 */
const primaryActionLabel = computed(() => {
  if (selectionActionMode.value === 'cancel') {
    return '撤销退费';
  }
  return '提交申请';
});

/** 金额格式化为两位小数（纯展示） */
function formatMoney(value: null | number | string | undefined): string {
  return formatMoneyDisplay(value);
}

/** 数量 + 单位展示（中药克/西药盒等；无数量时占位） */
function formatQuantityDisplay(
  row: Pick<RefundableChargeLineItemDto, 'quantity' | 'quantityUnit'>,
): string {
  const qty = row.quantity;
  if (qty === null || qty === undefined || String(qty).trim() === '') {
    return '—';
  }
  const unit = String(row.quantityUnit ?? '').trim();
  return unit ? `${qty}${unit}` : String(qty);
}

/** 关闭弹窗 */
function closeDialog() {
  emit('update:modelValue', false);
}

function onDialogModelValue(value: unknown) {
  emit('update:modelValue', Boolean(value));
}

/** 将接口行转为表格行：按 paymentGroupSortKey + paymentId 排序并打分组标记 */
function mapLinesToTableRows(lines: RefundableChargeLineItemDto[]): RefundTableRow[] {
  const normalized = lines.map((line) => ({
    ...line,
    paymentId: preserveApiIdForRequest(line.paymentId) ?? '',
    chargeItemId: preserveApiIdForRequest(line.chargeItemId) ?? '',
    encounterId: preserveApiIdForRequest(line.encounterId) ?? '',
    serviceId: preserveApiIdForRequest(line.serviceId) ?? '',
    paymentGroupSortKey: preserveApiIdForRequest(line.paymentGroupSortKey) ?? '',
  }));

  normalized.sort((a, b) => {
    const sortCompare = (a.paymentGroupSortKey ?? '').localeCompare(b.paymentGroupSortKey ?? '');
    if (sortCompare !== 0) return sortCompare;
    return (a.paymentId ?? '').localeCompare(b.paymentId ?? '');
  });

  const groupLineCounts = new Map<string, number>();
  for (const line of normalized) {
    const paymentId = line.paymentId;
    groupLineCounts.set(paymentId, (groupLineCounts.get(paymentId) ?? 0) + 1);
  }

  // 先标哪些支付已有在途退费，便于同组回显「拟退 vs 保留」
  const paymentsWithActiveRefund = new Set<string>();
  for (const line of normalized) {
    if (normalizeChargeStatus(line.chargeItemStatusEnum) === CHARGE_STATUS_REFUNDING) {
      paymentsWithActiveRefund.add(line.paymentId);
    }
  }

  const seenPaymentIds = new Set<string>();
  return normalized.map((line) => {
    const isFirstLineInPaymentGroup = !seenPaymentIds.has(line.paymentId);
    if (isFirstLineInPaymentGroup) {
      seenPaymentIds.add(line.paymentId);
    }
    const status = normalizeChargeStatus(line.chargeItemStatusEnum);
    const originQty = (() => {
      const n = Number(line.quantity);
      if (Number.isFinite(n)) {
        return n;
      }
      return null;
    })();
    // 同支付已有退款中：按行态回显当时意图（退款中=拟退；同单已结算=保留）
    if (paymentsWithActiveRefund.has(line.paymentId)) {
      const isRefunding = status === CHARGE_STATUS_REFUNDING;
      let refundQtyEcho: null | number = null;
      if (isRefunding) {
        const requestedQty = Number(line.requestedRefundQuantity);
        // 数量半退用落库拟退量；整行拟退回显原量
        if (Number.isFinite(requestedQty) && requestedQty > 0) {
          refundQtyEcho = requestedQty;
        } else {
          refundQtyEcho = originQty;
        }
      }
      return {
        ...line,
        isFirstLineInPaymentGroup,
        paymentGroupLineCount: groupLineCounts.get(line.paymentId) ?? 1,
        lineRefundChecked: isRefunding,
        refundQuantityInput: refundQtyEcho,
      };
    }
    // 可申请态：默认整行拟退，原量写入拟退输入框
    return {
      ...line,
      isFirstLineInPaymentGroup,
      paymentGroupLineCount: groupLineCounts.get(line.paymentId) ?? 1,
      lineRefundChecked: true,
      refundQuantityInput: originQty,
    };
  });
}

/**
 * 半退行级拟退是否可编辑：仅纯已结算、且该支付尚无在途退费时可改。
 *
 * @param row 表格行
 */
function canEditLineRefundIntent(row: RefundTableRow): boolean {
  return (
    normalizeChargeStatus(row.chargeItemStatusEnum) === CHARGE_STATUS_SETTLED &&
    !paymentHasActiveRefund(row.paymentId)
  );
}

/**
 * 撤销/在途态只读回显拟退意图（看当时退了啥 / 留了啥）。
 *
 * @param row 表格行
 */
function isRefundIntentReadonlyEcho(row: RefundTableRow): boolean {
  return paymentHasActiveRefund(row.paymentId);
}

/**
 * 只读拟退数量文案：拟退行显示拟退量+单位；保留行显示「保留」。
 *
 * @param row 表格行
 */
function formatReadonlyRefundQuantity(row: RefundTableRow): string {
  if (!row.lineRefundChecked) {
    return '保留';
  }
  const qty = resolveRefundQuantityInput(row);
  const unit = String(row.quantityUnit ?? '').trim();
  if (!(qty > 0)) {
    return '—';
  }
  return unit ? `${qty}${unit}` : String(qty);
}

/** 解析行原数量（无效则 0） */
function resolveOriginQuantity(row: RefundTableRow): number {
  const raw = row.quantity;
  if (raw === null || raw === undefined || String(raw).trim() === '') {
    return 0;
  }
  const n = Number(raw);
  if (Number.isFinite(n)) {
    return n;
  }
  return 0;
}

/** 解析拟退数量输入；空则按原量 */
function resolveRefundQuantityInput(row: RefundTableRow): number {
  if (row.refundQuantityInput === null || row.refundQuantityInput === undefined) {
    return resolveOriginQuantity(row);
  }
  const n = Number(row.refundQuantityInput);
  if (Number.isFinite(n)) {
    return n;
  }
  return 0;
}

/** 剩余数量 = 原量 − 拟退量（半退展示） */
function resolveRemainingQuantity(row: RefundTableRow): number {
  return decimalSub(resolveOriginQuantity(row), resolveRefundQuantityInput(row));
}

/** 同一原支付须整单退：仅每组首行可勾选 */
function isPaymentGroupHeadSelectable(row: RefundTableRow) {
  return row.isFirstLineInPaymentGroup;
}

/**
 * 按支付单首行勾选展开为整单拟退行。
 * 合并单元格后，取消某张支付单时其明细行可能仍留在表格选中集合里，不能据此把该单勾回去。
 */
function expandSelectionToWholePaymentGroups(selection: RefundTableRow[]) {
  const selectedPaymentIds = new Set<string>();
  // 只认每张支付单的首行勾选，两张单可以只退其中一张
  for (const row of selection) {
    if (!row.isFirstLineInPaymentGroup) {
      continue;
    }
    selectedPaymentIds.add(row.paymentId);
  }
  return tableRows.value.filter((row) => selectedPaymentIds.has(row.paymentId));
}

/** 将勾选状态同步到 ElTable：只勾支付单首行，避免明细行把已取消的单勾回 */
async function applyTableSelection(rows: RefundTableRow[]) {
  await nextTick();
  const table = tableRef.value;
  if (!table) return;

  syncingSelection.value = true;
  table.clearSelection();
  const selectedPaymentIds = new Set(rows.map((row) => row.paymentId));
  for (const row of tableRows.value) {
    if (!row.isFirstLineInPaymentGroup) {
      continue;
    }
    table.toggleRowSelection(row, selectedPaymentIds.has(row.paymentId));
  }
  syncingSelection.value = false;
}

/** 加载后默认勾选全部支付单整组 */
async function syncSelectAllPaymentGroups() {
  selectedRows.value = [...tableRows.value];
  await applyTableSelection(selectedRows.value);
}

/** 打开弹窗时拉取可退账单行 */
async function loadRefundableLines(selectAll = true) {
  const encounterId = preserveApiIdForRequest(props.encounterId);
  if (!encounterId) {
    tableRows.value = [];
    selectedRows.value = [];
    return;
  }
  const res = await listRequest.run({ encounterId });
  tableRows.value = mapLinesToTableRows(res.lines ?? []);
  if (selectAll) {
    await syncSelectAllPaymentGroups();
  } else {
    selectedRows.value = [];
    await applyTableSelection([]);
  }
}

/** 弹窗打开：重置并加载列表 */
function onDialogOpen() {
  tableRows.value = [];
  selectedRows.value = [];
  void loadRefundableLines(true);
}

/** 刷新可退列表 */
async function handleRefresh() {
  const hadSelection = selectedRows.value.length > 0;
  await loadRefundableLines(hadSelection);
}

/** 表格多选变更：按原支付整单展开，支付单之间可只选一张 */
function handleSelectionChange(selection: RefundTableRow[]) {
  if (syncingSelection.value) {
    return;
  }
  const expanded = expandSelectionToWholePaymentGroups(selection);
  selectedRows.value = expanded;

  // 明细行残留在选中集合时清掉，避免取消一张支付单后又被勾回
  const hasNonHeadSelected = selection.some((row) => !row.isFirstLineInPaymentGroup);
  if (hasNonHeadSelected) {
    void applyTableSelection(expanded);
  }
}

/** 全选 / 清空勾选（按支付单整组） */
function setAllSelected(selectAll: boolean) {
  if (selectAll) {
    void syncSelectAllPaymentGroups();
    return;
  }
  selectedRows.value = [];
  void applyTableSelection([]);
}

/** ElTable spanMethod：勾选列与支付单号列按 paymentId 分组纵向合并 */
function handleRefundTableSpanMethod({
  row,
  columnIndex,
}: {
  columnIndex: number;
  row: RefundTableRow;
}): [number, number] | undefined {
  if (columnIndex >= PAYMENT_GROUP_MERGE_COL_COUNT) {
    return undefined;
  }
  if (row.isFirstLineInPaymentGroup) {
    return [row.paymentGroupLineCount, 1];
  }
  return [0, 0];
}

/**
 * 构建提交体：已选支付单下全部行须同批提交（BR-DRA-022）。
 * 关半退：一律拟退。开半退：行级勾选为拟退，未勾选为保留；拟退可带 refundQuantity。
 */
function buildSubmitLines() {
  const selectedPaymentIds = new Set(selectedRows.value.map((row) => row.paymentId));
  return tableRows.value
    .filter((row) => selectedPaymentIds.has(row.paymentId))
    .map((row) => {
      const paymentId = row.paymentId;
      const chargeItemId = row.chargeItemId;
      if (!halfRefundEnabled) {
        return {
          paymentId,
          chargeItemId,
          refundForCurrentBill: true,
        };
      }
      const refundForCurrentBill = row.lineRefundChecked;
      if (!refundForCurrentBill) {
        return {
          paymentId,
          chargeItemId,
          refundForCurrentBill: false,
        };
      }
      const originQty = resolveOriginQuantity(row);
      const refundQty = resolveRefundQuantityInput(row);
      // 拟退量等于原量时不传字段，走整行拟退
      if (originQty > 0 && refundQty > 0 && refundQty < originQty) {
        return {
          paymentId,
          chargeItemId,
          refundForCurrentBill: true,
          refundQuantity: String(refundQty),
        };
      }
      return {
        paymentId,
        chargeItemId,
        refundForCurrentBill: true,
      };
    });
}

/** 构建撤销体：仅覆盖已勾选支付单下退款中行（禁止带上半退保留 SETTLED） */
function buildCancelLines() {
  const selectedPaymentIds = new Set(selectedRows.value.map((row) => row.paymentId));
  // 只提交 REFUNDING，与后端 assertWholePaymentRefundingCovered 对齐
  return tableRows.value
    .filter((row) => selectedPaymentIds.has(row.paymentId))
    .filter((row) => normalizeChargeStatus(row.chargeItemStatusEnum) === CHARGE_STATUS_REFUNDING)
    .map((row) => ({
      paymentId: row.paymentId,
      chargeItemId: row.chargeItemId,
    }));
}

/** 拟退/拟撤行收费项 id 集合 */
function collectRefundingChargeItemIds(): string[] {
  const ids: string[] = [];
  for (const row of refundingRows.value) {
    const id = preserveApiIdForRequest(row.chargeItemId);
    if (id) ids.push(id);
  }
  return ids;
}

/**
 * 校验已选支付：
 * - 撤销：每张单须至少有一行退款中
 * - 关半退申请：须整组勾选
 * - 开半退申请：至少一行拟退且拟退量合法；已有在途退费的支付单不可走申请
 */
function validateWholePaymentGroupSelection(): boolean {
  const selectedPaymentIds = new Set(selectedRows.value.map((row) => row.paymentId));
  const mode = selectionActionMode.value;
  for (const paymentId of selectedPaymentIds) {
    const groupRows = tableRows.value.filter((row) => row.paymentId === paymentId);
    const selectedInGroup = selectedRows.value.filter((row) => row.paymentId === paymentId);
    // 撤销路径：只校验在途退费存在，不校验拟退勾选
    if (mode === 'cancel') {
      const refundingInGroup = groupRows.filter(
        (row) => normalizeChargeStatus(row.chargeItemStatusEnum) === CHARGE_STATUS_REFUNDING,
      );
      if (refundingInGroup.length === 0) {
        ElMessage.warning('所选支付单无可撤销的退款中明细，请刷新后重试');
        return false;
      }
      continue;
    }
    // 申请路径：同支付已有退款中则禁止再申请（须先撤销）
    if (paymentHasActiveRefund(paymentId)) {
      ElMessage.warning('该支付单已有未完成的退费申请，请先撤销后再重新申请');
      return false;
    }
    // 关半退：支付单须整组勾选，禁止漏行
    if (!halfRefundEnabled) {
      if (selectedInGroup.length > 0 && selectedInGroup.length < groupRows.length) {
        ElMessage.warning('同一笔支付单须整单操作，不支持单独勾选某一项');
        return false;
      }
      continue;
    }
    // 开半退：组内至少一行拟退（否则无退费意图）
    const refundingInGroup = selectedInGroup.filter((row) => row.lineRefundChecked);
    if (refundingInGroup.length === 0) {
      ElMessage.warning('半退须至少勾选一项拟退内容');
      return false;
    }
    for (const row of refundingInGroup) {
      const originQty = resolveOriginQuantity(row);
      const refundQty = resolveRefundQuantityInput(row);
      if (refundQty <= 0) {
        ElMessage.warning(`「${row.itemDisplayName ?? '项目'}」拟退数量须大于 0`);
        return false;
      }
      if (originQty > 0 && refundQty > originQty) {
        ElMessage.warning(`「${row.itemDisplayName ?? '项目'}」拟退数量不能超过原数量`);
        return false;
      }
    }
  }
  return true;
}

/** 提交前耗材执行门禁（仅申请路径） */
async function verifyConsumableGate(): Promise<boolean> {
  const encounterId = preserveApiIdForRequest(props.encounterId);
  const chargeItemIds = collectRefundingChargeItemIds();
  if (!encounterId || chargeItemIds.length === 0) {
    return true;
  }
  try {
    const res = await verifyRequest.run({ encounterId, chargeItemIds });
    if (res.allowed) return true;
    ElMessage.warning('存在已执行的耗材，请先取消执行后再申请退费');
    return false;
  } catch {
    ElMessage.warning('耗材执行校验未通过，请稍后重试');
    return false;
  }
}

/** 确认并提交退费申请 */
async function handleSubmitApply() {
  const encounterId = preserveApiIdForRequest(props.encounterId);
  if (!encounterId) {
    ElMessage.warning('请先选择患者');
    return;
  }
  if (tableRows.value.length === 0) {
    ElMessage.warning('当前就诊暂无可操作账单行');
    return;
  }
  if (refundingRows.value.length === 0) {
    ElMessage.warning('请至少勾选一笔支付单');
    return;
  }
  if (!validateWholePaymentGroupSelection()) {
    return;
  }

  try {
    await ElMessageBox.confirm(
      `确认提交退费申请？拟退 ${selectedPaymentGroupCount.value} 笔支付单、${refundingRows.value.length} 项，合计 ¥${formatMoney(refundingAmountSum.value)}`,
      '提交退费申请',
      { type: 'warning', confirmButtonText: '提交', cancelButtonText: '取消' },
    );
  } catch {
    return;
  }

  const gateOk = await verifyConsumableGate();
  if (!gateOk) return;

  const res = await submitRequest.run({
    encounterId,
    lines: buildSubmitLines(),
  });
  if (res.success) {
    const n = res.refundingChargeItemCount ?? refundingRows.value.length;
    ElMessage.success(`退费申请已提交（${n} 项进入退费中）`);
    emit('submitted');
    closeDialog();
  }
}

/** 确认并撤销退费 */
async function handleSubmitCancel() {
  const encounterId = preserveApiIdForRequest(props.encounterId);
  if (!encounterId) {
    ElMessage.warning('请先选择患者');
    return;
  }
  if (refundingRows.value.length === 0) {
    ElMessage.warning('请至少勾选一笔退款中的支付单');
    return;
  }
  if (!validateWholePaymentGroupSelection()) {
    return;
  }

  try {
    await ElMessageBox.confirm(
      `确认撤销退费？将还原 ${selectedPaymentGroupCount.value} 笔支付单、${refundingRows.value.length} 项至申请前状态，合计 ¥${formatMoney(refundingAmountSum.value)}`,
      '撤销退费',
      { type: 'warning', confirmButtonText: '撤销退费', cancelButtonText: '取消' },
    );
  } catch {
    return;
  }

  const res = await cancelRequest.run({
    encounterId,
    lines: buildCancelLines(),
  });
  if (res.success) {
    emit('submitted');
    closeDialog();
  }
}

/** 主按钮：按选中模式分发申请或撤销 */
async function handlePrimaryAction() {
  const mode = selectionActionMode.value;
  if (mode === 'empty') {
    ElMessage.warning('请至少勾选一笔支付单');
    return;
  }
  if (mode === 'mixed') {
    // 混选指不同支付单分别属申请/撤销；同支付半退后保留行不算混选
    ElMessage.warning('请勿同时勾选「可申请」与「可撤销」支付单，请分开操作');
    return;
  }
  if (mode === 'cancel') {
    await handleSubmitCancel();
    return;
  }
  await handleSubmitApply();
}
</script>

<template>
  <ElDialog
    :model-value="modelValue"
    width="960px"
    title="退费"
    append-to-body
    destroy-on-close
    @update:model-value="onDialogModelValue"
    @open="onDialogOpen"
  >
    <div class="refund-dialog flex flex-col gap-3">
      <div class="flex flex-wrap items-center gap-2 text-sm text-[var(--el-text-color-regular)]">
        <span v-if="patientName">患者：{{ patientName }}</span>
        <span v-else class="text-[var(--el-text-color-placeholder)]">未选择患者</span>
        <span class="flex-1"></span>
        <ElButton link type="primary" :loading="listLoading" @click="handleRefresh">刷新</ElButton>
        <ElButton link type="primary" @click="setAllSelected(true)">全选</ElButton>
        <ElButton link type="primary" @click="setAllSelected(false)">清空</ElButton>
      </div>

      <ElTable
        ref="tableRef"
        v-loading="listLoading"
        :data="tableRows"
        border
        stripe
        height="400"
        row-key="chargeItemId"
        empty-text="暂无可申请或可撤销的账单行"
        :span-method="handleRefundTableSpanMethod"
        @selection-change="handleSelectionChange"
      >
        <ElTableColumn
          type="selection"
          width="48"
          align="center"
          fixed="left"
          :selectable="isPaymentGroupHeadSelectable"
        />
        <ElTableColumn prop="paymentBusNo" label="支付单号" min-width="140" show-overflow-tooltip />
        <ElTableColumn
          prop="itemDisplayName"
          label="收费项目"
          min-width="160"
          show-overflow-tooltip
        />
        <ElTableColumn
          v-if="halfRefundEnabled"
          label="拟退"
          width="64"
          align="center"
        >
          <template #default="{ row }">
            <ElCheckbox
              v-if="canEditLineRefundIntent(row)"
              v-model="row.lineRefundChecked"
              :disabled="!selectedRows.some((r) => r.paymentId === row.paymentId)"
            />
            <!-- 在途/撤销态：只读回显当时拟退或保留，避免全是「—」看不出退了啥 -->
            <ElCheckbox
              v-else-if="isRefundIntentReadonlyEcho(row)"
              :model-value="row.lineRefundChecked"
              disabled
            />
            <span v-else>—</span>
          </template>
        </ElTableColumn>
        <ElTableColumn label="原数量" width="88" align="right">
          <template #default="{ row }">{{ formatQuantityDisplay(row) }}</template>
        </ElTableColumn>
        <ElTableColumn
          v-if="halfRefundEnabled"
          label="拟退数量"
          width="120"
          align="center"
        >
          <template #default="{ row }">
            <ElInputNumber
              v-if="canEditLineRefundIntent(row) && row.lineRefundChecked"
              v-model="row.refundQuantityInput"
              :min="0"
              :max="resolveOriginQuantity(row) || undefined"
              :controls="false"
              class="!w-full"
              :disabled="!selectedRows.some((r) => r.paymentId === row.paymentId)"
            />
            <span v-else-if="isRefundIntentReadonlyEcho(row)">
              {{ formatReadonlyRefundQuantity(row) }}
            </span>
            <span v-else>—</span>
          </template>
        </ElTableColumn>
        <ElTableColumn
          v-if="halfRefundEnabled"
          label="剩余"
          width="88"
          align="right"
        >
          <template #default="{ row }">
            <!-- 在途只读：拟退行显示剩余量；保留行显示原量将重开 -->
            <span v-if="isRefundIntentReadonlyEcho(row) && row.lineRefundChecked">
              {{ resolveRemainingQuantity(row) }}{{ row.quantityUnit ? row.quantityUnit : '' }}
            </span>
            <span v-else-if="isRefundIntentReadonlyEcho(row)">
              {{ formatQuantityDisplay(row) }}
            </span>
            <span v-else-if="row.lineRefundChecked">
              {{ resolveRemainingQuantity(row) }}{{ row.quantityUnit ? row.quantityUnit : '' }}
            </span>
            <span v-else>{{ formatQuantityDisplay(row) }}</span>
          </template>
        </ElTableColumn>
        <ElTableColumn v-if="!halfRefundEnabled" label="数量" width="100" align="right">
          <template #default="{ row }">{{ formatQuantityDisplay(row) }}</template>
        </ElTableColumn>
        <ElTableColumn label="金额" width="100" align="right">
          <template #default="{ row }">¥{{ formatMoney(row.lineTotalAmount) }}</template>
        </ElTableColumn>
        <ElTableColumn label="收费状态" width="100" align="center">
          <template #default="{ row }">
            <ElTag size="small" effect="plain">{{ row.chargeItemStatusEnumText || '—' }}</ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="refundStatusText"
          label="退费状态"
          width="100"
          align="center"
          show-overflow-tooltip
        />
      </ElTable>

      <div class="text-sm text-[var(--el-text-color-regular)]">
        已选 {{ selectedPaymentGroupCount }} 笔支付单、拟退 {{ refundingRows.length }} 项，合计 ¥{{
          formatMoney(refundingAmountSum)
        }}
        <template v-if="halfRefundEnabled">
          ；可勾选组内拟退项并改拟退数量（剩余自动重开）；同一支付须一次申请且未完成前不可再申请
        </template>
        <template v-else>；同一支付单须整单操作</template>
        ；同支付已有「退款中」时只能撤销后重申；请勿混选「可申请」与「可撤销」支付单
      </div>
    </div>

    <template #footer>
      <ElButton @click="closeDialog">取消</ElButton>
      <ElButton
        type="primary"
        :loading="submitLoading"
        :disabled="tableRows.length === 0"
        @click="handlePrimaryAction"
      >
        {{ primaryActionLabel }}
      </ElButton>
    </template>
  </ElDialog>
</template>
