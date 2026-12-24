<script setup lang="ts">
import type { ServiceApplyDocumentGroup } from '../../service-apply/service-apply-doc-groups';
import type { ServiceApplyKind } from '../../service-apply/service-apply.types';
import type { UseAdviceTabProps } from '../composables/use-advice-tab';
import type { AdviceRowItem } from '../services/advice.types';
import type { HistoryAdviceRowItem } from '../services/history-advice.types';

import type { OrderTemplateHeaderItem } from '#/api/basic/order-template';
import type { DetailAuditRemindDialogExpose } from '#/chs/composables/use-detail-audit-gate';

import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';

import {
  Box,
  CircleCheck,
  Clock,
  Connection,
  Delete,
  DocumentCopy,
  FirstAidKit,
  FolderAdd,
  Monitor,
  Plus,
  RefreshLeft,
  Remove,
  SetUp,
} from '@element-plus/icons-vue';
import { ElCheckbox, ElCheckboxGroup, ElIcon, ElMessage, ElTable, ElTableColumn, ElTag } from 'element-plus';

import {
  ORDER_TEMPLATE_APPLY_CONTEXT_DOCTOR,
  ORDER_TEMPLATE_KIND_TCM,
  ORDER_TEMPLATE_WORKSTATION_OUTPATIENT,
  previewOrderTemplateApplyApi,
} from '#/api/basic/order-template';
import DetailAuditRemindDialog from '#/chs/components/detail-audit-remind-dialog.vue';
import { useEnsureClinicalReception } from '#/components/doctor-station';
import AdviceOrderDisplayCell from '#/components/outpatient/advice-order-display-cell.vue';
import { useCompactViewport } from '#/composables/use-compact-viewport';
import {
  isLabOrExamCatalogCode,
  openLisPacsReportForEncounter,
} from '#/components/doctor-station/report-query/open-lis-pacs-report';
import { ADVICE_TABLE_COL_WIDTH } from '#/constants/layout/doctor-station-compact-presets';
import { useAuthStore } from '#/store';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { resolveSpecimenBarcodeUrgencyText } from '#/utils/print/constants/service-request-priority';
import { isServiceApplyFormGroupStart } from '#/utils/service-apply-form-group-display';

import { groupServiceApplyRowsByFormNo } from '../../service-apply/service-apply-doc-groups';
import { useAdviceTab } from '../composables/use-advice-tab';
import {
  getAdviceChargeStatusTagType,
  getAdviceStatusTagClass,
  getAdviceStatusTagType,
  getSkinTestDisplayTagType,
} from '../services/advice-list';
import { sumAdviceListFeeSummary } from '../services/advice-list-fee-summary';
import { rowLooksDraft } from '../services/advice-row';
import {
  applyHistoryAdviceToAdviceDraft,
  HistoryAdviceApplyError,
} from '../services/history-advice-apply.service';
import { openOrderTemplateApplyConfirmDialog } from '../services/order-template-apply-confirm-dialog.controller';
import {
  applyOrderTemplateToAdviceDraft,
  OrderTemplateApplyError,
  prepareOrderTemplateApplyConfirm,
} from '../services/order-template-apply.service';
import {
  collectAdviceRequestIdsFromRows,
  diffNewAdviceRequestIdsAfterTemplateApply,
  rememberOrderTemplateOriginRequestIds,
} from '../services/order-template-origin-cache.service';
import AdviceDiagnosisSummaryCell from './advice-diagnosis-summary-cell.vue';
import AdviceDraftBindDialog from './advice-draft-bind-dialog.vue';
import AdviceEditCard from './advice-edit-card.vue';
import HistoryAdviceDrawer from './history-advice-drawer.vue';
import OrderTemplateApplyConfirmDialog from './order-template-apply-confirm-dialog.vue';
import OrderTemplateSidePanel from './order-template-side-panel.vue';
import SaveAsOrderTemplateDialog from './save-as-order-template-dialog.vue';
import WesternAdviceCollapsed from './western-advice-collapsed.vue';
import WesternAdviceDetailForm from './western-advice-detail-form.vue';

defineOptions({ name: 'AdviceWorkspace' });

const props = withDefaults(defineProps<UseAdviceTabProps>(), {
  encounterId: '',
  patientId: '',
});

const emit = defineEmits<{
  'edit-apply': [group: ServiceApplyDocumentGroup];
  'open-apply': [kind: ServiceApplyKind];
}>();

const detailAuditDialogRef = ref<DetailAuditRemindDialogExpose | null>(null);

const {
  adviceMutationLoading,
  adviceTableRef,
  adviceWorkspaceTableLoading,
  addDrugGuardWestern,
  allAdviceRowsForBind,
  calcDrugLineTotalFee,
  feeNatureOptions,
  editorForm,
  editorInitialGroup,
  editorOpening,
  editorPatientDiagnoses,
  editorStartInfusion,
  diagnosisItemsForList,
  encounterId,
  getCellClassName,
  getTableRows,
  handleAdd,
  handleCloseEditor,
  handleDelete,
  handleDeleteDrugInEditor,
  handleEditorDirtyChange,
  handleMedicationAssignGroup,
  handleMedicationUngroup,
  handleRowDblclick,
  handleSaveGroup,
  handleSign,
  handleSpanMethod,
  handleWithdraw,
  lastSelectedEncounterDiagnosisIds,
  loadAdviceInit,
  medicationRateOptions,
  medicationRouteOptions,
  onAdviceSelectionChange,
  orderSelectExpandNonce,
  orderSelectFocusNonce,
  patientId,
  productColumns,
  queryProductOptions,
  reload,
  showEditor,
  tableSelection,
  validateWesternRow,
} = useAdviceTab(props, { detailAuditDialogRef });

const { pickPreset } = useCompactViewport();

/** 表格列宽：<1680 使用 compact，≥1680（含 1920）与现网 default 一致 */
const adviceTableColWidth = pickPreset(ADVICE_TABLE_COL_WIDTH);

const authStore = useAuthStore();
const { ensureBeforeChargeProducingWrite } = useEnsureClinicalReception();

const historyAdviceDrawerVisible = ref(false);
const historyAdviceApplyLoading = ref(false);
const saveAsOrderTemplateDialogVisible = ref(false);
const orderTemplateSidePanelRef = ref<InstanceType<typeof OrderTemplateSidePanel> | null>(null);
const orderTemplateApplyLoading = ref(false);

/** 另存组套：当前列表非编辑行快照 */
const saveOrderTemplateAdviceRows = computed(() => getTableRows().filter((row) => !row.isEditor));

/**
 * 双击编辑时锚定的原行 key：用录入卡替换该行（就地展开）；
 * 空表示新增，录入卡插在表顶。
 */
const composerAnchorRowKey = ref('');
/** 表内录入选品目录：西药 / 耗材 */
const composerCatalogCategory = ref<'DEVICE' | 'MEDICATION'>('MEDICATION');
/** 门诊签发状态 checkbox 选项（RequestStatus 子集；不含撤回后的已取消） */
const STATUS_FILTER_OPTIONS = [
  { label: '待签发', value: 'DRAFT' },
  { label: '已签发', value: 'ACTIVE' },
  { label: '已完成', value: 'COMPLETED' },
] as const;

/** 门诊费用状态 checkbox 选项（ChargeItemStatus 子集；不含住院待结算） */
const CHARGE_STATUS_FILTER_OPTIONS = [
  { label: '待收费', value: 'PLANNED' },
  { label: '已结算', value: 'SETTLED' },
  { label: '退费中', value: 'REFUNDING' },
  { label: '已退费', value: 'REFUNDED' },
] as const;

const STATUS_FILTER_ALL_CODES = STATUS_FILTER_OPTIONS.map((o) => o.value);
const CHARGE_STATUS_FILTER_ALL_CODES = CHARGE_STATUS_FILTER_OPTIONS.map((o) => o.value);

/**
 * 默认全勾选；取消勾选 = 排除该状态（方便把退费等干扰项藏掉再看）。
 * 全选或全不选都不筛。
 */
const statusFilterCodes = ref<string[]>([...STATUS_FILTER_ALL_CODES]);
const chargeStatusFilterCodes = ref<string[]>([...CHARGE_STATUS_FILTER_ALL_CODES]);

/**
 * 列表动效：leaving = 删除淡出；有数据时刷新不打白遮罩，只轻压透明度。
 */
const motionLeavingKeys = ref<string[]>([]);

/** 删除前短时淡出（消失动效快于出现，Ant Motion Performant） */
async function runDeleteWithMotion() {
  const selected = tableSelection.value.filter((row) => !row.isEditor);
  if (selected.length === 0) {
    await handleDelete();
    return;
  }
  motionLeavingKeys.value = selected.map((row) => String(row.key ?? '').trim()).filter(Boolean);
  await new Promise<void>((resolve) => {
    window.setTimeout(resolve, 180);
  });
  try {
    await handleDelete();
  } finally {
    motionLeavingKeys.value = [];
  }
}

