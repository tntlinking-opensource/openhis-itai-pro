<script setup lang="ts">
import type { UseInpatientAdviceTabProps } from '../composables/use-inpatient-advice-tab';
import type { AdviceRowItem, InpatientAdviceTherapyType } from '../services/advice.types';
import type { InpatientAdviceQuickAction } from './inpatient-advice-quick-action.types';

import type { OrderTemplateHeaderItem } from '#/api/basic/order-template';
import type { AdviceRowItem as OutpatientAdviceRowItem } from '#/views/outpatient/doctor-station/advice/services/advice.types';
import type { ServiceApplyDocumentGroup } from '#/views/outpatient/doctor-station/service-apply/service-apply-doc-groups';

import {
  computed,
  h,
  nextTick,
  onBeforeUnmount,
  onMounted,
  onUnmounted,
  ref,
  watch,
} from 'vue';

import {
  ArrowDown,
  Box,
  CaretBottom,
  CaretTop,
  CircleCheck,
  Delete,
  Document,
  FirstAidKit,
  Monitor,
  Plus,
  RefreshLeft,
  Remove,
  SetUp,
} from '@element-plus/icons-vue';
import dayjs from 'dayjs';
import {
  ElButton,
  ElDatePicker,
  ElDropdown,
  ElDropdownItem,
  ElDropdownMenu,
  ElIcon,
  ElMessage,
  ElMessageBox,
  ElRadio,
  ElRadioGroup,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import {
  ORDER_TEMPLATE_APPLY_CONTEXT_DOCTOR,
  ORDER_TEMPLATE_KIND_TCM,
  ORDER_TEMPLATE_WORKSTATION_INPATIENT,
  previewOrderTemplateApplyApi,
} from '#/api/basic/order-template';
import {
  isLabOrExamCatalogCode,
  openLisPacsReportForEncounter,
} from '#/components/doctor-station/report-query/open-lis-pacs-report';
import AdviceOrderDisplayCell from '#/components/outpatient/advice-order-display-cell.vue';
import { useAuthStore } from '#/store';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { resolveSpecimenBarcodeUrgencyText } from '#/utils/print/constants/service-request-priority';
import { INPATIENT_ANESTH_APPLY_FORM_ENABLED } from '#/views/inpatient/surgery-anesth/inpatient-surgery-anesth-apply.config';
import { INPATIENT_SURGERY_ANESTH_ENABLED } from '#/views/inpatient/surgery-anesth/inpatient-surgery-anesth.config';
import { INPATIENT_SURGERY_APPLY_FORM_ENABLED } from '#/views/inpatient/surgery-anesth/inpatient-surgery-apply.config';
import AdviceDraftBindDialog from '#/views/outpatient/doctor-station/advice/components/advice-draft-bind-dialog.vue';
import OrderTemplateSidePanel from '#/views/outpatient/doctor-station/advice/components/order-template-side-panel.vue';

import { useInpatientAdviceTab } from '../composables/use-inpatient-advice-tab';
import {
  adviceTherapyTypeClass,
  flattenAdviceRowsForResourceOps,
  getSkinTestDisplayTagType,
  resolveAdviceTherapyTypeText,
} from '../services/advice-list';
import { resolveDefaultInpatientAdviceTherapyType, rowLooksDraft } from '../services/advice-row';
import {
  collectInpatientAdviceClipboardLines,
  expandServiceApplyFormsInSelection,
  replaceInpatientAdviceClipboard,
  useInpatientAdviceClipboardLines,
} from '../services/inpatient-advice-clipboard';
import {
  InpatientAdviceClipboardPasteError,
  pasteInpatientAdviceClipboard,
} from '../services/inpatient-advice-clipboard-paste.service';
import {
  applyOrderTemplateToAdviceDraft,
  OrderTemplateApplyError,
} from '../services/order-template-apply.service';
import AdviceEditCard from './advice-edit-card.vue';
import InpatientAdviceExecutionRecordDialog from './inpatient-advice-execution-record-dialog.vue';
import SaveAsOrderTemplateDialog from './save-as-order-template-dialog.vue';
import WesternAdviceCollapsed from './western-advice-collapsed.vue';
import WesternAdviceDetailForm from './western-advice-detail-form.vue';

defineOptions({ name: 'InpatientDoctorStationAdviceWorkspace' });

const props = withDefaults(defineProps<UseInpatientAdviceTabProps>(), {
  encounterId: '',
  forceWriteDisabled: false,
  patientId: '',
  defaultTimeSortOrder: undefined,
  includeTcmPrescriptions: false,
  showExecutionRecord: false,
  allowSettledEntrustCorrection: false,
});

const emit = defineEmits<{
  editServiceApply: [group: ServiceApplyDocumentGroup];
  quickAction: [action: InpatientAdviceQuickAction];
}>();

const authStore = useAuthStore();
/** 编辑卡开立科室：嘱托强制用此值写执行科，禁止目录医院根 */
const editorOrganizationUnitId = computed(() => {
  const orgRaw = authStore.getSelectedOrganization();
  if (orgRaw === null || orgRaw === undefined) {
    return '';
  }
  return String(orgRaw).trim();
});
const orderTemplateSidePanelRef = ref<InstanceType<typeof OrderTemplateSidePanel> | null>(null);
const orderTemplateApplyLoading = ref(false);
const adviceClipboardPasteLoading = ref(false);
const adviceClipboardLines = useInpatientAdviceClipboardLines();
/** 粘贴后短暂高亮的 requestId（成组成员任一命中即整行闪） */
const pasteHighlightRequestIds = ref<string[]>([]);
/** 高亮定时器；卸载或再次粘贴时清理 */
let pasteHighlightTimer: ReturnType<typeof setTimeout> | undefined;
const saveAsOrderTemplateDialogVisible = ref(false);
/** 执行记录弹窗可见（仅病案首页医嘱侧栏） */
const executionRecordVisible = ref(false);
/** 当前行医嘱 requestId（成组则含成员）；必填，按单行打开 */
const executionRecordFilterRequestIds = ref<string[]>([]);
/** 操作列是否展示（执行记录或改错任一开启） */
const showAdviceRowActions = computed(
  () => props.showExecutionRecord || props.allowSettledEntrustCorrection,
);

const {
  adviceMutationLoading,
  adviceTableRef,
  adviceWorkspaceTableLoading,
  adviceWriteDisabled,
  buildServiceApplyEditGroup,
  calcDrugLineTotalFee,
  feeNatureOptions,
  editorForm,
  editorInitialGroup,
  editorOpening,
  editorSessionNonce,
  encounterId,
  getAdviceStatusTagClass,
  getAdviceStatusTagType,
  getCellClassName,
  getTableRows,
  handleAdd,
  handleAddEntrust,
  handleCloseEditor,
  handleDelete,
  handleDeleteDrugInEditor,
  handleEditorDirtyChange,
  handleMedicationAssignGroup,
  handleMedicationUngroup,
  handleRowDblclick: handleAdviceRowDblclick,
  handleSaveGroup,
  handleSign,
  handleSpanMethod,
  handleWithdraw,
  handleStopLongTerm,
  handleCancelStopLongTerm,
  handleAppendSkinTest,
  handleChangeDose,
  handleOpenSettledEntrustCorrection,
  isSettledEntrustCorrectionEligible,
  entrustCorrectionMode,
  entrustCorrectionOpenedTimeRaw,
  entrustCorrectionStopTimeRaw,
  entrustCorrectionStopTimeEditable,
  changeDoseMode,
  changeDoseStopTime,
  changeDoseStopTimeEditable,
  canEditOpenedBusinessTime,
  canEditStopBusinessTime,
  beginInlineBusinessTimeEdit,
  bindInlineBusinessTimePickerRef,
  confirmInlineBusinessTime,
  handleBatchChangeOpenedBusinessTime,
  resolveBatchOpenedBusinessTimeTargets,
  handleBatchChangeStopBusinessTime,
  resolveBatchStopBusinessTimeTargets,
  handleInlineBusinessTimeVisible,
  inlineBusinessTimeEdit,
  isInlineBusinessTimeEditing,
  listTherapyFilter,
  loadAdviceInit,
  medicationRateOptions,
  dayTimesCountByRateCode,
  medicationRouteOptions,
  medicationSpeedOptions,
  onAdviceSelectionChange,
  tableSelection,
  orderSelectExpandNonce,
  orderSelectFocusNonce,
  patientId,
  productColumns,
  queryProductOptions,
  reload,
  setListTherapyFilter,
  showEditor,
  validateWesternRow,
  timeSortOrder,
  toggleTimeSortOrder,
} = useInpatientAdviceTab(props);

/**
 * 双击编辑时锚定的原行 key：用录入卡替换该行（就地展开）；
 * 空表示新增，录入卡插在表顶。
 */
const composerAnchorRowKey = ref('');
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

/** 开立编辑卡默认治疗类型：与列表右上角筛选一致；「全部」回落长期 */
const defaultEditorTherapyType = computed(() =>
  resolveDefaultInpatientAdviceTherapyType(listTherapyFilter.value),
);

/** 列表右上角：全部 / 长期 / 临时 / 出院带药 */
const therapyFilterOptions: Array<{
  label: string;
  value: '' | InpatientAdviceTherapyType;
}> = [
  { label: '全部', value: '' },
  { label: '长期', value: 'LONG_TERM' },
  { label: '临时', value: 'TEMPORARY' },
  { label: '出院带药', value: 'DISCHARGE_MEDICATION' },
];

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

/**
 * 对齐门诊发药列表：表头下先空一截，业务块之间透明间隔。
 * 每条展示行（含就地编辑行）自成一张卡。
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
 * 业务行 + 行间隔。
 * 录入打开时：双击锚点行替换成编辑卡；新增无锚点则插在表顶。
 */
const displayTableRows = computed((): AdviceTableDisplayRow[] => {
  const business = getTableRows().filter((r) => !r.isEditor);
  if (!composerDockOpen.value) {
    return withAdviceRowSpacers(business);
  }
  return withAdviceRowSpacers(spliceComposerEditorRow(business));
});

/** 录入关闭后清掉行锚点，避免下次新增误替换旧行 */
watch(composerDockOpen, (open) => {
  if (!open) {
    composerAnchorRowKey.value = '';
  }
});

/** 检查/检验行：可右键查看报告 */
function isAdviceRowReportable(row: AdviceTableDisplayRow): boolean {
  if (isAdviceSpacerRow(row) || row.isEditor) return false;
  return isLabOrExamCatalogCode(row.catalogCategoryCode);
}

/** 行 class：间隔行压平；业务行圆角卡；勾选/报告行；粘贴命中短暂高亮 */
const adviceRowClassName = computed(() => {
  const selectedKeys = new Set(tableSelection.value.map((item) => item.key));
  const pasteIds = new Set(pasteHighlightRequestIds.value);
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
    // 粘贴新增行：短暂高亮定位
    if (pasteIds.size > 0 && adviceRowTouchesRequestIds(row, pasteIds)) {
      classes.push('is-paste-flash');
    }
    return classes.join(' ');
  };
});