/** 表体行：业务行或发药式间隔行 */
type AdviceTableDisplayRow =
  | AdviceRowItem
  | {
      key: string;
      rowKind: 'spacer';
    };

/** 是否为行间距占位行 */
function isAdviceSpacerRow(row: AdviceTableDisplayRow): row is { key: string; rowKind: 'spacer' } {
  return 'rowKind' in row && row.rowKind === 'spacer';
}

/** 录入卡是否打开（插在双击行或表顶新增位） */
const composerDockOpen = computed(() => showEditor.value);

/** 列表占位编辑行（与 getTableRows 内 __editor__ 同源） */
function resolveComposerEditorRow(): AdviceRowItem | undefined {
  return getTableRows().find((row) => row.isEditor);
}

/**
 * 双击：用编辑行替换锚点行；新增无锚点：插到表顶。
 * 锚点行被状态筛掉时回落表顶，避免录入卡凭空消失。
 */
function spliceComposerEditorRow(list: AdviceRowItem[]): AdviceRowItem[] {
  const editorRow = resolveComposerEditorRow();
  if (!editorRow) return list;
  const anchorKey = composerAnchorRowKey.value.trim();
  if (!anchorKey) {
    return [editorRow, ...list];
  }
  const idx = list.findIndex((row) => row.key === anchorKey);
  if (idx < 0) {
    return [editorRow, ...list];
  }
  const next = list.slice();
  next.splice(idx, 1, editorRow);
  return next;
}

/** 双击展开后把该行滚进视口，避免人眼还停在原位置却找不到卡 */
function scrollComposerRowIntoView() {
  void nextTick(() => {
    const root = adviceTableRef.value?.$el as HTMLElement | undefined;
    const rowEl = root?.querySelector('tr.advice-table__editor-row');
    if (!rowEl) return;
    rowEl.scrollIntoView({ block: 'nearest', behavior: 'smooth' });
  });
}

/**
 * 对齐门诊发药列表：表头下先空一截，业务块之间透明间隔。
 * 每条展示行（含已并组输液、就地编辑行）自成一张卡。
 */
function withAdviceRowSpacers(rows: AdviceRowItem[]): AdviceTableDisplayRow[] {
  const out: AdviceTableDisplayRow[] = [];
  if (rows.length > 0) {
    out.push({ key: 'advice-gap-after-header', rowKind: 'spacer' });
  }
  rows.forEach((row, index) => {
    if (index > 0) {
      const prev = rows[index - 1];
      if (prev) {
        out.push({ key: `advice-gap-${prev.key}-${row.key}`, rowKind: 'spacer' });
      }
    }
    out.push(row);
  });
  return out;
}

/**
 * 勾选=显示，取消勾选=隐藏该状态；全选/全不选都不筛。
 * 关键底：不在选项里的状态码一律放行（已取消、费用未入账、住院态等），避免筛丢。
 */
function passExcludeStatusFilter(
  rowCode: string,
  checkedCodes: readonly string[],
  allOptionCodes: readonly string[],
): boolean {
  const checked = new Set(
    checkedCodes.map((c) => String(c).trim().toUpperCase()).filter(Boolean),
  );
  if (checked.size === 0 || checked.size >= allOptionCodes.length) {
    return true;
  }
  const code = rowCode.trim().toUpperCase();
  if (!code) {
    return true;
  }
  const optionSet = new Set(allOptionCodes.map((c) => String(c).trim().toUpperCase()));
  if (!optionSet.has(code)) {
    return true;
  }
  return checked.has(code);
}

/** 按签发/费用状态排除过滤业务行（仅认 code；两维同时生效为 AND） */
function filterAdviceBusinessRows(rows: AdviceRowItem[]): AdviceRowItem[] {
  return rows.filter((row) => {
    if (row.isEditor) return true;
    const rowStatus = String(row.statusEnum ?? '');
    if (!passExcludeStatusFilter(rowStatus, statusFilterCodes.value, STATUS_FILTER_ALL_CODES)) {
      return false;
    }
    const rowCharge = String(row.chargeStatusEnum ?? '');
    if (
      !passExcludeStatusFilter(
        rowCharge,
        chargeStatusFilterCodes.value,
        CHARGE_STATUS_FILTER_ALL_CODES,
      )
    ) {
      return false;
    }
    return true;
  });
}

/**
 * 业务行 + 状态过滤 + 行间隔。
 * 录入打开时：双击锚点行替换成编辑卡；新增无锚点则插在表顶。
 */
const displayTableRows = computed((): AdviceTableDisplayRow[] => {
  const list = filterAdviceBusinessRows(getTableRows().filter((row) => !row.isEditor));
  if (!composerDockOpen.value) {
    return withAdviceRowSpacers(list);
  }
  return withAdviceRowSpacers(spliceComposerEditorRow(list));
});

/** 吸底费用：按本诊全量行汇总 */
const adviceListFeeSummary = computed(() =>
  sumAdviceListFeeSummary(getTableRows().filter((row) => !row.isEditor)),
);

/** 打开检验/检查/治疗申请单弹窗（仅申请单通道） */
async function handleOpenServiceApply(kind: ServiceApplyKind) {
  const receptionOk = await ensureBeforeChargeProducingWrite();
  if (!receptionOk) return;
  emit('open-apply', kind);
}

/**
 * 申请单号 Tag：同单首行才展示；跳过 spacer / 编辑行回看上一业务行。
 */
function resolveApplyFormNoForDisplay(row: AdviceRowItem, rowIndex: number): string | undefined {
  const formNo = String(row.applyFormNo ?? '').trim();
  if (!formNo || row.isEditor) return undefined;
  for (let i = rowIndex - 1; i >= 0; i -= 1) {
    const prev = displayTableRows.value[i];
    if (!prev || isAdviceSpacerRow(prev) || prev.isEditor) continue;
    return String(prev.applyFormNo ?? '').trim() === formNo ? undefined : formNo;
  }
  return formNo;
}

/** 展示行拆成明细（同申请单合并行展开 mergedAdviceRows） */
function flattenAdviceDisplayRows(rows: AdviceRowItem[]): AdviceRowItem[] {
  const out: AdviceRowItem[] = [];
  for (const item of rows) {
    const members = item.mergedAdviceRows;
    if (members !== undefined && members.length > 0) {
      out.push(...members);
      continue;
    }
    out.push(item);
  }
  return out;
}

/** 双击申请单草稿行：按单号聚组后走申请单编辑弹窗 */
async function handleEditServiceApplyRow(row: AdviceRowItem) {
  const formNo = String(row.applyFormNo ?? '').trim();
  if (!formNo) return;
  if (!rowLooksDraft(row)) {
    ElMessage.warning('已签发申请单请先撤回后再修改');
    return;
  }
  const receptionOk = await ensureBeforeChargeProducingWrite();
  if (!receptionOk) return;
  // 合并展示行先拆明细，再按单号聚组回显
  const formLines = flattenAdviceDisplayRows(getTableRows()).filter(
    (item) => String(item.applyFormNo ?? '').trim() === formNo,
  );
  const bindRows = flattenAdviceDisplayRows(allAdviceRowsForBind.value);
  const groups = groupServiceApplyRowsByFormNo(formLines, bindRows, {
    detachBloodCollectionFee: true,
  });
  const group = groups[0];
  if (!group || group.lines.length === 0) {
    ElMessage.warning('未找到可编辑的申请单');
    return;
  }
  emit('edit-apply', group);
}

/** 工具条「新增 / 输液」：录入卡插在表顶 */
async function handleAddInPlace(kind: 'DEVICE' | 'INFUSION' | 'MEDICATION' = 'MEDICATION') {
  composerCatalogCategory.value = kind === 'DEVICE' ? 'DEVICE' : 'MEDICATION';
  composerAnchorRowKey.value = '';
  await handleAdd(kind);
  if (showEditor.value) {
    scrollComposerRowIntoView();
  }
}

/** 双击行：申请单走弹窗；草稿医嘱在该行就地展开录入卡 */
async function handleAdviceRowDblclick(row: AdviceTableDisplayRow) {
  if (isAdviceSpacerRow(row) || row.isEditor) return;
  if (String(row.applyFormNo ?? '').trim()) {
    await handleEditServiceApplyRow(row);
    return;
  }
  composerCatalogCategory.value =
    String(row.resourceType ?? '')
      .trim()
      .toUpperCase() === 'DEVICE'
      ? 'DEVICE'
      : 'MEDICATION';
  composerAnchorRowKey.value = String(row.key ?? '').trim();
  await handleRowDblclick(row);
  if (!showEditor.value) {
    composerAnchorRowKey.value = '';
    return;
  }
  scrollComposerRowIntoView();
}

/** 关闭录入并清掉行锚点 */
function handleComposerClose() {
  handleCloseEditor();
  composerAnchorRowKey.value = '';
}

/** 写入列表：保存后收起录入（锚点一并清掉） */
async function handleSaveGroupInPlace(
  groupItems: Parameters<typeof handleSaveGroup>[0],
  encounterDiagnosisRows?: Parameters<typeof handleSaveGroup>[1],
) {
  await handleSaveGroup(groupItems, encounterDiagnosisRows);
  if (!showEditor.value) {
    composerAnchorRowKey.value = '';
  }
}

/** 草稿行 / 间隔行不可勾选 */
function isAdviceRowSelectable(row: AdviceTableDisplayRow) {
  if (isAdviceSpacerRow(row)) return false;
  return !row.isEditor;
}

/** 检查/检验行：可右键查看报告 */
function isAdviceRowReportable(row: AdviceTableDisplayRow): boolean {
  if (isAdviceSpacerRow(row) || row.isEditor) return false;
  return isLabOrExamCatalogCode(row.catalogCategoryCode);
}

/**
 * 行 class：间隔行压平；业务行圆角卡；勾选/报告行；删除淡出。
 * 包成 computed 以便 motionLeavingKeys 变更时重算。
 */
const adviceRowClassName = computed(() => {
  const leaving = new Set(motionLeavingKeys.value);
  const selectedKeys = new Set(tableSelection.value.map((item) => item.key));
  return ({ row }: { row: AdviceTableDisplayRow }) => {
    if (isAdviceSpacerRow(row)) return 'advice-table__gap-row';
    if (row.isEditor) return 'advice-table__editor-row';
    const classes = [
      'advice-table__body-row',
      'advice-table__body-row--first',
      'advice-table__body-row--last',
    ];
    if (selectedKeys.has(row.key)) classes.push('is-selected');
    if (isAdviceRowReportable(row)) classes.push('is-reportable');
    if (leaving.has(row.key)) classes.push('is-leaving');
    return classes.join(' ');
  };
});

/**
 * 单击业务行：切换该行勾选（保留多选，不清空其它已选）。
 * 勾选列自身点击不重复处理。
 */
function handleAdviceRowClick(
  row: AdviceTableDisplayRow,
  column: { type?: string } | undefined,
  event: MouseEvent,
) {
  if (isAdviceSpacerRow(row) || row.isEditor) return;
  if (column?.type === 'selection') return;
  const target = event.target;
  if (target instanceof Element && target.closest('.el-checkbox, .el-checkbox__input')) {
    return;
  }
  adviceTableRef.value?.toggleRowSelection(row);
}

/** 录入关闭后清掉行锚点，避免下次新增误替换旧行 */
watch(composerDockOpen, (open) => {
  if (!open) {
    composerAnchorRowKey.value = '';
  }
});

/** 间隔行不合并；编辑行占满除勾选列外的列 */
function resolveAdviceSpanMethod({
  columnIndex,
  row,
}: {
  columnIndex: number;
  row: AdviceTableDisplayRow;
}) {
  if (isAdviceSpacerRow(row)) return undefined;
  return handleSpanMethod({ columnIndex, row });
}

/** 编辑行单元格 class；间隔行不染色 */
function resolveCellClassName({
  columnIndex,
  row,
}: {
  columnIndex: number;
  row: AdviceTableDisplayRow;
}) {
  if (isAdviceSpacerRow(row)) return '';
  return getCellClassName({ columnIndex, row });
}

/** 列表忙：有数据时只轻压透明度；空表才用遮罩（避免整表白闪） */
const adviceListBusy = computed(
  () => adviceWorkspaceTableLoading.value || historyAdviceApplyLoading.value,
);
/** 仅首屏/空表用 v-loading；有旧数据时 stale-while-revalidate */
const adviceListBlankLoading = computed(
  () => adviceListBusy.value && getTableRows().filter((row) => !row.isEditor).length === 0,
);

/** 侧栏点击组套：预览明细，确认后套用至当前就诊草稿 */
async function handleOrderTemplateSelect(header: null | OrderTemplateHeaderItem) {
  if (!header || orderTemplateApplyLoading.value) {
    return;
  }
  const orderTemplateId = preserveApiIdForRequest(header.orderTemplateId);
  const encounter = preserveApiIdForRequest(encounterId.value);
  const patient = preserveApiIdForRequest(patientId.value);
  if (!orderTemplateId || !encounter || !patient) {
    return;
  }
  // 与手动新增互斥：组套确认走弹窗前先收起表内录入
  composerAnchorRowKey.value = '';
  if (showEditor.value) {
    handleCloseEditor();
  }
  const receptionOk = await ensureBeforeChargeProducingWrite();
  if (!receptionOk) {
    orderTemplateSidePanelRef.value?.clearSelection();
    return;
  }
  const templateKind = String(header.templateKindEnum ?? '')
    .trim()
    .toUpperCase();
  if (templateKind === ORDER_TEMPLATE_KIND_TCM) {
    ElMessage.warning('中药组套暂不支持套用');
    orderTemplateSidePanelRef.value?.clearSelection();
    return;
  }
  const orgRaw = authStore.getSelectedOrganization();
  const organizationUnitId =
    orgRaw !== null && orgRaw !== undefined && String(orgRaw).trim() !== ''
      ? String(orgRaw)
      : undefined;
  orderTemplateApplyLoading.value = true;
  try {
    const preview = await previewOrderTemplateApplyApi({
      orderTemplateId,
      encounterId: encounter,
      patientId: patient,
      applyContextCode: ORDER_TEMPLATE_APPLY_CONTEXT_DOCTOR,
      workstationKindCode: ORDER_TEMPLATE_WORKSTATION_OUTPATIENT,
    });
    const lines = preview?.lines ?? [];
    const templateName = preview?.header?.name ?? header.name ?? '';
    const applyParams = {
      templateKindEnum: preview?.header?.templateKindEnum ?? header.templateKindEnum,
      templateName,
      lines,
      encounterId: encounter,
      patientId: patient,
      organizationUnitId,
      medicationRateOptions: medicationRateOptions.value,
      medicationRouteOptions: medicationRouteOptions.value,
      feeNatureOptions: feeNatureOptions.value,
      existingAdviceRows: getTableRows().filter((row) => !row.isEditor),
    };
    const confirmPreview = await prepareOrderTemplateApplyConfirm(applyParams);
    orderTemplateApplyLoading.value = false;
    const dialogResult = await openOrderTemplateApplyConfirmDialog({
      templateName: confirmPreview.templateName || templateName,
      templateRows: confirmPreview.templateRows,
    });
    if (!dialogResult) {
      orderTemplateSidePanelRef.value?.clearSelection();
      return;
    }
    orderTemplateApplyLoading.value = true;
    // 套用前快照 requestId，刷新后差分标记组套产物（签发跳过绑定带出）
    const beforeRequestIds = new Set(
      collectAdviceRequestIdsFromRows(getTableRows().filter((row) => !row.isEditor)),
    );
    await applyOrderTemplateToAdviceDraft({
      ...applyParams,
      preparedDraftLines: confirmPreview.draftLines,
      preConfirmedTemplateRows: dialogResult.templateRows,
    });
    const appliedLineCount = dialogResult.templateRows.length;
    ElMessage.success(`已套用组套「${templateName}」（${appliedLineCount} 项）`);
    orderTemplateSidePanelRef.value?.clearSelection();
    await reload();
    rememberOrderTemplateOriginRequestIds(
      encounter,
      diffNewAdviceRequestIdsAfterTemplateApply(
        beforeRequestIds,
        getTableRows().filter((row) => !row.isEditor),
      ),
    );
  } catch (error) {
    orderTemplateSidePanelRef.value?.clearSelection();
    if (error instanceof OrderTemplateApplyError) {
      ElMessage.error(error.message);
      return;
    }
    ElMessage.error('组套套用失败，请稍后重试');
  } finally {
    orderTemplateApplyLoading.value = false;
  }
}

/** 打开历史医嘱抽屉（纯查看；复用时再接诊） */
function handleOpenHistoryAdviceDrawer() {
  if (!(patientId.value ?? '').trim()) {
    ElMessage.warning('请先选择患者');
    return;
  }
  if (!(encounterId.value ?? '').trim()) {
    ElMessage.warning('请先选择就诊');
    return;
  }
  historyAdviceDrawerVisible.value = true;
}

/** 另存成功后刷新侧栏（维护组套 + 另存模板合并列表） */
function handleSaveAsOrderTemplateSaved() {
  void orderTemplateSidePanelRef.value?.reloadTemplateList();
}