/**
 * 单击业务行：切换该行勾选（保留多选，不清空其它已选）。
 * 勾选列自身点击不重复处理。对齐门诊医嘱列表。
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

/** 起止时间可编辑才 stop；否则放行到行点击勾选 */
function handleOpenedBusinessTimeClick(row: AdviceTableDisplayRow, event: MouseEvent) {
  if (!canEditOpenedBusinessTime(row)) return;
  event.stopPropagation();
  beginInlineBusinessTimeEdit('OPENED', row);
}

function handleStopBusinessTimeClick(row: AdviceTableDisplayRow, event: MouseEvent) {
  if (!canEditStopBusinessTime(row)) return;
  event.stopPropagation();
  beginInlineBusinessTimeEdit('STOP', row);
}

/** 草稿行 / 间隔行不可勾选 */
function isAdviceRowSelectable(row: AdviceTableDisplayRow) {
  if (isAdviceSpacerRow(row)) return false;
  return !row.isEditor;
}

/** 过滤间隔行后再回写 composable 勾选态 */
function handleAdviceSelectionChange(selection: AdviceTableDisplayRow[]) {
  onAdviceSelectionChange(selection.filter((row) => !isAdviceSpacerRow(row)) as AdviceRowItem[]);
}

/** 合并单元格：间隔行不合并；编辑行仍走 composable */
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

/** 申请单号 Tag：同单首行；回看时跳过间隔行 / 编辑行 */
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

/** 另存组套：当前列表非编辑行快照 */
const saveOrderTemplateAdviceRows = computed(() => getTableRows().filter((row) => !row.isEditor));

/** 另存成功后刷新侧栏（维护组套 + 另存模板合并列表） */
function handleSaveAsOrderTemplateSaved() {
  void orderTemplateSidePanelRef.value?.reloadTemplateList();
}

/**
 * 复制不依赖开立写权限：只读/出院查阅（如病案首页）仍可勾选写入剪贴板。
 * 粘贴仍受 adviceWriteDisabled 约束，只能落到可开立患者。
 */
const adviceCopyDisabled = computed(() => adviceClipboardPasteLoading.value);

/** 剪贴板有内容且当前患者可开立时允许粘贴 */
const advicePasteDisabled = computed(
  () =>
    adviceWriteDisabled.value ||
    adviceClipboardPasteLoading.value ||
    adviceClipboardLines.value.length === 0,
);

/** 勾选医嘱写入医生站剪贴板，供可开立患者粘贴；只读场景也允许；不可复制行跳过且不覆盖空结果 */
function handleCopySelectedAdvice() {
  if (adviceCopyDisabled.value) {
    return;
  }
  const selected = expandServiceApplyFormsInSelection(
    tableSelection.value.filter((row) => !row.isEditor),
    getTableRows(),
  );
  if (selected.length === 0) {
    ElMessage.warning('请先勾选要复制的医嘱');
    return;
  }
  const { lines, skippedCount } = collectInpatientAdviceClipboardLines(selected);
  if (lines.length === 0) {
    ElMessage.warning('勾选的医嘱不能复制（护理级别、转科、出院、皮试检查、耗材不支持）');
    return;
  }
  replaceInpatientAdviceClipboard(lines);
  if (skippedCount > 0) {
    ElMessage.success(`已复制 ${lines.length} 条，跳过 ${skippedCount} 条不可复制的医嘱`);
    return;
  }
  ElMessage.success(`已复制 ${lines.length} 条，可在可开立患者医嘱页粘贴`);
}

/** 收集列表行上的 requestId（成组展开成员） */
function collectAdviceRequestIds(rows: readonly AdviceRowItem[]): Set<string> {
  const ids = new Set<string>();
  for (const row of rows) {
    if (row.isEditor) {
      continue;
    }
    // 成组展示行拆成员，避免只记首条漏粘贴高亮
    const members = row.mergedAdviceRows?.length ? row.mergedAdviceRows : [row];
    for (const member of members) {
      const id = preserveApiIdForRequest(member.requestId);
      if (id) {
        ids.add(id);
      }
    }
  }
  return ids;
}

/** 行或其成组成员是否命中粘贴高亮 id */
function adviceRowTouchesRequestIds(row: AdviceRowItem, ids: ReadonlySet<string>): boolean {
  if (row.isEditor || ids.size === 0) {
    return false;
  }
  const members = row.mergedAdviceRows?.length ? row.mergedAdviceRows : [row];
  for (const member of members) {
    const id = preserveApiIdForRequest(member.requestId);
    if (id && ids.has(id)) {
      return true;
    }
  }
  return false;
}

/** 清除粘贴高亮与定时器 */
function clearPasteAdviceHighlight() {
  pasteHighlightRequestIds.value = [];
  if (pasteHighlightTimer !== undefined) {
    clearTimeout(pasteHighlightTimer);
    pasteHighlightTimer = undefined;
  }
}

/**
 * 粘贴刷新后：高亮新增行并滚到首条可见行。
 *
 * @param requestIds 本次粘贴相对粘贴前新增的 requestId
 */
async function flashAndLocatePastedAdviceRows(requestIds: string[]) {
  clearPasteAdviceHighlight();
  if (requestIds.length === 0) {
    return;
  }
  pasteHighlightRequestIds.value = requestIds;
  // 等表格按新 data + row-class 画完再滚
  await nextTick();
  await nextTick();
  const tableRoot = (adviceTableRef.value as { $el?: HTMLElement } | undefined)?.$el;
  const flashRow = tableRoot?.querySelector(
    '.el-table__body tr.is-paste-flash',
  ) as HTMLElement | null;
  // 列表可能因治疗类型筛选看不到新草稿：有 DOM 才滚
  flashRow?.scrollIntoView({ block: 'center', behavior: 'smooth' });
  pasteHighlightTimer = setTimeout(() => {
    pasteHighlightRequestIds.value = [];
    pasteHighlightTimer = undefined;
  }, 2400);
}

/** 把剪贴板写成当前患者的新草稿；成功后保留剪贴板，并定位高亮新行 */
async function handlePasteAdviceClipboard() {
  if (advicePasteDisabled.value) {
    return;
  }
  const encounter = preserveApiIdForRequest(encounterId.value);
  const patient = preserveApiIdForRequest(patientId.value);
  if (!encounter || !patient) {
    ElMessage.warning('请先选择患者');
    return;
  }
  const orgRaw = authStore.getSelectedOrganization();
  const organizationUnitId =
    orgRaw !== null && orgRaw !== undefined && String(orgRaw).trim() !== ''
      ? String(orgRaw)
      : undefined;
  // 粘贴前快照：刷新后差集即本次新增草稿
  const requestIdsBeforePaste = collectAdviceRequestIds(getTableRows());
  adviceClipboardPasteLoading.value = true;
  try {
    const result = await pasteInpatientAdviceClipboard({
      lines: adviceClipboardLines.value,
      encounterId: encounter,
      patientId: patient,
      organizationUnitId,
      feeNatureOptions: feeNatureOptions.value,
      medicationRateOptions: medicationRateOptions.value,
      medicationRouteOptions: medicationRouteOptions.value,
      listTherapyFilter: listTherapyFilter.value,
    });
    ElMessage.success(`已粘贴 ${result.appliedLineCount} 条草稿`);
    if (result.filterHint) {
      ElMessage.warning(result.filterHint);
    }
    await reload();
    const requestIdsAfterPaste = collectAdviceRequestIds(getTableRows());
    // 相对粘贴前多出来的 requestId，视为本次粘贴结果
    const createdRequestIds: string[] = [];
    for (const id of requestIdsAfterPaste) {
      if (!requestIdsBeforePaste.has(id)) {
        createdRequestIds.push(id);
      }
    }
    await flashAndLocatePastedAdviceRows(createdRequestIds);
  } catch (error) {
    if (error instanceof InpatientAdviceClipboardPasteError) {
      ElMessage.error(error.message);
    }
  } finally {
    adviceClipboardPasteLoading.value = false;
  }
}