/** 打开另存为组套弹窗 */
async function handleOpenSaveAsOrderTemplateDialog() {
  if (!(patientId.value ?? '').trim()) {
    ElMessage.warning('请先选择患者');
    return;
  }
  if (!(encounterId.value ?? '').trim()) {
    ElMessage.warning('请先选择就诊');
    return;
  }
  const receptionOk = await ensureBeforeChargeProducingWrite();
  if (!receptionOk) return;
  saveAsOrderTemplateDialogVisible.value = true;
}

/** 将勾选/历史行按「新开草稿」写入当前就诊（复用与复制共用） */
async function applyAdviceRowsAsNewDraft(
  rows: HistoryAdviceRowItem[],
  options?: { closeHistoryDrawer?: boolean; successMessage?: string },
) {
  if (rows.length === 0) {
    return;
  }
  const encounter = preserveApiIdForRequest(encounterId.value);
  const patient = preserveApiIdForRequest(patientId.value);
  if (!encounter || !patient) {
    ElMessage.warning('请先选择患者与就诊');
    return;
  }
  const receptionOk = await ensureBeforeChargeProducingWrite();
  if (!receptionOk) {
    return;
  }
  const orgRaw = authStore.getSelectedOrganization();
  const organizationUnitId =
    orgRaw !== null && orgRaw !== undefined && String(orgRaw).trim() !== ''
      ? String(orgRaw)
      : undefined;
  historyAdviceApplyLoading.value = true;
  try {
    const result = await applyHistoryAdviceToAdviceDraft({
      rows,
      encounterId: encounter,
      patientId: patient,
      organizationUnitId,
      medicationRateOptions: medicationRateOptions.value,
      medicationRouteOptions: medicationRouteOptions.value,
      feeNatureOptions: feeNatureOptions.value,
      existingAdviceRows: getTableRows().filter((row) => !row.isEditor),
    });
    if (options?.successMessage) {
      ElMessage.success(options.successMessage);
    } else if (result.importedDiagnosisCount > 0) {
      ElMessage.success(
        `已复用 ${result.appliedLineCount} 条历史医嘱，并同步 ${result.importedDiagnosisCount} 条诊断`,
      );
    } else {
      ElMessage.success(`已复用 ${result.appliedLineCount} 条历史医嘱`);
    }
    // 慢病备案未过检：诊断仍带入为普通，单独提示原因
    if (result.chronicSkippedHints && result.chronicSkippedHints.length > 0) {
      ElMessage.warning(result.chronicSkippedHints.join('；'));
    }
    if (options?.closeHistoryDrawer) {
      historyAdviceDrawerVisible.value = false;
    }
    await reload();
  } catch (error) {
    if (error instanceof HistoryAdviceApplyError) {
      ElMessage.error(error.message);
      return;
    }
    // 后端业务异常通常已由请求拦截器提示，此处不再弹泛化失败避免重复
  } finally {
    historyAdviceApplyLoading.value = false;
  }
}

/** 历史医嘱复用：拉目录、校验库存、导入对应诊断、静默写入草稿 */
async function handleHistoryAdviceReuse(rows: HistoryAdviceRowItem[]) {
  await applyAdviceRowsAsNewDraft(rows, { closeHistoryDrawer: true });
}

/** 复制勾选医嘱（含退费）：与历史复用同一落库；成组行按 mergedAdviceRows 整组展开 */
async function handleCopySelectedAdvice() {
  const selected = tableSelection.value.filter((row) => !row.isEditor);
  if (selected.length === 0) {
    ElMessage.warning('请先勾选要复制的医嘱');
    return;
  }
  const encounter = preserveApiIdForRequest(encounterId.value);
  if (!encounter) {
    ElMessage.warning('请先选择就诊');
    return;
  }
  // 勾选行补 encounterId，成组展示行保留 mergedAdviceRows 供 apply 整组展开
  const rows: HistoryAdviceRowItem[] = selected.map((row) => ({
    ...row,
    encounterId: encounter,
  }));
  await applyAdviceRowsAsNewDraft(rows, { successMessage: '已复制' });
}

/** 行右键菜单：坐标 + 可见性（Teleport 到 body） */
const adviceContextMenuVisible = ref(false);
const adviceContextMenuX = ref(0);
const adviceContextMenuY = ref(0);
/** 右键命中行（编辑走该行；签发/删除等走勾选，打开时已对齐勾选） */
const adviceContextMenuRow = ref<AdviceRowItem | null>(null);

/** 关闭行右键菜单 */
function closeAdviceContextMenu() {
  adviceContextMenuVisible.value = false;
  adviceContextMenuRow.value = null;
}

/** 定位菜单，避免贴边溢出 */
function positionAdviceContextMenu(event: MouseEvent) {
  const menuWidth = 168;
  const menuHeight = 320;
  const pad = 8;
  const maxX = window.innerWidth - menuWidth - pad;
  const maxY = window.innerHeight - menuHeight - pad;
  adviceContextMenuX.value = Math.max(pad, Math.min(event.clientX, maxX));
  adviceContextMenuY.value = Math.max(pad, Math.min(event.clientY, maxY));
}

/**
 * 表体行右键：未勾选该行则清勾选并只选当前行；
 * 已在多选内则保留多选，操作作用于当前勾选。
 */
function handleAdviceRowContextmenu(
  row: AdviceTableDisplayRow,
  _column: unknown,
  event: MouseEvent,
) {
  if (isAdviceSpacerRow(row) || row.isEditor) return;
  event.preventDefault();
  event.stopPropagation();
  const alreadySelected = tableSelection.value.some((item) => item.key === row.key);
  if (!alreadySelected) {
    adviceTableRef.value?.clearSelection();
    adviceTableRef.value?.toggleRowSelection(row, true);
  }
  adviceContextMenuRow.value = row;
  positionAdviceContextMenu(event);
  adviceContextMenuVisible.value = true;
}

/** 右键：打开当前行对应检验/检查报告 */
async function handleViewAdviceReport(row: AdviceRowItem | null) {
  if (!row || !isAdviceRowReportable(row)) {
    ElMessage.warning('仅检查/检验医嘱可查看报告');
    return;
  }
  await openLisPacsReportForEncounter({
    encounterId: encounterId.value,
    applyNo: row.applyFormNo,
    serviceRequestId: row.requestId,
  });
}

/** 右键菜单项：先关菜单再执行，避免遮挡确认框 */
async function runAdviceContextCommand(
  command:
    | 'assign'
    | 'copy'
    | 'delete'
    | 'edit'
    | 'report'
    | 'sign'
    | 'ungroup'
    | 'withdraw',
  disabled = false,
) {
  if (disabled) return;
  const row = adviceContextMenuRow.value;
  closeAdviceContextMenu();
  if (command === 'edit') {
    if (row) await handleAdviceRowDblclick(row);
    return;
  }
  if (command === 'report') {
    await handleViewAdviceReport(row);
    return;
  }
  if (command === 'sign') {
    await handleSign();
    return;
  }
  if (command === 'withdraw') {
    await handleWithdraw();
    return;
  }
  if (command === 'delete') {
    await runDeleteWithMotion();
    return;
  }
  if (command === 'copy') {
    await handleCopySelectedAdvice();
    return;
  }
  if (command === 'ungroup') {
    handleMedicationUngroup();
    return;
  }
  if (command === 'assign') {
    handleMedicationAssignGroup();
  }
}

/** 点击菜单外 / Esc 关闭右键菜单 */
function onAdviceContextMenuGlobalEvent(event: Event) {
  if (!adviceContextMenuVisible.value) return;
  if (event instanceof KeyboardEvent && event.key === 'Escape') {
    closeAdviceContextMenu();
    return;
  }
  if (event instanceof MouseEvent) {
    const target = event.target;
    if (target instanceof Element && target.closest('.advice-row-context-menu')) {
      return;
    }
    closeAdviceContextMenu();
  }
}

onMounted(() => {
  document.addEventListener('mousedown', onAdviceContextMenuGlobalEvent, true);
  document.addEventListener('keydown', onAdviceContextMenuGlobalEvent, true);
  document.addEventListener('scroll', closeAdviceContextMenu, true);
});

onBeforeUnmount(() => {
  document.removeEventListener('mousedown', onAdviceContextMenuGlobalEvent, true);
  document.removeEventListener('keydown', onAdviceContextMenuGlobalEvent, true);
  document.removeEventListener('scroll', closeAdviceContextMenu, true);
});

defineExpose({
  loadAdviceInit,
  reload,
  /** 总览快捷开立：打开西药/输液编辑卡 */
  openAdviceEditor: handleAddInPlace,
});
</script>

<template>
  <div class="advice-workspace-root h-full min-h-0">
    <OrderTemplateSidePanel
      ref="orderTemplateSidePanelRef"
      v-loading="orderTemplateApplyLoading"
      class="advice-workspace-root__template-panel"
      allow-advice-template-manage
      :encounter-id="encounterId"
      :patient-id="patientId"
      @select="handleOrderTemplateSelect"
    />

    <div class="advice-workspace-root__main flex min-h-0 flex-col p-2">
      <div class="advice-workspace-toolbar mb-2">
        <div class="advice-workspace-toolbar__actions">
          <div class="advice-chrome-group advice-chrome-group--open" role="group" aria-label="开立">
            <button
              type="button"
              class="advice-chrome-btn"
              @click="handleAddInPlace('MEDICATION')"
            >
              <ElIcon class="advice-chrome-btn__ico"><Plus /></ElIcon>
              新增
            </button>
            <button type="button" class="advice-chrome-btn" @click="handleAddInPlace('INFUSION')">
              <ElIcon class="advice-chrome-btn__ico"><Box /></ElIcon>
              输液
            </button>
            <button
              type="button"
              class="advice-chrome-btn"
              @click="handleOpenServiceApply('lab')"
            >
              <ElIcon class="advice-chrome-btn__ico"><FirstAidKit /></ElIcon>
              检验
            </button>
            <button
              type="button"
              class="advice-chrome-btn"
              @click="handleOpenServiceApply('exam')"
            >
              <ElIcon class="advice-chrome-btn__ico"><Monitor /></ElIcon>
              检查
            </button>
            <button
              type="button"
              class="advice-chrome-btn"
              @click="handleOpenServiceApply('treatment')"
            >
              <ElIcon class="advice-chrome-btn__ico"><SetUp /></ElIcon>
              治疗
            </button>
          </div>

          <div class="advice-chrome-group" role="group" aria-label="操作">
            <button
              type="button"
              class="advice-chrome-btn advice-chrome-btn--emphasis"
              :class="{ 'is-loading': adviceMutationLoading }"
              :disabled="adviceMutationLoading"
              @click="handleSign()"
            >
              <ElIcon
                class="advice-chrome-btn__ico"
                :class="{ 'is-loading': adviceMutationLoading }"
              >
                <CircleCheck />
              </ElIcon>
              {{ adviceMutationLoading ? '签发中…' : '签发' }}
            </button>
            <button
              type="button"
              class="advice-chrome-btn"
              :disabled="adviceMutationLoading"
              @click="handleWithdraw()"
            >
              <ElIcon class="advice-chrome-btn__ico"><RefreshLeft /></ElIcon>
              撤回
            </button>
            <button
              type="button"
              class="advice-chrome-btn advice-chrome-btn--danger"
              :disabled="adviceMutationLoading"
              @click="runDeleteWithMotion()"
            >
              <ElIcon class="advice-chrome-btn__ico"><Delete /></ElIcon>
              删除
            </button>
            <button
              type="button"
              class="advice-chrome-btn"
              :disabled="historyAdviceApplyLoading"
            @click="handleCopySelectedAdvice"
          >
              <ElIcon class="advice-chrome-btn__ico"><DocumentCopy /></ElIcon>
              复制
            </button>
            <button type="button" class="advice-chrome-btn" @click="handleMedicationUngroup">
              <ElIcon class="advice-chrome-btn__ico"><Remove /></ElIcon>
              拆组
            </button>
            <button type="button" class="advice-chrome-btn" @click="handleMedicationAssignGroup">
              <ElIcon class="advice-chrome-btn__ico"><Connection /></ElIcon>
              并组
            </button>
        </div>

          <div class="advice-chrome-group advice-chrome-group--aside" role="group" aria-label="其他">
            <button type="button" class="advice-chrome-btn" @click="handleOpenHistoryAdviceDrawer">
              <ElIcon class="advice-chrome-btn__ico"><Clock /></ElIcon>
              历史
            </button>
            <button
              type="button"
              class="advice-chrome-btn"
              @click="handleOpenSaveAsOrderTemplateDialog"
            >
              <ElIcon class="advice-chrome-btn__ico"><FolderAdd /></ElIcon>
              存组套
            </button>
          </div>
        </div>
      </div>

      <div
        v-loading="adviceListBlankLoading"
        class="advice-list-stage flex min-h-0 flex-1 flex-col overflow-hidden"
        :class="{
          'is-composing': composerDockOpen,
          'is-refreshing': !adviceListBlankLoading && adviceListBusy,
        }"
      >
        <div class="advice-list-stage__table min-h-0 flex-1 overflow-hidden">
        <ElTable
          ref="adviceTableRef"
            :data="displayTableRows"
            row-key="key"
            class="advice-table advice-table--card-list"
          height="100%"
            :span-method="resolveAdviceSpanMethod"
            :cell-class-name="resolveCellClassName"
            :row-class-name="adviceRowClassName"
            @row-click="handleAdviceRowClick"
            @row-dblclick="handleAdviceRowDblclick"
            @row-contextmenu="handleAdviceRowContextmenu"
          @selection-change="onAdviceSelectionChange"
        >
          <ElTableColumn
            type="selection"
            width="42"
            align="center"
              :selectable="isAdviceRowSelectable"
            />
          <ElTableColumn
            prop="status"
              label="状态"
              :width="88"
            align="center"
              class-name="advice-status-col"
          >
            <template #default="{ row }">
              <div
                v-if="row.isEditor"
                class="advice-composer-dock"
                @click.stop
                @dblclick.stop
              >
                <div v-loading="editorOpening" class="advice-composer-dock__body">
                  <AdviceEditCard
                    v-if="showEditor"
                    v-model="editorForm"
                    v-model:patient-diagnoses="editorPatientDiagnoses"
                    v-model:last-selected-encounter-diagnosis-ids="
                      lastSelectedEncounterDiagnosisIds
                    "
                    :fee-nature-options="feeNatureOptions"
                    :encounter-id="encounterId"
                    :medication-rate-options="medicationRateOptions"
                    :medication-route-options="medicationRouteOptions"
                    :order-select-expand-nonce="orderSelectExpandNonce"
                    :order-select-focus-nonce="orderSelectFocusNonce"
                    :patient-id="patientId"
                    :initial-group="editorInitialGroup"
                    :product-columns="productColumns"
                    :query-product-options="queryProductOptions"
                    :start-infusion="editorStartInfusion"
                    :validate-row="validateWesternRow"
                    :save-loading="adviceMutationLoading"
                    :add-drug-guard="addDrugGuardWestern"
                    @close="handleComposerClose"
                    @delete-drug="handleDeleteDrugInEditor"
                    @editor-dirty-change="handleEditorDirtyChange"
                    @save-group="handleSaveGroupInPlace"
                  >
                    <template #detail="scope">
                      <WesternAdviceDetailForm
                        :item="scope.item"
                        :fee-nature-options="feeNatureOptions"
                        :medication-rate-options="medicationRateOptions"
                        :medication-route-options="medicationRouteOptions"
                        :patient-diagnoses="scope.patientDiagnoses"
                        :encounter-id="encounterId"
                        :patient-id="patientId"
                        :calc-total-fee="calcDrugLineTotalFee"
                        @patch="scope.patch"
                        @update:patient-diagnoses="scope.updatePatientDiagnoses"
                      />
                    </template>
                    <template #collapsed="scope">
                      <WesternAdviceCollapsed
                        :item="scope.item"
                        :calc-total-fee="calcDrugLineTotalFee"
                        :medication-rate-options="medicationRateOptions"
                        :medication-route-options="medicationRouteOptions"
                        :patient-diagnoses="scope.patientDiagnoses"
                      />
                    </template>
                  </AdviceEditCard>
                </div>
              </div>
              <ElTag
                v-else-if="!isAdviceSpacerRow(row)"
                :type="getAdviceStatusTagType(row)"
                :class="getAdviceStatusTagClass(row)"
                effect="light"
              >
                {{ row.status }}
              </ElTag>
            </template>
          </ElTableColumn>
          <ElTableColumn
            prop="type"
            label="类型"
            :width="adviceTableColWidth.type"
            align="center"
              class-name="advice-type-col"
            >
              <template #default="{ row }">
                <span v-if="!isAdviceSpacerRow(row)">{{ row.type }}</span>
              </template>
            </ElTableColumn>
          <ElTableColumn
            prop="content"
            label="医嘱内容"
            class-name="advice-content-col"
            :min-width="adviceTableColWidth.contentMin"
          >
            <template #default="{ row, $index }">
                <div
                  v-if="!isAdviceSpacerRow(row)"
                  :title="isAdviceRowReportable(row) ? '右键可查看报告' : undefined"
                >
              <AdviceOrderDisplayCell
                :row-key="row.key"
                :group-items="row.groupItems"
                :service-apply-bound-rows="row.serviceApplyBoundRows"
                :content="row.content"
                :dosage-text="row.dosageText"
                :extension="row.extension"
                :start-time="row.startTime"
                :urgency-text="resolveSpecimenBarcodeUrgencyText(row.priorityEnum)"
                :apply-form-no="
                  isServiceApplyFormGroupStart(row, $index, getTableRows())
                    ? row.applyFormNo
                    : undefined
                "
              />
                </div>
            </template>
          </ElTableColumn>
          <ElTableColumn
            prop="lineTotalAmount"
            label="总金额"
            :width="adviceTableColWidth.amount"
              align="right"
              header-align="right"
            >
              <template #default="{ row }">
                <span v-if="!isAdviceSpacerRow(row)" class="advice-amount-text">{{
                  row.lineTotalAmount
                }}</span>
              </template>
            </ElTableColumn>
          <ElTableColumn
            prop="feeNatureText"
            label="费用性质"
            :width="adviceTableColWidth.feeNature"
            align="center"
            show-overflow-tooltip
          >
            <template #default="{ row }">
                <span v-if="!isAdviceSpacerRow(row) && !row.isEditor">{{
                  row.feeNatureText || '—'
                }}</span>
            </template>
          </ElTableColumn>
          <ElTableColumn
            prop="chargeStatus"
            label="费用状态"
            :width="adviceTableColWidth.chargeStatus"
            align="center"
          >
            <template #default="{ row }">
                <ElTag
                  v-if="!isAdviceSpacerRow(row)"
                  :type="getAdviceChargeStatusTagType(row)"
                  effect="light"
                >
                {{ row.chargeStatus }}
              </ElTag>
            </template>
          </ElTableColumn>
          <ElTableColumn
            prop="diagnosisSummary"
            label="诊断"
            :width="adviceTableColWidth.diagnosis"
            align="center"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              <AdviceDiagnosisSummaryCell
                  v-if="!isAdviceSpacerRow(row) && !row.isEditor"
                :diagnosis-summary="row.diagnosisSummary"
                :encounter-diagnosis-ids="row.encounterDiagnosisIds"
                :diagnosis-items="diagnosisItemsForList"
              />
            </template>
          </ElTableColumn>
          <ElTableColumn
            prop="orderingDoctor"
            label="开立医生"
            :width="adviceTableColWidth.doctor"
            align="center"
            show-overflow-tooltip
            >
              <template #default="{ row }">
                <span v-if="!isAdviceSpacerRow(row)">{{ row.orderingDoctor }}</span>
              </template>
            </ElTableColumn>
          <ElTableColumn
            prop="skinTestText"
            label="皮试"
            :width="adviceTableColWidth.skinTest"
            align="center"
          >
            <template #default="{ row }">
                <template v-if="!isAdviceSpacerRow(row)">
              <ElTag
                v-if="getSkinTestDisplayTagType(row)"
                :type="getSkinTestDisplayTagType(row)!"
                effect="light"
              >
                {{ row.skinTestText }}
              </ElTag>
              <span v-else>{{ row.skinTestText }}</span>
                </template>
            </template>
          </ElTableColumn>
        </ElTable>
        </div>

        <div class="advice-fee-bar" aria-label="状态筛选与本诊费用汇总">
          <div class="advice-fee-bar__filters" role="group" aria-label="状态筛选">
            <div class="advice-fee-bar__filter-group" role="group" aria-label="签发状态">
              <span class="advice-fee-bar__filter-label">签发</span>
              <ElCheckboxGroup v-model="statusFilterCodes" class="advice-status-checkboxes">
                <ElCheckbox
                  v-for="opt in STATUS_FILTER_OPTIONS"
                  :key="`st-${opt.value}`"
                  :label="opt.value"
                  :value="opt.value"
                >
                  {{ opt.label }}
                </ElCheckbox>
              </ElCheckboxGroup>
            </div>
            <span class="advice-fee-bar__filter-sep" aria-hidden="true"></span>
            <div class="advice-fee-bar__filter-group" role="group" aria-label="费用状态">
              <span class="advice-fee-bar__filter-label">费用</span>
              <ElCheckboxGroup v-model="chargeStatusFilterCodes" class="advice-status-checkboxes">
                <ElCheckbox
                  v-for="opt in CHARGE_STATUS_FILTER_OPTIONS"
                  :key="`ch-${opt.value}`"
                  :label="opt.value"
                  :value="opt.value"
                >
                  {{ opt.label }}
                </ElCheckbox>
              </ElCheckboxGroup>
            </div>
          </div>
          <div class="advice-fee-bar__summary">
            <span class="advice-fee-bar__item">
              <span class="advice-fee-bar__label">药品</span>
              <strong class="advice-fee-bar__value">{{ adviceListFeeSummary.medication }}</strong>
            </span>
            <span class="advice-fee-bar__item">
              <span class="advice-fee-bar__label">耗材</span>
              <strong class="advice-fee-bar__value">{{ adviceListFeeSummary.device }}</strong>
            </span>
            <span class="advice-fee-bar__item">
              <span class="advice-fee-bar__label">诊疗</span>
              <strong class="advice-fee-bar__value">{{ adviceListFeeSummary.clinical }}</strong>
            </span>
            <span class="advice-fee-bar__divider" aria-hidden="true"></span>
            <span class="advice-fee-bar__item advice-fee-bar__item--total">
              <span class="advice-fee-bar__label">总费用</span>
              <strong class="advice-fee-bar__value">{{ adviceListFeeSummary.total }}</strong>
            </span>
          </div>
        </div>
      </div>
    </div>

    <HistoryAdviceDrawer
      v-model:open="historyAdviceDrawerVisible"
      :patient-id="patientId"
      :encounter-id="encounterId"
      @reuse="handleHistoryAdviceReuse"
    />

    <SaveAsOrderTemplateDialog
      v-model:open="saveAsOrderTemplateDialogVisible"
      :patient-id="patientId"
      :encounter-id="encounterId"
      :advice-rows="saveOrderTemplateAdviceRows"
      @saved="handleSaveAsOrderTemplateSaved"
    />

    <!-- 签发前绑定确认弹窗挂载点（resolveAndPersistAdviceDraftBindsAtSign） -->
    <AdviceDraftBindDialog />

    <OrderTemplateApplyConfirmDialog />

    <DetailAuditRemindDialog ref="detailAuditDialogRef" warn-type="1" />

    <Teleport to="body">
      <ul
        v-if="adviceContextMenuVisible"
        class="advice-row-context-menu"
        :style="{ left: `${adviceContextMenuX}px`, top: `${adviceContextMenuY}px` }"
        @mousedown.stop
      >
        <li
          class="advice-row-context-menu__item"
          :class="{ 'is-disabled': adviceMutationLoading }"
          @click="runAdviceContextCommand('edit', adviceMutationLoading)"
        >
          编辑
        </li>
        <li
          v-if="adviceContextMenuRow && isAdviceRowReportable(adviceContextMenuRow)"
          class="advice-row-context-menu__item advice-row-context-menu__item--emphasis"
          @click="runAdviceContextCommand('report')"
        >
          查看报告
        </li>
        <li class="advice-row-context-menu__divider" aria-hidden="true"></li>
        <li
          class="advice-row-context-menu__item advice-row-context-menu__item--emphasis"
          :class="{ 'is-disabled': adviceMutationLoading }"
          @click="runAdviceContextCommand('sign', adviceMutationLoading)"
        >
          签发
        </li>
        <li
          class="advice-row-context-menu__item"
          :class="{ 'is-disabled': adviceMutationLoading }"
          @click="runAdviceContextCommand('withdraw', adviceMutationLoading)"
        >
          撤回
        </li>
        <li
          class="advice-row-context-menu__item advice-row-context-menu__item--danger"
          :class="{ 'is-disabled': adviceMutationLoading }"
          @click="runAdviceContextCommand('delete', adviceMutationLoading)"
        >
          删除
        </li>
        <li class="advice-row-context-menu__divider" aria-hidden="true"></li>
        <li
          class="advice-row-context-menu__item"
          :class="{ 'is-disabled': historyAdviceApplyLoading }"
          @click="runAdviceContextCommand('copy', historyAdviceApplyLoading)"
        >
          复制
        </li>
        <li
          class="advice-row-context-menu__item"
          :class="{ 'is-disabled': adviceMutationLoading }"
          @click="runAdviceContextCommand('ungroup', adviceMutationLoading)"
        >
          拆组
        </li>
        <li
          class="advice-row-context-menu__item"
          :class="{ 'is-disabled': adviceMutationLoading }"
          @click="runAdviceContextCommand('assign', adviceMutationLoading)"
        >
          并组
        </li>
      </ul>
    </Teleport>
  </div>