onUnmounted(() => {
  clearPasteAdviceHighlight();
});

/** 打开另存为组套弹窗 */
function handleOpenSaveAsOrderTemplateDialog() {
  if (adviceWriteDisabled.value) {
    return;
  }
  if (!(patientId.value ?? '').trim()) {
    ElMessage.warning('请先选择患者');
    return;
  }
  if (!(encounterId.value ?? '').trim()) {
    ElMessage.warning('请先选择就诊');
    return;
  }
  saveAsOrderTemplateDialogVisible.value = true;
}

/** 双击：申请单草稿弹窗编辑；其余在该行就地展开录入卡 */
async function handleRowDblclick(row: AdviceTableDisplayRow) {
  if (adviceWriteDisabled.value) return;
  if (isAdviceSpacerRow(row) || row.isEditor) return;
  const applyGroup = buildServiceApplyEditGroup(row);
  if (applyGroup) {
    if (!rowLooksDraft(row)) {
      ElMessage.warning('已签发申请单请先撤回后再修改');
      return;
    }
    emit('editServiceApply', {
      applyFormNo: applyGroup.applyFormNo,
      lines: applyGroup.lines as unknown as OutpatientAdviceRowItem[],
    });
    return;
  }
  composerAnchorRowKey.value = String(row.key ?? '').trim();
  await handleAdviceRowDblclick(row);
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

/** 工具条新增：清空行锚点后在表顶展开录入卡 */
async function handleAddInPlace() {
  composerAnchorRowKey.value = '';
  await handleAdd();
  if (showEditor.value) {
    scrollComposerRowIntoView();
  }
}

/** 工具条嘱托：清空行锚点后在表顶展开录入卡 */
async function handleAddEntrustInPlace() {
  composerAnchorRowKey.value = '';
  await handleAddEntrust();
  if (showEditor.value) {
    scrollComposerRowIntoView();
  }
}

/** 结算后嘱托改错：在该行就地展开录入卡 */
async function handleOpenSettledEntrustCorrectionInPlace(row: AdviceRowItem) {
  composerAnchorRowKey.value = String(row.key ?? '').trim();
  await handleOpenSettledEntrustCorrection(row);
  if (!showEditor.value) {
    composerAnchorRowKey.value = '';
    return;
  }
  scrollComposerRowIntoView();
}

/**
 * 打开单条医嘱的执行记录（含成组成员 requestId）；仅病案首页入口。
 *
 * @param row 列表行；编辑卡行忽略
 */
function handleOpenExecutionRecord(row: AdviceRowItem) {
  if (!props.showExecutionRecord || row.isEditor) {
    return;
  }
  const enc = preserveApiIdForRequest(encounterId.value) || '';
  if (!enc) {
    ElMessage.warning('缺少就诊信息，无法查看执行记录');
    return;
  }
  // 成组行拆成成员 requestId，供护士执行历史按行过滤
  const flat = flattenAdviceRowsForResourceOps([row]);
  const requestIds: string[] = [];
  const seen = new Set<string>();
  for (const item of flat) {
    const rid = preserveApiIdForRequest(item.requestId) || '';
    if (rid && !seen.has(rid)) {
      seen.add(rid);
      requestIds.push(rid);
    }
  }
  if (requestIds.length === 0) {
    ElMessage.warning('当前行缺少医嘱主键，无法查看执行记录');
    return;
  }
  executionRecordFilterRequestIds.value = requestIds;
  executionRecordVisible.value = true;
}

defineExpose({
  loadAdviceInit,
  reload,
  handleAdd: handleAddInPlace,
  handleAddEntrust: handleAddEntrustInPlace,
  /** 当前开立时间正倒序（打印跟列表同序） */
  getTimeSortOrder: (): 'asc' | 'desc' => timeSortOrder.value,
});
/** 组套套用前选择长临/出院带药类型（默认与列表右上角筛选一致） */
async function promptInpatientTemplateTherapyType(): Promise<InpatientAdviceTherapyType | null> {
  const initial = defaultEditorTherapyType.value;
  let picked: InpatientAdviceTherapyType = initial;
  try {
    await ElMessageBox({
      title: '选择医嘱类型',
      message: h({
        setup() {
          const selected = ref<InpatientAdviceTherapyType>(initial);
          return () =>
            h('div', { class: 'ip-advice-template-therapy-prompt' }, [
              h('p', { style: 'margin: 0 0 12px' }, '组套套用后将以所选类型写入医嘱草稿，请确认。'),
              h(
                ElRadioGroup,
                {
                  modelValue: selected.value,
                  'onUpdate:modelValue': (v: boolean | number | string | undefined) => {
                    selected.value = String(v ?? '') as InpatientAdviceTherapyType;
                    picked = selected.value;
                  },
                },
                () => [
                  h(ElRadio, { label: 'LONG_TERM' }, () => '长期医嘱'),
                  h(ElRadio, { label: 'TEMPORARY' }, () => '临时医嘱'),
                  h(ElRadio, { label: 'DISCHARGE_MEDICATION' }, () => '出院带药'),
                ],
              ),
            ]);
        },
      }),
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      distinguishCancelAndClose: true,
      type: 'info',
    });
    return picked;
  } catch {
    return null;
  }
}

/** 勾选批量改开立时间：弹窗选同一时刻（默认秒为 00） */
async function promptBatchOpenedBusinessTime(): Promise<null | string> {
  let picked = dayjs().second(0).millisecond(0).format('YYYY-MM-DD HH:mm:ss');
  try {
    await ElMessageBox({
      title: '批量改开立时间',
      message: h({
        setup() {
          const value = ref(picked);
          return () =>
            h('div', { class: 'ip-advice-batch-opened-time-prompt' }, [
              h(
                'p',
                { style: 'margin: 0 0 12px; color: var(--el-text-color-regular)' },
                '所选医嘱将统一改为以下开立时间（不得早于入院、不得晚于出院）。',
              ),
              h(ElDatePicker, {
                modelValue: value.value,
                'onUpdate:modelValue': (v: unknown) => {
                  const next = String(v ?? '').trim();
                  value.value = next;
                  picked = next;
                },
                type: 'datetime',
                valueFormat: 'YYYY-MM-DD HH:mm:ss',
                format: 'YYYY-MM-DD HH:mm:ss',
                timeFormat: 'HH:mm:ss',
                clearable: false,
                teleported: true,
                style: 'width: 100%',
                popperClass: 'ip-advice-time-picker-popper',
              }),
            ]);
        },
      }),
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      distinguishCancelAndClose: true,
    });
    return picked.trim() || null;
  } catch {
    return null;
  }
}

/** 工具栏：批量改开立时间为同一时刻 */
async function handleToolbarBatchChangeOpenedTime() {
  if (adviceWriteDisabled.value) {
    return;
  }
  if (resolveBatchOpenedBusinessTimeTargets().length === 0) {
    ElMessage.warning('请勾选至少一条可改开立时间的医嘱');
    return;
  }
  const picked = await promptBatchOpenedBusinessTime();
  if (!picked) {
    return;
  }
  await handleBatchChangeOpenedBusinessTime(picked);
}

/** 勾选批量改停嘱时间：弹窗选同一时刻（默认秒为 00） */
async function promptBatchStopBusinessTime(): Promise<null | string> {
  let picked = dayjs().second(0).millisecond(0).format('YYYY-MM-DD HH:mm:ss');
  try {
    await ElMessageBox({
      title: '批量改停嘱时间',
      message: h({
        setup() {
          const value = ref(picked);
          return () =>
            h('div', { class: 'ip-advice-batch-stop-time-prompt' }, [
              h(
                'p',
                { style: 'margin: 0 0 12px; color: var(--el-text-color-regular)' },
                '所选已停嘱长期医嘱将统一改为以下停嘱时间（须晚于开立，且不得早于入院、不得晚于出院）。',
              ),
              h(ElDatePicker, {
                modelValue: value.value,
                'onUpdate:modelValue': (v: unknown) => {
                  const next = String(v ?? '').trim();
                  value.value = next;
                  picked = next;
                },
                type: 'datetime',
                valueFormat: 'YYYY-MM-DD HH:mm:ss',
                format: 'YYYY-MM-DD HH:mm:ss',
                timeFormat: 'HH:mm:ss',
                clearable: false,
                teleported: true,
                style: 'width: 100%',
                popperClass: 'ip-advice-time-picker-popper',
              }),
            ]);
        },
      }),
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      distinguishCancelAndClose: true,
    });
    return picked.trim() || null;
  } catch {
    return null;
  }
}

/** 工具栏：批量改停嘱时间为同一时刻 */
async function handleToolbarBatchChangeStopTime() {
  if (adviceWriteDisabled.value) {
    return;
  }
  if (resolveBatchStopBusinessTimeTargets().length === 0) {
    ElMessage.warning('请勾选至少一条可改停嘱时间的医嘱');
    return;
  }
  const picked = await promptBatchStopBusinessTime();
  if (!picked) {
    return;
  }
  await handleBatchChangeStopBusinessTime(picked);
}

/** 侧栏点击组套：确认长临后预览并套用至当前就诊草稿 */
async function handleOrderTemplateSelect(header: null | OrderTemplateHeaderItem) {
  if (!header || orderTemplateApplyLoading.value || adviceWriteDisabled.value) {
    return;
  }
  const orderTemplateId = preserveApiIdForRequest(header.orderTemplateId);
  const encounter = preserveApiIdForRequest(encounterId.value);
  const patient = preserveApiIdForRequest(patientId.value);
  if (!orderTemplateId || !encounter || !patient) {
    return;
  }
  // 与手动新增互斥：组套确认前先收起固定录入卡
  composerAnchorRowKey.value = '';
  if (showEditor.value) {
    handleCloseEditor();
  }
  const templateKind = String(header.templateKindEnum ?? '')
    .trim()
    .toUpperCase();
  if (templateKind === ORDER_TEMPLATE_KIND_TCM) {
    ElMessage.warning('中药组套暂不支持套用');
    orderTemplateSidePanelRef.value?.clearSelection();
    return;
  }
  const therapyTypeCode = await promptInpatientTemplateTherapyType();
  if (!therapyTypeCode) {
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
      workstationKindCode: ORDER_TEMPLATE_WORKSTATION_INPATIENT,
    });
    const lines = preview?.lines ?? [];
    const result = await applyOrderTemplateToAdviceDraft({
      templateKindEnum: preview?.header?.templateKindEnum ?? header.templateKindEnum,
      lines,
      encounterId: encounter,
      patientId: patient,
      organizationUnitId,
      therapyTypeCode,
      medicationRateOptions: medicationRateOptions.value,
      medicationRouteOptions: medicationRouteOptions.value,
      feeNatureOptions: feeNatureOptions.value,
      existingAdviceRows: getTableRows().filter((row) => !row.isEditor),
    });
    const therapyLabelMap: Record<InpatientAdviceTherapyType, string> = {
      LONG_TERM: '长期',
      TEMPORARY: '临时',
      DISCHARGE_MEDICATION: '出院带药',
    };
    const therapyLabel = therapyLabelMap[therapyTypeCode] ?? '临时';
    ElMessage.success(
      `已套用组套「${preview?.header?.name ?? header.name ?? ''}」为${therapyLabel}医嘱（${result.appliedLineCount} 项）`,
    );
    orderTemplateSidePanelRef.value?.clearSelection();
    await reload();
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

/** 「更多」菜单：本页操作或上抛主壳 */
type AdviceToolbarMoreCommand =
  | 'allergy'
  | 'anesthesia'
  | 'appendSkinTest'
  | 'assignGroup'
  | 'changeDose'
  | 'changeOpenedTime'
  | 'changeStopTime'
  | 'copy'
  | 'paste'
  | 'saveAsTemplate'
  | 'surgery'
  | 'ungroup';

const showSurgeryQuickAction = computed(
  () => INPATIENT_SURGERY_ANESTH_ENABLED && INPATIENT_SURGERY_APPLY_FORM_ENABLED,
);
const showAnesthesiaQuickAction = computed(
  () => INPATIENT_SURGERY_ANESTH_ENABLED && INPATIENT_ANESTH_APPLY_FORM_ENABLED,
);

async function handleToolbarMoreCommand(command: AdviceToolbarMoreCommand | string) {
  switch (command) {
    case 'changeOpenedTime': {
      await handleToolbarBatchChangeOpenedTime();
      return;
    }
    case 'changeStopTime': {
      await handleToolbarBatchChangeStopTime();
      return;
    }
    case 'appendSkinTest': {
      await handleAppendSkinTest();
      return;
    }
    case 'changeDose': {
      await handleChangeDose();
      return;
    }
    case 'ungroup': {
      await handleMedicationUngroup();
      return;
    }
    case 'assignGroup': {
      await handleMedicationAssignGroup();
      return;
    }
    case 'saveAsTemplate': {
      handleOpenSaveAsOrderTemplateDialog();
      return;
    }
    case 'copy': {
      handleCopySelectedAdvice();
      return;
    }
    case 'paste': {
      await handlePasteAdviceClipboard();
      return;
    }
    case 'allergy':
    case 'surgery':
    case 'anesthesia': {
      emit('quickAction', command);
      return;
    }
    default: {
      break;
    }
  }
}

/** 临时医嘱：起止列不展示「开/停」两行，仅开立时间+开立人 */
function isTemporaryTherapyRow(row: AdviceRowItem): boolean {
  return (
    String(row.therapyTypeCode ?? '')
      .trim()
      .toUpperCase() === 'TEMPORARY'
  );
}

/** 开立医生展示名（占位「—」不展示） */
function adviceOrderingDoctorLabel(row: AdviceRowItem): string {
  const name = String(row.orderingDoctor ?? '').trim();
  if (!name || name === '—') {
    return '';
  }
  return name;
}

/** 行右键菜单：坐标 + 可见性（Teleport 到 body） */
const adviceContextMenuVisible = ref(false);
const adviceContextMenuX = ref(0);
const adviceContextMenuY = ref(0);
/** 右键命中行（编辑走该行；签发/删除等走勾选，打开时已对齐勾选） */
const adviceContextMenuRow = ref<AdviceRowItem | null>(null);

type AdviceRowContextCommand =
  | 'appendSkinTest'
  | 'assignGroup'
  | 'changeDose'
  | 'changeOpenedTime'
  | 'changeStopTime'
  | 'copy'
  | 'delete'
  | 'edit'
  | 'paste'
  | 'report'
  | 'saveAsTemplate'
  | 'sign'
  | 'stop'
  | 'cancelStop'
  | 'ungroup'
  | 'withdraw';

/** 关闭行右键菜单 */
function closeAdviceContextMenu() {
  adviceContextMenuVisible.value = false;
  adviceContextMenuRow.value = null;
}

/** 定位菜单，避免贴边溢出 */
function positionAdviceContextMenu(event: MouseEvent) {
  const menuWidth = 168;
  const menuHeight = 520;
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
async function runAdviceContextCommand(command: AdviceRowContextCommand, disabled = false) {
  if (disabled) return;
  const row = adviceContextMenuRow.value;
  closeAdviceContextMenu();
  switch (command) {
    case 'edit': {
      if (row) await handleRowDblclick(row);
      return;
    }
    case 'report': {
      await handleViewAdviceReport(row);
      return;
    }
    case 'sign': {
      await handleSign();
      return;
    }
    case 'withdraw': {
      await handleWithdraw();
      return;
    }
    case 'stop': {
      await handleStopLongTerm();
      return;
    }
    case 'cancelStop': {
      await handleCancelStopLongTerm();
      return;
    }
    case 'delete': {
      await handleDelete();
      return;
    }
    case 'changeOpenedTime': {
      await handleToolbarBatchChangeOpenedTime();
      return;
    }
    case 'changeStopTime': {
      await handleToolbarBatchChangeStopTime();
      return;
    }
    case 'appendSkinTest': {
      await handleAppendSkinTest();
      return;
    }
    case 'changeDose': {
      await handleChangeDose();
      return;
    }
    case 'ungroup': {
      await handleMedicationUngroup();
      return;
    }
    case 'assignGroup': {
      await handleMedicationAssignGroup();
      return;
    }
    case 'copy': {
      handleCopySelectedAdvice();
      return;
    }
    case 'paste': {
      await handlePasteAdviceClipboard();
      return;
    }
    case 'saveAsTemplate': {
      handleOpenSaveAsOrderTemplateDialog();
      return;
    }
    default: {
      break;
    }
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
    if (target instanceof Element && target.closest('.ip-advice-row-context-menu')) {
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
</script>

<template>
  <div class="ip-advice-workspace-root h-full min-h-0">
    <OrderTemplateSidePanel
      ref="orderTemplateSidePanelRef"
      v-loading="orderTemplateApplyLoading"
      class="ip-advice-workspace-root__template-panel"
      allow-personal-delete
      :encounter-id="encounterId"
      :patient-id="patientId"
      @select="handleOrderTemplateSelect"
    />

    <div class="ip-advice-workspace flex h-full min-h-0 flex-col p-2">
      <div class="advice-workspace-toolbar mb-2 flex w-full flex-shrink-0 flex-wrap items-center gap-x-3 gap-y-2">
        <div class="advice-workspace-toolbar__actions min-w-0 flex-1">
          <div class="advice-chrome-group advice-chrome-group--open" role="group" aria-label="开立">
            <button
              type="button"
              class="advice-chrome-btn"
              :disabled="adviceWriteDisabled"
              @click="handleAddInPlace()"
            >
              <ElIcon class="advice-chrome-btn__ico"><Plus /></ElIcon>
              新增
            </button>
            <button
              type="button"
              class="advice-chrome-btn"
              :disabled="adviceWriteDisabled"
              @click="handleAddInPlace()"
            >
              <ElIcon class="advice-chrome-btn__ico"><Box /></ElIcon>
              输液
            </button>
            <button
              type="button"
              class="advice-chrome-btn"
              :disabled="adviceWriteDisabled"
              @click="emit('quickAction', 'lab')"
            >
              <ElIcon class="advice-chrome-btn__ico"><FirstAidKit /></ElIcon>
              检验
            </button>
            <button
              type="button"
              class="advice-chrome-btn"
              :disabled="adviceWriteDisabled"
              @click="emit('quickAction', 'exam')"
            >
              <ElIcon class="advice-chrome-btn__ico"><Monitor /></ElIcon>
              检查
            </button>
            <button
              type="button"
              class="advice-chrome-btn"
              :disabled="adviceWriteDisabled"
              @click="emit('quickAction', 'treatment')"
            >
              <ElIcon class="advice-chrome-btn__ico"><SetUp /></ElIcon>
              治疗
            </button>
            <button
              type="button"
              class="advice-chrome-btn"
              :disabled="adviceWriteDisabled"
              @click="handleAddEntrustInPlace()"
            >
              <ElIcon class="advice-chrome-btn__ico"><Document /></ElIcon>
              嘱托
            </button>
          </div>
          <div class="advice-chrome-group" role="group" aria-label="操作">
            <button
              type="button"
              class="advice-chrome-btn advice-chrome-btn--emphasis"
              :class="{ 'is-loading': adviceMutationLoading }"
              :disabled="adviceWriteDisabled || adviceMutationLoading"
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
              :disabled="adviceWriteDisabled || adviceMutationLoading"
              @click="handleWithdraw()"
            >
              <ElIcon class="advice-chrome-btn__ico"><RefreshLeft /></ElIcon>
              撤回
            </button>
            <button
              type="button"
              class="advice-chrome-btn advice-chrome-btn--danger"
              :disabled="adviceWriteDisabled || adviceMutationLoading"
              @click="handleStopLongTerm()"
            >
              <ElIcon class="advice-chrome-btn__ico"><Remove /></ElIcon>
              停嘱
            </button>
            <button
              type="button"
              class="advice-chrome-btn"
              :disabled="adviceWriteDisabled || adviceMutationLoading"
              @click="handleCancelStopLongTerm()"
            >
              <ElIcon class="advice-chrome-btn__ico"><RefreshLeft /></ElIcon>
              取消停嘱
            </button>
            <button
              type="button"
              class="advice-chrome-btn advice-chrome-btn--danger"
              :disabled="adviceWriteDisabled || adviceMutationLoading"
              @click="handleDelete()"
            >
              <ElIcon class="advice-chrome-btn__ico"><Delete /></ElIcon>
              删除
            </button>
            <ElDropdown
              class="advice-chrome-more"
              trigger="click"
              @command="handleToolbarMoreCommand"
            >
              <button type="button" class="advice-chrome-btn">
                更多
                <ElIcon class="advice-chrome-btn__ico"><ArrowDown /></ElIcon>
              </button>
              <template #dropdown>
                <ElDropdownMenu>
                  <ElDropdownItem command="changeOpenedTime" :disabled="adviceWriteDisabled">
                    改开立时间
                  </ElDropdownItem>
                  <ElDropdownItem command="changeStopTime" :disabled="adviceWriteDisabled">
                    改停嘱时间
                  </ElDropdownItem>
                  <ElDropdownItem command="appendSkinTest" :disabled="adviceWriteDisabled">
                    追加皮试
                  </ElDropdownItem>
                  <ElDropdownItem command="changeDose" :disabled="adviceWriteDisabled">
                    改量
                  </ElDropdownItem>
                  <ElDropdownItem command="ungroup" :disabled="adviceWriteDisabled">
                    拆组
                  </ElDropdownItem>
                  <ElDropdownItem command="assignGroup" :disabled="adviceWriteDisabled">
                    并组
                  </ElDropdownItem>
                  <ElDropdownItem
                    divided
                    command="saveAsTemplate"
                    :disabled="adviceWriteDisabled || orderTemplateApplyLoading"
                  >
                    另存为组套
                  </ElDropdownItem>
                  <ElDropdownItem command="copy" :disabled="adviceWriteDisabled">
                    复制
                  </ElDropdownItem>
                  <ElDropdownItem
                    command="paste"
                    :disabled="advicePasteDisabled"
                  >
                    粘贴
                  </ElDropdownItem>
                  <ElDropdownItem divided command="allergy">过敏史</ElDropdownItem>
                  <ElDropdownItem
                    v-if="showSurgeryQuickAction"
                    command="surgery"
                    :disabled="adviceWriteDisabled"
                  >
                    手术申请
                  </ElDropdownItem>
                  <ElDropdownItem
                    v-if="showAnesthesiaQuickAction"
                    command="anesthesia"
                    :disabled="adviceWriteDisabled"
                  >
                    麻醉申请
                  </ElDropdownItem>
                </ElDropdownMenu>
              </template>
            </ElDropdown>
          </div>
        </div>
        <div
          class="ip-advice-list-therapy-filter shrink-0"
          role="radiogroup"
          aria-label="医嘱类型筛选"
        >
          <button
            v-for="item in therapyFilterOptions"
            :key="item.value || 'ALL'"
            type="button"
            role="radio"
            class="ip-advice-list-therapy-filter__btn"
            :class="{ 'is-active': listTherapyFilter === item.value }"
            :aria-checked="listTherapyFilter === item.value"
            @click="setListTherapyFilter(item.value)"
          >
            {{ item.label }}
          </button>
        </div>
      </div>

      <div
        class="advice-list-stage flex min-h-0 flex-1 flex-col overflow-hidden"
        :class="{ 'is-composing': composerDockOpen }"
      >
        <div class="advice-list-stage__table min-h-0 flex-1 overflow-hidden">
        <ElTable
          ref="adviceTableRef"
          v-loading="adviceWorkspaceTableLoading"
          :data="displayTableRows"
          row-key="key"
          :span-method="resolveAdviceSpanMethod"
          :cell-class-name="resolveCellClassName"
          :row-class-name="adviceRowClassName"
          class="advice-table advice-table--card-list h-full"
          height="100%"
          @row-click="handleAdviceRowClick"
          @row-dblclick="handleRowDblclick"
          @row-contextmenu="handleAdviceRowContextmenu"
          @selection-change="handleAdviceSelectionChange"
        >
          <ElTableColumn
            type="selection"
            width="42"
            align="center"
            :selectable="isAdviceRowSelectable"
          />
          <ElTableColumn prop="status" label="状态" width="80" align="center">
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
                    :key="`${editorSessionNonce}-${defaultEditorTherapyType}`"
                    v-model="editorForm"
                    v-model:dose-change-stop-time="changeDoseStopTime"
                    v-model:correction-opened-time="entrustCorrectionOpenedTimeRaw"
                    v-model:correction-stop-time="entrustCorrectionStopTimeRaw"
                    :change-dose-mode="changeDoseMode"
                    :entrust-correction-mode="entrustCorrectionMode"
                    :correction-stop-time-editable="entrustCorrectionStopTimeEditable"
                    :default-therapy-type="defaultEditorTherapyType"
                    :dose-change-stop-time-editable="changeDoseStopTimeEditable"
                    :fee-nature-options="feeNatureOptions"
                    :encounter-id="encounterId"
                    :organization-unit-id="editorOrganizationUnitId"
                    :medication-rate-options="medicationRateOptions"
                    :day-times-count-by-rate-code="dayTimesCountByRateCode"
                    :medication-route-options="medicationRouteOptions"
                    :medication-speed-options="medicationSpeedOptions"
                    :order-select-expand-nonce="orderSelectExpandNonce"
                    :order-select-focus-nonce="orderSelectFocusNonce"
                    :patient-id="patientId"
                    :initial-group="editorInitialGroup"
                    :product-columns="productColumns"
                    :query-product-options="queryProductOptions"
                    :validate-row="validateWesternRow"
                    :save-loading="adviceMutationLoading"
                    @close="handleComposerClose"
                    @delete-drug="handleDeleteDrugInEditor"
                    @editor-dirty-change="handleEditorDirtyChange"
                    @save-group="handleSaveGroup"
                  >
                    <template #detail="scope">
                      <WesternAdviceDetailForm
                        :item="scope.item"
                        :fee-nature-options="feeNatureOptions"
                        :medication-rate-options="medicationRateOptions"
                        :medication-route-options="medicationRouteOptions"
                        :medication-speed-options="medicationSpeedOptions"
                        :calc-total-fee="calcDrugLineTotalFee"
                        @patch="scope.patch"
                      />
                    </template>
                    <template #collapsed="scope">
                      <WesternAdviceCollapsed
                        :item="scope.item"
                        :calc-total-fee="calcDrugLineTotalFee"
                        :medication-rate-options="medicationRateOptions"
                        :medication-route-options="medicationRouteOptions"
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
          <ElTableColumn prop="type" label="类型" width="128" align="center">
            <template #default="{ row }">
              <template v-if="!isAdviceSpacerRow(row)">
              <span>{{ row.type }}</span>
              <template v-if="resolveAdviceTherapyTypeText(row)">
                <span class="ip-advice-type-sep"> / </span>
                <span
                  class="ip-advice-therapy-text"
                  :class="adviceTherapyTypeClass(row.therapyTypeCode)"
                >
                  {{ resolveAdviceTherapyTypeText(row) }}
                </span>
              </template>
              </template>
            </template>
          </ElTableColumn>
          <ElTableColumn prop="content" label="医嘱内容" min-width="350">
            <template #default="{ row, $index }">
              <AdviceOrderDisplayCell
                v-if="!isAdviceSpacerRow(row)"
                :row-key="row.key"
                :group-items="row.groupItems"
                :service-apply-bound-rows="row.serviceApplyBoundRows"
                :content="row.content"
                :dosage-text="row.dosageText"
                :extension="row.extension"
                :tcm-flag="row.tcmFlag === true"
                :tcm-prescription-title="row.tcmPrescriptionTitle"
                :tcm-herb-lines="row.tcmHerbLines"
                :tcm-closing-meta="row.tcmClosingMeta"
                :tcm-decoction-text="row.tcmDecoctionText"
                :urgency-text="resolveSpecimenBarcodeUrgencyText(row.priorityEnum)"
                :apply-form-no="resolveApplyFormNoForDisplay(row, $index)"
              />
            </template>
          </ElTableColumn>
          <ElTableColumn prop="chrgitmLvText" label="项目类别" width="88" align="center">
            <template #default="{ row }">
              <span v-if="!isAdviceSpacerRow(row) && !row.isEditor">{{ row.chrgitmLvText || '—' }}</span>
            </template>
          </ElTableColumn>
          <ElTableColumn width="260" align="center">
            <template #header>
              <button
                type="button"
                class="ip-advice-time-sort-header"
                :title="
                  timeSortOrder === 'desc'
                    ? '当前：倒序（后开在上），点击切换为升序'
                    : '当前：升序（先开在上），点击切换为倒序'
                "
                @click.stop="toggleTimeSortOrder"
              >
                <span>起止时间</span>
                <span class="ip-advice-time-sort-header__carets" aria-hidden="true">
                  <ElIcon
                    class="ip-advice-time-sort-header__caret"
                    :class="{ 'is-active': timeSortOrder === 'asc' }"
                  >
                    <CaretTop />
                  </ElIcon>
                  <ElIcon
                    class="ip-advice-time-sort-header__caret"
                    :class="{ 'is-active': timeSortOrder === 'desc' }"
                  >
                    <CaretBottom />
                  </ElIcon>
                </span>
              </button>
            </template>
            <template #default="{ row }">
              <div v-if="!isAdviceSpacerRow(row) && !row.isEditor" class="ip-advice-time-range">
                <!-- 临时：单行开立时间 + 开立人，无开/停前缀 -->
                <div
                  v-if="isTemporaryTherapyRow(row)"
                  class="ip-advice-time-range__line"
                  :class="{
                    'is-editable': canEditOpenedBusinessTime(row),
                    'is-editing': isInlineBusinessTimeEditing(row, 'OPENED'),
                  }"
                  :title="canEditOpenedBusinessTime(row) ? '点击修改开立时间' : undefined"
                  @click="handleOpenedBusinessTimeClick(row, $event)"
                >
                  <ElDatePicker
                    v-if="isInlineBusinessTimeEditing(row, 'OPENED')"
                    :ref="bindInlineBusinessTimePickerRef"
                    v-model="inlineBusinessTimeEdit.value"
                    type="datetime"
                    value-format="YYYY-MM-DD HH:mm:ss"
                    format="YYYY-MM-DD HH:mm:ss"
                    time-format="HH:mm:ss"
                    :clearable="false"
                    :editable="false"
                    teleported
                    placement="bottom-start"
                    class="ip-advice-time-inline-picker"
                    popper-class="ip-advice-time-picker-popper"
                    @click.stop
                    @change="confirmInlineBusinessTime"
                    @visible-change="handleInlineBusinessTimeVisible"
                  />
                  <template v-else>
                    <span class="ip-advice-time-range__time">{{ row.startTime || '—' }}</span>
                  </template>
                  <span v-if="adviceOrderingDoctorLabel(row)" class="ip-advice-time-range__doctor">
                    {{ adviceOrderingDoctorLabel(row) }}
                  </span>
                </div>
                <!-- 长期/出院带药：开一行、停一行；无停嘱时间显示「-」 -->
                <template v-else>
                  <div
                    class="ip-advice-time-range__line"
                    :class="{
                      'is-editable': canEditOpenedBusinessTime(row),
                      'is-editing': isInlineBusinessTimeEditing(row, 'OPENED'),
                    }"
                    :title="canEditOpenedBusinessTime(row) ? '点击修改开立时间' : undefined"
                    @click="handleOpenedBusinessTimeClick(row, $event)"
                  >
                    <span class="ip-advice-time-range__tag">开</span>
                    <ElDatePicker
                      v-if="isInlineBusinessTimeEditing(row, 'OPENED')"
                      :ref="bindInlineBusinessTimePickerRef"
                      v-model="inlineBusinessTimeEdit.value"
                      type="datetime"
                      value-format="YYYY-MM-DD HH:mm:ss"
                      format="YYYY-MM-DD HH:mm:ss"
                      time-format="HH:mm:ss"
                      :clearable="false"
                      :editable="false"
                      teleported
                      placement="bottom-start"
                      class="ip-advice-time-inline-picker"
                      popper-class="ip-advice-time-picker-popper"
                      @click.stop
                      @change="confirmInlineBusinessTime"
                      @visible-change="handleInlineBusinessTimeVisible"
                    />
                    <template v-else>
                      <span class="ip-advice-time-range__time">{{ row.startTime || '—' }}</span>
                    </template>
                    <span
                      v-if="adviceOrderingDoctorLabel(row)"
                      class="ip-advice-time-range__doctor"
                    >
                      {{ adviceOrderingDoctorLabel(row) }}
                    </span>
                  </div>
                  <div
                    class="ip-advice-time-range__line ip-advice-time-range__end"
                    :class="{
                      'is-editable': canEditStopBusinessTime(row),
                      'is-editing': isInlineBusinessTimeEditing(row, 'STOP'),
                    }"
                    :title="canEditStopBusinessTime(row) ? '点击修改停嘱时间' : undefined"
                    @click="handleStopBusinessTimeClick(row, $event)"
                  >
                    <span class="ip-advice-time-range__tag">停</span>
                    <ElDatePicker
                      v-if="isInlineBusinessTimeEditing(row, 'STOP')"
                      :ref="bindInlineBusinessTimePickerRef"
                      v-model="inlineBusinessTimeEdit.value"
                      type="datetime"
                      value-format="YYYY-MM-DD HH:mm:ss"
                      format="YYYY-MM-DD HH:mm:ss"
                      time-format="HH:mm:ss"
                      :clearable="false"
                      :editable="false"
                      teleported
                      placement="bottom-start"
                      class="ip-advice-time-inline-picker"
                      popper-class="ip-advice-time-picker-popper"
                      @click.stop
                      @change="confirmInlineBusinessTime"
                      @visible-change="handleInlineBusinessTimeVisible"
                    />
                    <template v-else>
                      <span class="ip-advice-time-range__time">{{ row.endTime || '-' }}</span>
                    </template>
                    <span
                      v-if="row.endTime && row.stopperName"
                      class="ip-advice-time-range__doctor"
                    >
                      {{ row.stopperName }}
                    </span>
                  </div>
                </template>
              </div>
            </template>
          </ElTableColumn>
          <ElTableColumn prop="lineTotalAmount" label="总金额" width="100" align="center">
            <template #default="{ row }">
              <span v-if="!isAdviceSpacerRow(row) && !row.isEditor">{{ row.lineTotalAmount }}</span>
            </template>
          </ElTableColumn>
          <ElTableColumn prop="skinTestText" label="皮试" width="96" align="center">
            <template #default="{ row }">
              <div v-if="!isAdviceSpacerRow(row)" class="ip-advice-skin-test-cell">
                <ElTag
                  v-if="getSkinTestDisplayTagType(row)"
                  :type="getSkinTestDisplayTagType(row)!"
                  effect="light"
                >
                  {{ row.skinTestText }}
                </ElTag>
                <span v-else>{{ row.skinTestText }}</span>
                <ElTag
                  v-if="row.needAppendSkinTestFlag"
                  type="warning"
                  effect="plain"
                  title="发放批号与上次皮试批号不一致，建议追加皮试检查"
                >
                  换批
                </ElTag>
              </div>
            </template>
          </ElTableColumn>
          <ElTableColumn
            v-if="showAdviceRowActions"
            label="操作"
            :width="props.allowSettledEntrustCorrection ? 140 : 88"
            align="center"
            fixed="right"
          >
            <template #default="{ row }">
              <ElButton
                v-if="props.showExecutionRecord && !isAdviceSpacerRow(row) && !row.isEditor"
                link
                type="primary"
                @click.stop="handleOpenExecutionRecord(row)"
              >
                执行记录
              </ElButton>
              <ElButton
                v-if="isSettledEntrustCorrectionEligible(row)"
                link
                type="warning"
                @click.stop="handleOpenSettledEntrustCorrectionInPlace(row)"
              >
                改错
              </ElButton>
            </template>
          </ElTableColumn>
        </ElTable>
        </div>
      </div>

    </div>
  </div>

  <InpatientAdviceExecutionRecordDialog
    v-if="props.showExecutionRecord"
    v-model="executionRecordVisible"
    :encounter-id="encounterId"
    :patient-id="patientId"
    :filter-request-ids="executionRecordFilterRequestIds"
  />

  <SaveAsOrderTemplateDialog
    v-model:open="saveAsOrderTemplateDialogVisible"
    :patient-id="patientId"
    :encounter-id="encounterId"
    :advice-rows="saveOrderTemplateAdviceRows"
    @saved="handleSaveAsOrderTemplateSaved"
  />

  <AdviceDraftBindDialog />

  <Teleport to="body">
    <ul
      v-if="adviceContextMenuVisible"
      class="ip-advice-row-context-menu"
      :style="{ left: `${adviceContextMenuX}px`, top: `${adviceContextMenuY}px` }"
      @mousedown.stop
    >
      <li
        class="ip-advice-row-context-menu__item"
        :class="{ 'is-disabled': adviceWriteDisabled || adviceMutationLoading }"
        @click="runAdviceContextCommand('edit', adviceWriteDisabled || adviceMutationLoading)"
      >
        编辑
      </li>
      <li
        v-if="adviceContextMenuRow && isAdviceRowReportable(adviceContextMenuRow)"
        class="ip-advice-row-context-menu__item ip-advice-row-context-menu__item--emphasis"
        @click="runAdviceContextCommand('report')"
      >
        查看报告
      </li>
      <li class="ip-advice-row-context-menu__divider" aria-hidden="true"></li>
      <li
        class="ip-advice-row-context-menu__item ip-advice-row-context-menu__item--emphasis"
        :class="{ 'is-disabled': adviceWriteDisabled || adviceMutationLoading }"
        @click="runAdviceContextCommand('sign', adviceWriteDisabled || adviceMutationLoading)"
      >
        签发
      </li>
      <li
        class="ip-advice-row-context-menu__item"
        :class="{ 'is-disabled': adviceWriteDisabled || adviceMutationLoading }"
        @click="runAdviceContextCommand('withdraw', adviceWriteDisabled || adviceMutationLoading)"
      >
        撤回
      </li>
      <li
        class="ip-advice-row-context-menu__item ip-advice-row-context-menu__item--danger"
        :class="{ 'is-disabled': adviceWriteDisabled || adviceMutationLoading }"
        @click="runAdviceContextCommand('stop', adviceWriteDisabled || adviceMutationLoading)"
      >
        停嘱
      </li>
      <li
        class="ip-advice-row-context-menu__item"
        :class="{ 'is-disabled': adviceWriteDisabled || adviceMutationLoading }"
        @click="runAdviceContextCommand('cancelStop', adviceWriteDisabled || adviceMutationLoading)"
      >
        取消停嘱
      </li>
      <li
        class="ip-advice-row-context-menu__item ip-advice-row-context-menu__item--danger"
        :class="{ 'is-disabled': adviceWriteDisabled || adviceMutationLoading }"
        @click="runAdviceContextCommand('delete', adviceWriteDisabled || adviceMutationLoading)"
      >
        删除
      </li>
      <li class="ip-advice-row-context-menu__divider" aria-hidden="true"></li>
      <li
        class="ip-advice-row-context-menu__item"
        :class="{ 'is-disabled': adviceWriteDisabled }"
        @click="runAdviceContextCommand('changeOpenedTime', adviceWriteDisabled)"
      >
        改开立时间
      </li>
      <li
        class="ip-advice-row-context-menu__item"
        :class="{ 'is-disabled': adviceWriteDisabled }"
        @click="runAdviceContextCommand('changeStopTime', adviceWriteDisabled)"
      >
        改停嘱时间
      </li>
      <li
        class="ip-advice-row-context-menu__item"
        :class="{ 'is-disabled': adviceWriteDisabled }"
        @click="runAdviceContextCommand('appendSkinTest', adviceWriteDisabled)"
      >
        追加皮试
      </li>
      <li
        class="ip-advice-row-context-menu__item"
        :class="{ 'is-disabled': adviceWriteDisabled }"
        @click="runAdviceContextCommand('changeDose', adviceWriteDisabled)"
      >
        改量
      </li>
      <li
        class="ip-advice-row-context-menu__item"
        :class="{ 'is-disabled': adviceWriteDisabled }"
        @click="runAdviceContextCommand('ungroup', adviceWriteDisabled)"
      >
        拆组
      </li>
      <li
        class="ip-advice-row-context-menu__item"
        :class="{ 'is-disabled': adviceWriteDisabled }"
        @click="runAdviceContextCommand('assignGroup', adviceWriteDisabled)"
      >
        并组
      </li>
      <li class="ip-advice-row-context-menu__divider" aria-hidden="true"></li>
      <li
        class="ip-advice-row-context-menu__item"
        :class="{ 'is-disabled': adviceWriteDisabled }"
        @click="runAdviceContextCommand('copy', adviceWriteDisabled)"
      >
        复制
      </li>
      <li
        class="ip-advice-row-context-menu__item"
        :class="{ 'is-disabled': advicePasteDisabled }"
        @click="runAdviceContextCommand('paste', advicePasteDisabled)"
      >
        粘贴
      </li>
      <li
        class="ip-advice-row-context-menu__item"
        :class="{ 'is-disabled': adviceWriteDisabled || orderTemplateApplyLoading }"
        @click="
          runAdviceContextCommand(
            'saveAsTemplate',
            adviceWriteDisabled || orderTemplateApplyLoading,
          )
        "
      >
        另存为组套
      </li>
    </ul>
  </Teleport>
</template>

<style scoped>
.ip-advice-workspace-root {
  display: grid;
  /* 组套侧栏自带宽度并可收起，列宽随内容 */
  grid-template-columns: auto minmax(0, 1fr);
  grid-template-rows: minmax(0, 1fr);
  min-height: 0;
}

.ip-advice-workspace-root__template-panel {
  min-height: 0;
}

.ip-advice-workspace {
  box-sizing: border-box;
  min-width: 0;
  min-height: 0;
  padding-bottom: 0;
}

.advice-workspace-toolbar {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  width: 100%;
  min-width: 0;
  overflow: visible;
}

.advice-workspace-toolbar__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0;
  align-items: center;
  width: 100%;
  min-width: 0;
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

.advice-chrome-more {
  display: inline-flex;
  align-items: center;
}

.advice-chrome-more :deep(.el-tooltip__trigger) {
  display: inline-flex;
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
  font-size: 16px;
  font-weight: 500;
  line-height: 1;
  white-space: nowrap;
  cursor: pointer;
  transition:
    background-color 0.15s ease,
    color 0.15s ease;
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

.advice-chrome-btn--emphasis {
  color: var(--el-color-primary);
  font-weight: 600;
}

.advice-chrome-btn--danger {
  color: var(--el-color-danger);
}

.advice-chrome-btn--danger:hover:not(:disabled) {
  color: var(--el-color-danger);
  background: var(--el-color-danger-light-9);
}

.advice-chrome-btn__ico {
  flex-shrink: 0;
  font-size: 16px;
  color: currentColor;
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

.advice-chrome-btn--emphasis:hover:not(:disabled) {
  color: var(--el-color-primary);
  background: color-mix(in srgb, var(--el-color-primary) 8%, #fff);
}

.advice-chrome-btn--emphasis:disabled {
  color: var(--el-color-primary-light-5);
  background: transparent;
  opacity: 0.7;
}

.advice-list-stage {
  min-height: 0;
  border-radius: 4px;
  background: var(--el-fill-color-light);
}

.advice-list-stage.is-composing {
  box-shadow: inset 0 3px 0 var(--el-color-primary);
}

.advice-list-stage__table {
  display: flex;
  flex-direction: column;
  min-height: 0;
  padding: 0;
}

.advice-list-stage__table :deep(.advice-table.el-table) {
  flex: 1 1 auto;
  min-height: 0;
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

.advice-composer-dock {
  margin: 0;
  overflow: visible;
  text-align: left;
  background: var(--el-bg-color);
  border: 1px solid #b0b5bf;
  border-radius: 4px;
}

.advice-composer-dock__body {
  padding: 8px 10px 6px;
  overflow: visible;
}

.ip-advice-list-therapy-filter {
  box-sizing: border-box;
  display: inline-flex;
  align-items: center;
  gap: 0;
  /* 与左侧 .advice-workspace-toolbar__actions 同高：3 + 控件高 + 3 */
  padding: 3px;
  background: #fff;
  border: 1px solid #b0b5bf;
  border-radius: 8px;
}

.ip-advice-list-therapy-filter__btn {
  box-sizing: border-box;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  height: var(--el-component-size, 32px);
  min-width: 44px;
  padding: 0 12px;
  border: none;
  border-radius: 5px;
  background: transparent;
  color: var(--el-text-color-regular);
  font-size: 16px;
  font-weight: 500;
  line-height: 1;
  white-space: nowrap;
  cursor: pointer;
  transition:
    background-color 0.15s ease,
    color 0.15s ease;
}

.ip-advice-list-therapy-filter__btn:hover:not(.is-active) {
  color: var(--el-color-primary);
  background: color-mix(in srgb, var(--el-color-primary) 8%, #fff);
}

.ip-advice-list-therapy-filter__btn.is-active {
  color: var(--el-color-primary);
  font-weight: 600;
  background: var(--el-color-primary-light-9);
}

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
.advice-table :deep(.el-table__header th.el-table__cell:not(:last-child)) {
  position: relative;
}

.advice-table :deep(.el-table__header th.el-table__cell:not(:last-child)::after) {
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

.advice-table--card-list :deep(tr.advice-table__body-row > td.el-table__cell > .cell) {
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

.advice-table--card-list :deep(tr.advice-table__body-row > td.el-table__cell:first-child) {
  border-left: 1px solid var(--advice-card-line);
  border-top-left-radius: var(--advice-card-radius);
  border-bottom-left-radius: var(--advice-card-radius);
}

.advice-table--card-list :deep(tr.advice-table__body-row > td.el-table__cell:last-child) {
  border-right: 1px solid var(--advice-card-line);
}

.advice-table--card-list :deep(tr.advice-table__body-row--first > td.el-table__cell:last-child) {
  border-top-right-radius: var(--advice-card-radius);
}

.advice-table--card-list :deep(tr.advice-table__body-row--last > td.el-table__cell:last-child) {
  border-bottom-right-radius: var(--advice-card-radius);
}

.advice-table--card-list
  :deep(.el-table__body tr.advice-table__body-row > td.el-table__cell:not(:last-child)) {
  position: relative;
}

.advice-table--card-list
  :deep(.el-table__body tr.advice-table__body-row > td.el-table__cell:not(:last-child)::after) {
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

.advice-table--card-list :deep(tr.advice-table__body-row:hover > td.el-table__cell) {
  background-color: color-mix(in srgb, var(--el-color-primary) 6%, #fff) !important;
}

.advice-table--card-list :deep(tr.advice-table__body-row.is-selected > td.el-table__cell) {
  background-color: color-mix(in srgb, var(--el-color-primary) 12%, #fff) !important;
}

.advice-table--card-list :deep(tr.advice-table__body-row.is-selected:hover > td.el-table__cell) {
  background-color: color-mix(in srgb, var(--el-color-primary) 14%, #fff) !important;
}

.advice-table :deep(.advice-editor-cell .cell) {
  padding: 0 !important;
  overflow: visible !important;
  text-align: left !important;
}

.advice-table :deep(.advice-editor-hidden-col) {
  padding: 0 !important;
  width: 0 !important;
  min-width: 0 !important;
  border: 0 !important;
  overflow: visible !important;
}

.ip-advice-skin-test-cell {
  display: inline-flex;
  flex-wrap: wrap;
  gap: 4px;
  align-items: center;
  justify-content: center;
}

.advice-table :deep(.advice-editor-cell) {
  overflow: visible !important;
  text-align: left !important;
}

.advice-table :deep(.el-table__body-wrapper) {
  flex: 1 1 auto;
  min-height: 0;
  overflow-x: auto;
  overflow-y: auto;
}

.ip-advice-type-sep {
  color: var(--el-text-color-secondary);
}

.ip-advice-time-range {
  display: inline-flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 1px;
  max-width: 100%;
  line-height: 1.25;
  text-align: left;
  white-space: nowrap;
}

.ip-advice-time-sort-header {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  margin: 0;
  padding: 0;
  border: 0;
  background: transparent;
  color: inherit;
  font: inherit;
  cursor: pointer;
  user-select: none;
}

.ip-advice-time-sort-header:hover {
  color: var(--el-color-primary);
}

.ip-advice-time-sort-header__carets {
  display: inline-flex;
  flex-direction: column;
  align-items: center;
  width: 14px;
  height: 16px;
  line-height: 1;
}

.ip-advice-time-sort-header__caret {
  width: 12px;
  height: 8px;
  color: var(--el-text-color-placeholder);
}

.ip-advice-time-sort-header__caret.is-active {
  color: var(--el-color-primary);
}

.ip-advice-time-sort-header__caret :deep(svg) {
  width: 12px;
  height: 12px;
}

.ip-advice-time-range__line {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  min-height: 20px;
  padding: 0 4px;
  border-radius: 3px;
  transition: background-color 0.15s ease;
}

.ip-advice-time-range__line.is-editable:not(.is-editing) {
  cursor: pointer;
}

.ip-advice-time-range__line.is-editable:not(.is-editing):hover {
  background: var(--el-fill-color-light);
}

.ip-advice-time-range__line.is-editable:not(.is-editing):hover .ip-advice-time-range__time {
  color: var(--el-color-primary);
}

.ip-advice-time-range__line.is-editing {
  cursor: default;
  background: transparent;
  padding-left: 2px;
  padding-right: 2px;
}

.ip-advice-time-range__tag {
  flex-shrink: 0;
  width: 14px;
  height: 14px;
  border-radius: 2px;
  background: var(--el-fill-color);
  color: var(--el-text-color-secondary);
  font-size: 11px;
  font-weight: 600;
  line-height: 14px;
  text-align: center;
}

.ip-advice-time-range__end .ip-advice-time-range__tag {
  background: var(--el-fill-color-dark);
  color: var(--el-text-color-regular);
}

.ip-advice-time-range__time {
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-primary);
  letter-spacing: 0;
}

.ip-advice-time-range__end .ip-advice-time-range__time {
  color: var(--el-text-color-regular);
}

.ip-advice-time-range__doctor {
  max-width: 4.5em;
  overflow: hidden;
  text-overflow: ellipsis;
  font-size: 12px;
  color: var(--el-color-primary);
  opacity: 0.85;
}

/* 就地选择器：贴近纯文本，去掉粗边框与时钟图标 */
.ip-advice-time-inline-picker {
  width: 168px;
}

.ip-advice-time-inline-picker :deep(.el-input__wrapper) {
  padding: 0 4px;
  background: transparent;
  box-shadow: none !important;
  border-radius: 0;
  border-bottom: 1px solid var(--el-color-primary);
}

.ip-advice-time-inline-picker :deep(.el-input__wrapper.is-focus),
.ip-advice-time-inline-picker :deep(.el-input__wrapper:hover) {
  box-shadow: none !important;
  border-bottom-color: var(--el-color-primary);
}

.ip-advice-time-inline-picker :deep(.el-input__prefix),
.ip-advice-time-inline-picker :deep(.el-input__suffix) {
  display: none;
}

.ip-advice-time-inline-picker :deep(.el-input__inner) {
  height: 20px;
  padding: 0;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  line-height: 20px;
  color: var(--el-color-primary);
}

.ip-advice-therapy-text--long {
  color: #a6745c;
  font-weight: 500;
}

.ip-advice-therapy-text--temp {
  color: #3787a5;
  font-weight: 500;
}

.ip-advice-therapy-text--discharge {
  color: #5b8c3e;
  font-weight: 500;
}

.advice-table--card-list :deep(tr.advice-table__body-row) {
  cursor: context-menu;
}

.advice-table--card-list :deep(tr.advice-table__body-row.is-reportable) {
  cursor: context-menu;
}

/* 粘贴新增行短暂高亮（对齐优化分支 card-list，并兼容 stripe） */
.advice-table :deep(.el-table__body tr.is-paste-flash > td.el-table__cell),
.advice-table :deep(.el-table__body tr.el-table__row--striped.is-paste-flash > td.el-table__cell),
.advice-table--card-list :deep(tr.advice-table__body-row.is-paste-flash > td.el-table__cell) {
  animation: ip-advice-paste-flash 2.4s ease-out;
}

@keyframes ip-advice-paste-flash {
  0%,
  40% {
    background-color: var(--el-color-primary-light-7) !important;
  }

  100% {
    background-color: transparent;
  }
}
</style>

<!-- 面板 teleported 到 body，需非 scoped 覆盖 -->
<style>
.ip-advice-row-context-menu {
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

.ip-advice-row-context-menu__item {
  padding: 8px 16px;
  color: var(--el-text-color-primary);
  font-size: 14px;
  line-height: 1.4;
  white-space: nowrap;
  cursor: pointer;
}

.ip-advice-row-context-menu__item:hover:not(.is-disabled) {
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
}

.ip-advice-row-context-menu__item--emphasis {
  color: var(--el-color-primary);
  font-weight: 600;
}

.ip-advice-row-context-menu__item--danger {
  color: var(--el-color-danger);
}

.ip-advice-row-context-menu__item--danger:hover:not(.is-disabled) {
  background: var(--el-color-danger-light-9);
  color: var(--el-color-danger);
}

.ip-advice-row-context-menu__item.is-disabled {
  color: var(--el-text-color-disabled);
  cursor: not-allowed;
}

.ip-advice-row-context-menu__divider {
  height: 1px;
  margin: 4px 0;
  background: #b0b5bf;
}

.ip-advice-time-picker-popper.el-picker__popper {
  z-index: 3200 !important;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  box-shadow: 0 6px 18px rgb(15 23 42 / 10%);
}

.ip-advice-time-picker-popper .el-picker-panel {
  border: none;
  box-shadow: none;
}

/* 顶部「日期 + 时间」输入条：时间输入点击后展开时分面板，勿隐藏 */
.ip-advice-time-picker-popper .el-date-picker__time-header {
  padding: 8px 12px 4px;
}

.ip-advice-time-picker-popper .el-date-picker__editor-wrap .el-input__wrapper {
  box-shadow: 0 0 0 1px var(--el-border-color) inset;
}

.ip-advice-time-picker-popper .el-picker-panel__footer {
  padding: 6px 10px;
  border-top: 1px solid var(--el-border-color-extra-light);
}

.ip-advice-time-picker-popper .el-picker-panel__link-btn {
  font-size: 12px;
}
</style>