</template>

<style scoped>
.advice-workspace-root {
  display: grid;
  /* 组套侧栏自带宽度并可收起，列宽随内容 */
  grid-template-columns: auto minmax(0, 1fr);
  min-height: 0;
}

.advice-workspace-root__template-panel {
  min-height: 0;
}

.advice-workspace-root__main {
  min-width: 0;
  min-height: 0;
}

/*
 * 工具条：满宽圆角条；左开立+操作，右历史/存组套；签发唯一实心；禁 small。
 */
.advice-workspace-toolbar {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  width: 100%;
  min-width: 0;
  overflow-x: auto;
}

.advice-workspace-toolbar__actions {
  display: flex;
  flex-wrap: nowrap;
  gap: 0;
  align-items: center;
  width: 100%;
  padding: 3px 8px;
  background: #fff;
  border: 1px solid #b0b5bf;
  border-radius: 8px;
}

.advice-chrome-group {
  display: inline-flex;
  flex-wrap: nowrap;
  gap: 2px;
  align-items: center;
  padding: 0;
  background: transparent;
}

/* 开立：条内连体分割，不再单独套框 */
.advice-chrome-group--open {
  gap: 0;
}

.advice-chrome-group--open .advice-chrome-btn {
  padding: 0 12px;
}

.advice-chrome-group--open .advice-chrome-btn + .advice-chrome-btn {
  position: relative;
  margin-left: 0;
  padding-left: 13px;
}

.advice-chrome-group--open .advice-chrome-btn + .advice-chrome-btn::before {
  content: '';
  position: absolute;
  top: 50%;
  left: 0;
  width: 1px;
  height: 14px;
  background: #b0b5bf;
  transform: translateY(-50%);
}

.advice-chrome-group + .advice-chrome-group {
  position: relative;
  margin-left: 8px;
  padding-left: 8px;
}

.advice-chrome-group + .advice-chrome-group::before {
  content: '';
  position: absolute;
  top: 50%;
  left: 0;
  width: 1px;
  height: 16px;
  background: #b0b5bf;
  transform: translateY(-50%);
}

/* 次要工具靠右（覆盖组间 margin-left） */
.advice-chrome-group + .advice-chrome-group--aside {
  margin-left: auto;
}

.advice-chrome-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: var(--el-component-size, 32px);
  padding: 0 10px;
  border: none;
  border-radius: 4px;
  background: transparent;
  color: var(--el-text-color-primary);
  /* 字号加大；高度仍跟默认组件高，不改整体尺寸 */
  font-size: 16px;
  font-weight: 500;
  line-height: 1;
  white-space: nowrap;
  cursor: pointer;
  transition: background-color 0.15s ease, color 0.15s ease;
}

.advice-chrome-btn__ico {
  flex-shrink: 0;
  font-size: 16px;
  color: currentColor;
}

.advice-chrome-btn:hover:not(:disabled) {
  background: color-mix(in srgb, var(--el-color-primary) 8%, #fff);
  color: var(--el-color-primary);
}

.advice-chrome-btn:disabled {
  color: var(--el-text-color-disabled);
  cursor: not-allowed;
  background: transparent;
}

.advice-chrome-btn.is-loading,
.advice-chrome-btn__ico.is-loading {
  cursor: wait;
}

.advice-chrome-btn__ico.is-loading {
  animation: advice-chrome-spin 0.8s linear infinite;
}

@keyframes advice-chrome-spin {
  to {
    transform: rotate(360deg);
  }
}

/* 签发：主色字强调，不实心填底 */
.advice-chrome-btn--emphasis {
  color: var(--el-color-primary);
  font-weight: 600;
  background: transparent;
}

.advice-chrome-btn--emphasis:hover:not(:disabled) {
  color: var(--el-color-primary);
  background: color-mix(in srgb, var(--el-color-primary) 8%, #fff);
}

.advice-chrome-btn--emphasis:disabled {
  color: var(--el-color-primary-light-5);
  background: transparent;
  opacity: 0.7;
}

.advice-chrome-btn--danger {
  color: var(--el-color-danger);
}

.advice-chrome-btn--danger:hover:not(:disabled) {
  color: var(--el-color-danger);
  background: var(--el-color-danger-light-9);
}

.advice-list-stage.is-composing {
  box-shadow: inset 0 3px 0 var(--el-color-primary);
}

.advice-list-stage :deep(.el-loading-mask) {
  border-radius: 6px;
}

.advice-list-stage {
  min-height: 0;
  border-radius: 4px;
  background: var(--el-fill-color-light);
}

.advice-list-stage__table {
  min-height: 0;
  padding: 0;
}

/*
 * 圆角卡：线 #b0b5bf / 1px / 圆角 4；卡间 4px；列间短竖隔。
 */
.advice-table--card-list.el-table {
  --advice-card-line: #b0b5bf;
  --advice-card-radius: 8px;
  --el-table-header-bg-color: #f5f7fa;
  --el-table-header-text-color: #303133;
  --el-table-bg-color: transparent;
  --el-table-tr-bg-color: transparent;
  --el-table-row-hover-bg-color: var(--el-color-primary-light-9);
  --el-table-border-color: transparent;
  font-size: 14px;
}

.advice-table--card-list :deep(.el-table__inner-wrapper::before),
.advice-table--card-list :deep(.el-table__border-left-patch),
.advice-table--card-list :deep(.el-table__border-right-patch) {
  display: none !important;
}

.advice-table :deep(.el-table__header th.el-table__cell) {
  padding-top: 6px;
  padding-bottom: 6px;
  color: #303133;
  font-weight: 600;
  background-color: #f5f7fa !important;
  border-top: 1px solid #b0b5bf !important;
  border-bottom: 1px solid #b0b5bf !important;
}

.advice-table :deep(.el-table__header .cell) {
  white-space: nowrap;
  line-height: 20px;
}

/* 表头列间短竖隔 */
.advice-table
  :deep(.el-table__header th.el-table__cell:not(:last-child)) {
  position: relative;
}

.advice-table
  :deep(.el-table__header th.el-table__cell:not(:last-child)::after) {
  content: '';
  position: absolute;
  top: 50%;
  right: 0;
  z-index: 1;
  width: 1px;
  height: 14px;
  background: #b0b5bf;
  transform: translateY(-50%);
  pointer-events: none;
}

.advice-table :deep(tr.advice-table__gap-row) {
  height: 4px !important;
  max-height: 4px !important;
  line-height: 0;
}

.advice-table :deep(tr.advice-table__gap-row > td.el-table__cell) {
  height: 4px !important;
  min-height: 0 !important;
  max-height: 4px !important;
  padding: 0 !important;
  border: none !important;
  background: transparent !important;
  line-height: 0;
  vertical-align: middle;
}

.advice-table :deep(tr.advice-table__gap-row > td.el-table__cell > .cell) {
  padding: 0 !important;
  min-height: 0 !important;
  max-height: 0 !important;
  line-height: 0 !important;
  font-size: 0 !important;
  overflow: hidden !important;
}

.advice-table :deep(tr.advice-table__gap-row .el-checkbox) {
  display: none !important;
  width: 0 !important;
  height: 0 !important;
  margin: 0 !important;
  padding: 0 !important;
}

.advice-table--card-list :deep(tr.advice-table__body-row > td.el-table__cell) {
  padding-top: 4px;
  padding-bottom: 4px;
  background-color: var(--el-bg-color) !important;
  color: var(--el-text-color-primary);
  vertical-align: middle;
}

.advice-table--card-list
  :deep(tr.advice-table__body-row > td.el-table__cell > .cell) {
  padding-top: 2px;
  padding-bottom: 2px;
  line-height: 1.4;
}

.advice-table--card-list :deep(tr.advice-table__body-row--first > td.el-table__cell) {
  border-top: 1px solid var(--advice-card-line);
}

.advice-table--card-list :deep(tr.advice-table__body-row--last > td.el-table__cell) {
  border-bottom: 1px solid var(--advice-card-line);
}

/* 左边线 / 左圆角：落在多选列（首列） */
.advice-table--card-list
  :deep(tr.advice-table__body-row > td.el-table__cell:first-child) {
  border-left: 1px solid var(--advice-card-line);
  border-top-left-radius: var(--advice-card-radius);
  border-bottom-left-radius: var(--advice-card-radius);
}

.advice-table--card-list :deep(tr.advice-table__body-row > td.el-table__cell:last-child) {
  border-right: 1px solid var(--advice-card-line);
}

.advice-table--card-list
  :deep(tr.advice-table__body-row--first > td.el-table__cell:last-child) {
  border-top-right-radius: var(--advice-card-radius);
}

.advice-table--card-list
  :deep(tr.advice-table__body-row--last > td.el-table__cell:last-child) {
  border-bottom-right-radius: var(--advice-card-radius);
}

/* 表体列间短竖隔 */
.advice-table--card-list
  :deep(
    .el-table__body
      tr.advice-table__body-row
      > td.el-table__cell:not(:last-child)
  ) {
  position: relative;
}

.advice-table--card-list
  :deep(
    .el-table__body
      tr.advice-table__body-row
      > td.el-table__cell:not(:last-child)::after
  ) {
  content: '';
  position: absolute;
  top: 50%;
  right: 0;
  z-index: 1;
  width: 1px;
  height: 14px;
  background: #b0b5bf;
  transform: translateY(-50%);
  pointer-events: none;
}

.advice-table--card-list
  :deep(tr.advice-table__body-row:hover > td.el-table__cell) {
  background-color: color-mix(in srgb, var(--el-color-primary) 6%, #fff) !important;
}

/* 勾选 / 单击选中：行底变色（L2 选中 12% 混白） */
.advice-table--card-list
  :deep(tr.advice-table__body-row.is-selected > td.el-table__cell) {
  background-color: color-mix(in srgb, var(--el-color-primary) 12%, #fff) !important;
}

.advice-table--card-list
  :deep(tr.advice-table__body-row.is-selected:hover > td.el-table__cell) {
  background-color: color-mix(in srgb, var(--el-color-primary) 14%, #fff) !important;
}

/* 检查/检验行：光标提示可右键看报告 */
.advice-table--card-list :deep(tr.advice-table__body-row.is-reportable) {
  cursor: context-menu;
}

.advice-amount-text {
  color: var(--el-color-primary);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.advice-fee-bar {
  display: flex;
  flex-shrink: 0;
  flex-wrap: nowrap;
  gap: 8px 12px;
  align-items: center;
  justify-content: space-between;
  margin: 0;
  padding: 6px 12px;
  border-top: 1px solid #b0b5bf;
  border-radius: 0;
  background: var(--el-bg-color);
  font-size: 13px;
  line-height: 20px;
}

.advice-fee-bar__filters {
  display: inline-flex;
  flex-wrap: nowrap;
  gap: 8px 10px;
  align-items: center;
  min-width: 0;
}

.advice-fee-bar__filter-group {
  display: inline-flex;
  flex-wrap: nowrap;
  gap: 4px 6px;
  align-items: center;
  min-width: 0;
}

.advice-fee-bar__filter-label {
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-weight: 600;
  white-space: nowrap;
}

.advice-fee-bar__filter-sep {
  flex-shrink: 0;
  width: 1px;
  height: 14px;
  background: #b0b5bf;
}

.advice-status-checkboxes {
  display: inline-flex;
  flex-wrap: nowrap;
  gap: 0 8px;
  align-items: center;
}

.advice-status-checkboxes :deep(.el-checkbox) {
  margin-right: 0;
  height: auto;
  white-space: nowrap;
}

.advice-status-checkboxes :deep(.el-checkbox__label) {
  padding-left: 4px;
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-weight: 400;
  line-height: 20px;
}

.advice-fee-bar__summary {
  display: inline-flex;
  flex-shrink: 0;
  flex-wrap: nowrap;
  gap: 8px 12px;
  align-items: baseline;
  justify-content: flex-end;
  margin-left: auto;
  white-space: nowrap;
}

.advice-fee-bar__item {
  display: inline-flex;
  gap: 6px;
  align-items: baseline;
}

.advice-fee-bar__label {
  color: var(--el-text-color-regular);
}

.advice-fee-bar__value {
  color: var(--el-text-color-primary);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.advice-fee-bar__item--total .advice-fee-bar__label {
  color: var(--el-text-color-primary);
  font-weight: 600;
}

.advice-fee-bar__item--total .advice-fee-bar__value {
  color: var(--el-color-primary);
  font-size: 15px;
  font-weight: 600;
}

.advice-fee-bar__divider {
  width: 1px;
  height: 14px;
  background: #b0b5bf;
}

/* 内容列：主名/剂量一级色；辅行主题蓝；边距保持紧凑 */
.advice-table :deep(td.advice-content-col > .cell) {
  word-break: normal;
  overflow-wrap: normal;
}

.advice-table :deep(.drug-main-text) {
  color: var(--el-text-color-primary) !important;
  font-size: 14px;
  font-weight: 600;
}

.advice-table :deep(.group-drug-dose) {
  color: var(--el-text-color-primary) !important;
  font-size: 14px;
}

.advice-table :deep(.advice-order-extension-text),
.advice-table :deep(.advice-order-extension-row__time),
.advice-table :deep(.group-drug-shared),
.advice-table :deep(.normal-drug-shared) {
  color: var(--el-color-primary) !important;
  font-size: 13px;
  line-height: 1.4;
}

.advice-table :deep(.advice-order-line-row) {
  line-height: 1.4;
}

.advice-table :deep(.normal-drug-shared),
.advice-table :deep(.group-drug-shared) {
  margin-top: 0;
  padding-top: 2px;
}

.advice-table :deep(.normal-content-cell),
.advice-table :deep(.group-content-cell) {
  gap: 2px;
}

/* 成组药品行间距略拉开一点，整体仍保持紧凑 */
.advice-table :deep(.group-drug-list) {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.advice-table :deep(.el-table__inner-wrapper) {
  display: flex;
  flex-direction: column;
  height: 100%;
}

.advice-table :deep(.el-table__header-wrapper) {
  flex-shrink: 0;
}

/* 就地编辑行：不要圆角卡皮，避免和录入卡双边框叠在一起 */
.advice-table--card-list :deep(tr.advice-table__editor-row > td.el-table__cell) {
  padding: 0;
  background: transparent !important;
  border: 0 !important;
  box-shadow: none;
  /* 状态列 align=center，合并后不能把录入卡正文带成居中 */
  text-align: left !important;
}

.advice-table--card-list :deep(tr.advice-table__editor-row > td.el-table__cell::after) {
  display: none;
}

.advice-table :deep(.advice-editor-cell .cell) {
  padding: 0 !important;
  overflow: visible !important;
  text-align: left !important;
}

.advice-table :deep(.advice-editor-cell) {
  overflow: visible !important;
  text-align: left !important;
}

.advice-composer-dock {
  margin: 0;
  overflow: visible;
  text-align: left;
  background: var(--el-bg-color);
  border: 1px solid #b0b5bf;
  border-radius: 4px;
}

/* 追加药品 / 下拉加行时由内容撑开，禁止面板内滚动条 */
.advice-composer-dock__body {
  padding: 8px 10px 6px;
  overflow: visible;
}

/* 删除行淡出（Deleting an Object） */
.advice-table :deep(tr.advice-table__body-row.is-leaving > td.el-table__cell) {
  opacity: 0.15;
  transition:
    opacity 0.18s ease-in,
    background-color 0.18s ease-in;
  background: color-mix(in srgb, var(--el-color-danger) 8%, #fff) !important;
}

/*
 * 有数据刷新：保留旧列表可见，仅轻微降透明（stale-while-revalidate），
 * 禁止白遮罩把整表刷白。
 */
.advice-list-stage.is-refreshing .advice-table :deep(.el-table__body-wrapper) {
  opacity: 0.72;
  transition: opacity 0.2s ease;
  pointer-events: none;
}

.advice-table :deep(.el-table__body-wrapper) {
  flex: 1 1 auto;
  min-height: 0;
  overflow-x: auto;
  overflow-y: auto;
  background: var(--el-fill-color-light);
}

.advice-table :deep(.el-table__empty-block) {
  background: var(--el-fill-color-light);
}

.advice-table--card-list :deep(tr.advice-table__body-row) {
  cursor: context-menu;
}
</style>

<style>
/* Teleport 到 body，不可 scoped */
.advice-row-context-menu {
  position: fixed;
  z-index: 4000;
  min-width: 148px;
  margin: 0;
  padding: 4px 0;
  list-style: none;
  background: var(--el-bg-color-overlay);
  border: 1px solid #b0b5bf;
  border-radius: 4px;
  box-shadow: var(--el-box-shadow-light);
  user-select: none;
}

.advice-row-context-menu__item {
  padding: 8px 16px;
  color: var(--el-text-color-primary);
  font-size: 14px;
  line-height: 1.4;
  white-space: nowrap;
  cursor: pointer;
}

.advice-row-context-menu__item:hover:not(.is-disabled) {
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
}

.advice-row-context-menu__item--emphasis {
  color: var(--el-color-primary);
  font-weight: 600;
}

.advice-row-context-menu__item--danger {
  color: var(--el-color-danger);
}

.advice-row-context-menu__item--danger:hover:not(.is-disabled) {
  background: var(--el-color-danger-light-9);
  color: var(--el-color-danger);
}

.advice-row-context-menu__item.is-disabled {
  color: var(--el-text-color-disabled);
  cursor: not-allowed;
}

.advice-row-context-menu__divider {
  height: 1px;
  margin: 4px 0;
  background: #b0b5bf;
}
</style>
