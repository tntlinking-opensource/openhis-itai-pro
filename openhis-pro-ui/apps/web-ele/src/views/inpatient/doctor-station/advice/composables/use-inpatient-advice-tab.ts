import type {
  AdviceDrugItem,
  AdviceEditForm,
  AdviceProductOption,
  AdviceRowItem,
  InpatientAdviceTherapyType,
  ProductQueryParams,
} from '../services/advice.types';

import type {
  DoctorStationAdviceResourceKeyDto,
  PrepickedProductKeyDto,
  TerminologyOptionDto,
} from '#/api/doctor-station/advice.types';
import type {
  InpatientDoctorStationAdviceCatalogRowDto,
  InpatientDoctorStationAdviceDraftLineRequest,
  InpatientDoctorStationAdviceRowDto,
} from '#/api/inpatient/doctor-station/inpatient-doctor-station-advice.types';
import type { DrugGroupDisplayItem } from '#/utils/doctor-station/drug-group-table';

import {
  computed,
  inject,
  nextTick,
  onActivated,
  onDeactivated,
  onMounted,
  onUnmounted,
  reactive,
  ref,
  watch,
} from 'vue';

import { formatDateTime } from '@zxplat/utils';

import dayjs from 'dayjs';
import { ElMessage, ElTable } from 'element-plus';

import { resolveUserFacingApiMessage } from '#/utils/format/api-message';
import {
  httpCancelStopLongTermInpatientDoctorStationAdvice,
  httpChangeInpatientDoctorStationAdviceBusinessTime,
  httpAppendSkinTestCompanionForLongTermMedication,
  httpChangeLongTermMedicationDoseInpatientDoctorStationAdvice,
  httpCorrectSettledEntrustInpatientDoctorStationAdvice,
  httpInitInpatientDoctorStationAdvice,
  httpListInpatientDoctorStationAdvice,
  httpPageInpatientDoctorStationAdviceCatalog,
  httpSaveInpatientDoctorStationAdviceDraftBatch,
  httpSignInpatientDoctorStationAdviceBatch,
  httpStopLongTermInpatientDoctorStationAdvice,
  httpUpdateInpatientDoctorStationMedicationAdviceGroups,
  httpWithdrawInpatientDoctorStationAdviceBatch,
} from '#/api/inpatient/doctor-station/inpatient-doctor-station-advice.http';
import { ENSURE_CLINICAL_RECEPTION_KEY } from '#/components/doctor-station/clinical-reception-context';
import { useAuthStore } from '#/store';
import { notifyEncounterFeeRefresh } from '#/components/outpatient/encounter-fee-summary';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { isStaleCrossRoleError } from '#/utils/http/stale-cross-role-error';
import { isEncounterClinicalOrderMutationBlocked } from '#/utils/inpatient/encounter-clinical-order-gate';
import {
  validateChangeOpenedBusinessTime,
  validateChangeStopBusinessTime,
  validateSettledEntrustCorrectionExecuteNotAfterDischarge,
} from '#/utils/inpatient/encounter-order-time-bounds';

import { useInpatientDoctorPatientStore } from '../../doctorPatientStore';
import { createAdviceDrugItem, inferDoseBandConvertK } from '../services/advice-edit';
import {
  buildAdviceDrugItemSeedFromListRow,
  mergeCatalogIntoAdviceDrugItemForEdit,
  prepickedKeyFromListRow,
} from '../services/advice-edit-hydrate';
import { hydrateDoseScheduleSlots } from '../services/medication-unit-bands';
import {
  defaultContractSelection,
  defaultMedicationRateCode,
  enrichFeeNatureOptionsWithCategory,
  firstTerminologyCode,
  type FeeNatureOption,
} from '../services/advice-format';
import { getChargeTypeListApi } from '#/api/core/common';
import type { AdviceListTimeSortOrder } from '../services/advice-list';
import {
  flattenAdviceRowsForResourceOps,
  getAdviceStatusTagClass,
  getAdviceStatusTagType,
  isEntrustAdviceRow,
  mapCatalogRowToOption,
  mergeMedicationAdviceRowsForListDisplay,
  prepareInpatientAdviceListWithServiceApplyBoundChildren,
} from '../services/advice-list';
import {
  buildAdviceDraftDeleteLineFromDrugItem,
  buildAdviceDraftLines,
  clearRequestIdForReplacedMedicationDefinitions,
  collectRemovedAdviceDraftDeleteLines,
} from '../services/advice-medication-draft';
import {
  saveInpatientAdviceDraftBatchDirect,
  saveInpatientAdviceDraftBatchWithManualUsageBind,
} from '../services/inpatient-advice-draft-save.service';
import {
  inferAdviceLineEditorKind,
  isEntrustAdviceDrugItem,
  isInpatientDischargeMedicationTherapy,
  productTableNameForAdviceRow,
  resolveDefaultInpatientAdviceTherapyType,
  resolveDefaultInpatientEntrustTherapyType,
  resourceKeyFromRow,
  rowLooksAppendSkinTestEligible,
  rowLooksCancelStopLongTermEligible,
  rowLooksChangeDoseEligible,
  rowLooksDeletable,
  rowLooksDraft,
  rowLooksDraftForSign,
  rowLooksStopChecked,
  rowLooksStopLongTermEligible,
  rowLooksStopped,
  rowLooksWithdrawable,
  therapyDraftFieldsFromAdviceRow,
  validateWesternEditLineItem,
} from '../services/advice-row';
import { ADVICE_CATALOG_EXCLUDE_SERVICE_APPLY_CATEGORY_CODES } from '#/views/outpatient/doctor-station/advice/constants/advice-catalog-exclude-service-apply-categories.config';

import {
  ADVICE_ESC_OVERLAY_SELECTOR,
  ADVICE_PRODUCT_COLUMNS,
  INPATIENT_ADVICE_CATALOG_TABLE_NAMES,
  INPATIENT_ENTRUST_ACTIVITY_NAME,
  INPATIENT_ENTRUST_CATEGORY_CODE,
  WESTERN_ADVICE_CATALOG_EXCLUDE_MEDICATION_CATEGORY_CODES,
} from '../services/advice-tab.constants';
import { isNursingLevelCatalogRow } from '../services/inpatient-advice-nursing';
import { loadEntrustCatalogOption } from '../services/inpatient-advice-entrust';
import { calcAdviceTotalFee } from './use-advice-drug-list';

export interface UseInpatientAdviceTabProps {
  encounterId?: string;
  patientId?: string;
  /**
   * 外部强制只读（病案菜单非相关医生 / 归档后）。
   * 与就诊态写门禁叠加：任一为 true 则禁用开立写操作。
   */
  forceWriteDisabled?: boolean;
  /**
   * 开立时间默认排序；病案首页临床侧栏传 `asc`（先开的在上）。
   * 未传时医生站默认 `desc`。
   */
  defaultTimeSortOrder?: AdviceListTimeSortOrder;
  /**
   * 纳入中药饮片并按方合并进同一列表（病案首页医嘱侧栏）。
   * 开立 Tab 不传，保持与中医处方 Tab 分域。
   */
  includeTcmPrescriptions?: boolean;
  /**
   * 列表行展示「执行记录」入口（病案首页医嘱侧栏为 true；医生站开立不传）。
   */
  showExecutionRecord?: boolean;
  /**
   * 结算后嘱托改错入口（病案首页已结算且病案未归档时为 true）。
   * 与 forceWriteDisabled 独立：只读会话仍可对本开立人的嘱托行改错。
   */
  allowSettledEntrustCorrection?: boolean;
}

/** 住院医生站「开立医嘱」页签：与门诊同构的独立实现，对接住院医嘱开立应用服务 */
export function useInpatientAdviceTab(props: UseInpatientAdviceTabProps) {
  const authStore = useAuthStore();
  const doctorPatientStore = useInpatientDoctorPatientStore();
  const ensureClinicalReception = inject(ENSURE_CLINICAL_RECEPTION_KEY, undefined);

  /** 待结算/已结算/已离院，或外部强制只读：仅禁用开立医嘱写按钮（列表照常加载） */
  const adviceWriteDisabled = computed(
    () =>
      Boolean(props.forceWriteDisabled) ||
      isEncounterClinicalOrderMutationBlocked(doctorPatientStore.selectedPatient?.statusEnum),
  );

  const medicationRateOptions = ref<TerminologyOptionDto[]>([]);
  /** 频次码 → day_times 段数（用量不一致展开框） */
  const dayTimesCountByRateCode = ref<Record<string, number>>({});
  const medicationRouteOptions = ref<TerminologyOptionDto[]>([]);
  const medicationSpeedOptions = ref<TerminologyOptionDto[]>([]);
  const feeNatureOptions = ref<FeeNatureOption[]>([]);

  const adviceTableRef = ref<InstanceType<typeof ElTable>>();
  const tableSelection = ref<AdviceRowItem[]>([]);

  const rows = ref<AdviceRowItem[]>([]);
  /** 最近一次列表接口原始行，供表头切换时间排序时本地重排 */
  const adviceListSourceDtos = ref<InpatientDoctorStationAdviceRowDto[]>([]);
  /** 开立时间排序：医生站默认倒序；病案首页可传 defaultTimeSortOrder=asc */
  const timeSortOrder = ref<AdviceListTimeSortOrder>(props.defaultTimeSortOrder ?? 'desc');
  /** 医嘱主表列表拉取中 */
  const adviceListLoading = ref(false);
  /** 保存 / 签发 / 撤回 / 删除 / 刷新 等写操作进行中（含紧随的列表刷新） */
  const adviceMutationLoading = ref(false);
  const showEditor = ref(false);
  const editorDirty = ref(false);
  const editorInitialGroup = ref<AdviceDrugItem[]>([]);
  const editorOpening = ref(false);
  /** 新开编辑卡时递增，驱动卡片重挂以应用列表筛选默认治疗类型 */
  const editorSessionNonce = ref(0);
  /**
   * 列表治疗类型筛选：空=全部；LONG_TERM / TEMPORARY / DISCHARGE_MEDICATION。
   * 传给医嘱列表查询的 therapyTypeCode。
   */
  const listTherapyFilter = ref<'' | InpatientAdviceTherapyType>('');
  /** 改量模式：源长期药嘱 id；空=普通暂存编辑 */
  const changeDoseSourceRequestId = ref('');
  /** 改量且源嘱在用：可编辑停嘱时间（默认当前） */
  const changeDoseStopTimeEditable = ref(false);
  /** 改量停嘱时间（DatePicker：YYYY-MM-DD HH:mm:ss） */
  const changeDoseStopTime = ref('');
  /** 改量源嘱开立时刻（校验停嘱时间用） */
  const changeDoseSourceOpenedTimeRaw = ref('');
  /** 是否处于改量编辑（锁定换药/类型） */
  const changeDoseMode = computed(() => Boolean(changeDoseSourceRequestId.value.trim()));

  const productColumns = ADVICE_PRODUCT_COLUMNS;

  const defaultContractSelectionRef = computed(() =>
    defaultContractSelection(feeNatureOptions.value),
  );

  /** 表格遮罩：纯列表拉取或写操作任一进行中 */
  const adviceWorkspaceTableLoading = computed(
    () => adviceListLoading.value || adviceMutationLoading.value,
  );

  /** 顶栏表单 / 新建行：频次按治疗类型默认（临时→立即） */
  function terminologyDefaults(therapy?: string) {
    return {
      frequency: defaultMedicationRateCode(medicationRateOptions.value, therapy),
      usage: firstTerminologyCode(medicationRouteOptions.value),
    };
  }

  /** 新开西药编辑卡时顶栏表单初始状态（频次随治疗类型：临时→立即） */
  const createEditForm = (therapy?: string): AdviceEditForm => {
    const def = defaultContractSelectionRef.value;
    const t = terminologyDefaults(therapy);
    return {
      orderType: '',
      selectedId: '',
      diagnosis: '',
      contractId: def.contractId || undefined,
      feeNature: def.feeNature,
      pharmacy: '',
      singleDose: undefined,
      frequency: t.frequency,
      usage: t.usage,
      medicationDays: undefined,
      totalAmount: undefined,
    };
  };

  const editorForm = ref<AdviceEditForm>(createEditForm());
  /** 双击进入编辑时带入的列表行资源类型；空表示新增西药医嘱卡片 */
  const editingAdviceResourceType = ref('');
  /** 递增后让编辑卡内当前展开行的选药下拉自动展开 */
  const orderSelectExpandNonce = ref(0);
  /** 递增后仅聚焦选药检索框；保存成功后配合 Enter 再展开下拉 */
  const orderSelectFocusNonce = ref(0);

  /** 暂存成功后保留编辑区时的空白药品行（长临默认跟列表筛选） */
  function createEmptyWesternDrugLine(): AdviceDrugItem {
    const therapy = resolveDefaultInpatientAdviceTherapyType(listTherapyFilter.value);
    const t = terminologyDefaults(therapy);
    const def = defaultContractSelectionRef.value;
    return {
      orderType: '',
      selectedId: '',
      diagnosis: '',
      contractId: def.contractId || undefined,
      feeNature: def.feeNature,
      skinTest: false,
      pharmacy: '',
      singleDose: undefined,
      frequency: t.frequency,
      usage: t.usage,
      medicationDays: undefined,
      totalAmount: undefined,
      selectedDrugName: '',
      selectedDrugSpec: '',
      selectedDrugPrice: '',
      doseMainUnit: '',
      doseSubUnit: '',
      doseConvertRatio: undefined,
      totalAmountUnit: '',
      therapyEnum: therapy,
      expanded: true,
      /** 保存后新开一行续录时使用新组，避免误入上一处方组号 */
      groupId: String(Date.now()),
    };
  }

  /** 驱动行内选药组件自动展开下拉 */
  function bumpOrderSelectExpand() {
    orderSelectExpandNonce.value += 1;
  }

  /** 仅聚焦选药检索输入 */
  function bumpOrderSelectFocusTrigger() {
    orderSelectFocusNonce.value += 1;
  }

  /** 西药编辑卡单行：药品 / 诊疗 / 耗材分支校验（与 advice-edit-card 一致） */
  function validateWesternRow(item: AdviceDrugItem) {
    return validateWesternEditLineItem(item, item.therapyEnum);
  }

  /** 再增一行药品前的门禁（住院开立不绑诊断，无额外门禁；保留函数签名兼容） */
  function addDrugGuardWestern(_ctx?: { drugItems: AdviceDrugItem[]; isTcm: boolean }) {
    return true as const;
  }

  const calcDrugLineTotalFee = calcAdviceTotalFee;

  /** 列表 `groupItems` 是否已是编辑卡可识别的 `AdviceDrugItem`（与 DrugGroupDisplayItem 区分） */
  function isAdviceDrugEditorLine(
    item: AdviceDrugItem | DrugGroupDisplayItem,
  ): item is AdviceDrugItem {
    return 'selectedId' in item;
  }

  /** 表格数据：编辑模式插入占位 editor 行；工作区按双击锚点决定插在哪一行 */
  const tableRowsWithEditor = computed((): AdviceRowItem[] => {
    if (!showEditor.value) return rows.value;
    return [
      {
        key: '__editor__',
        isEditor: true,
        status: '',
        type: '',
        content: '',
        startTime: '',
        endTime: '',
        extension: '',
        lineTotalAmount: '',
        diagnosisSummary: '',
        orderingDoctor: '',
        skinTestText: '',
      } as AdviceRowItem,
      ...rows.value,
    ];
  });
  const getTableRows = () => tableRowsWithEditor.value;

  /** Element 合并单元格：editor 行占满除选择列外的所有列 */
  const handleSpanMethod = ({ columnIndex, row }: { columnIndex: number; row: AdviceRowItem }) => {
    if (!row.isEditor) return undefined;
    if (columnIndex === 0) return { rowspan: 0, colspan: 0 };
    if (columnIndex === 1) return { rowspan: 1, colspan: 999 };
    return { rowspan: 0, colspan: 0 };
  };

  /** 编辑行隐藏列加 class */
  const getCellClassName = ({ columnIndex, row }: { columnIndex: number; row: AdviceRowItem }) => {
    if (row.isEditor && columnIndex === 1) return 'advice-editor-cell';
    return '';
  };

  /** 退出改量编辑态（不清编辑卡本身） */
  /** 结算后嘱托改错：锚定源嘱主键（非空即改错编辑态） */
  const entrustCorrectionRequestId = ref('');
  /** 改错开立时间（编辑卡顶栏 / 保存提交） */
  const entrustCorrectionOpenedTimeRaw = ref('');
  /** 改错停嘱时间（已停嘱可改；空表示不传停嘱） */
  const entrustCorrectionStopTimeRaw = ref('');
  /** 改错是否展示停嘱时间（源嘱已停嘱） */
  const entrustCorrectionStopTimeEditable = ref(false);
  /** 改错源行正文快照（仅行内改时提交时回填） */
  const entrustCorrectionContentRaw = ref('');
  const entrustCorrectionMode = computed(() =>
    Boolean(entrustCorrectionRequestId.value.trim()),
  );

  /** 清空改量态 */
  const clearChangeDoseMode = () => {
    changeDoseSourceRequestId.value = '';
    changeDoseStopTimeEditable.value = false;
    changeDoseStopTime.value = '';
    changeDoseSourceOpenedTimeRaw.value = '';
  };

  /** 清空结算后嘱托改错态 */
  const clearEntrustCorrectionMode = () => {
    entrustCorrectionRequestId.value = '';
    entrustCorrectionOpenedTimeRaw.value = '';
    entrustCorrectionStopTimeRaw.value = '';
    entrustCorrectionStopTimeEditable.value = false;
    entrustCorrectionContentRaw.value = '';
  };

  /**
   * 当前行是否允许结算后嘱托改错（病案入口 + 嘱托 + 本人开立）。
   *
   * @param row 列表行
   * @return 是否可改错
   */
  function isSettledEntrustCorrectionEligible(row: AdviceRowItem): boolean {
    if (!props.allowSettledEntrustCorrection || row.isEditor) {
      return false;
    }
    if (!isEntrustAdviceRow(row)) {
      return false;
    }
    return Boolean(row.isAuthoredByCurrentUser);
  }

  /**
   * 编辑卡插在表首行：列表滚到底再点「新增」时滚回顶部，避免看不见开立区。
   */
  function scrollAdviceTableToFirstRow() {
    const table = adviceTableRef.value as
      | (InstanceType<typeof ElTable> & {
          $el?: HTMLElement;
          setScrollTop?: (top: number) => void;
        })
      | undefined;
    if (!table) return;
    table.setScrollTop?.(0);
    const root = table.$el;
    if (!root) return;
    root
      .querySelectorAll<HTMLElement>(
        '.el-table__body-wrapper, .el-table__body-wrapper .el-scrollbar__wrap',
      )
      .forEach((el) => {
        el.scrollTop = 0;
      });
  }

  /** 打开空白西药编辑卡片 */
  const handleAdd = async () => {
    if (showEditor.value && editorDirty.value) {
      ElMessage.warning('当前编辑卡片有未保存数据，请先保存或关闭');
      return;
    }
    if (ensureClinicalReception) {
      const ok = await ensureClinicalReception();
      if (!ok) return;
    }
    clearChangeDoseMode();
    clearEntrustCorrectionMode();
    editingAdviceResourceType.value = '';
    editorInitialGroup.value = [];
    showEditor.value = true;
    editorSessionNonce.value += 1;
    editorForm.value = createEditForm(
      resolveDefaultInpatientAdviceTherapyType(listTherapyFilter.value),
    );
    void nextTick(() => {
      scrollAdviceTableToFirstRow();
      bumpOrderSelectExpand();
      // 编辑卡撑高后 EP 可能重算滚动，再钉一次到顶
      void nextTick(() => {
        scrollAdviceTableToFirstRow();
      });
    });
  };

  /** 快捷栏「嘱托医嘱」：关键字「嘱托」选品，恰好一条后打开编辑卡 */
  const handleAddEntrust = async () => {
    if (adviceWriteDisabled.value) return;
    if (showEditor.value && editorDirty.value) {
      ElMessage.warning('当前编辑卡片有未保存数据，请先保存或关闭');
      return;
    }
    if (ensureClinicalReception) {
      const ok = await ensureClinicalReception();
      if (!ok) return;
    }
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      ElMessage.warning('缺少就诊或患者信息');
      return;
    }
    const orgRaw = authStore.getSelectedOrganization();
    const organizationUnitId =
      orgRaw !== null && orgRaw !== undefined && String(orgRaw).trim() !== ''
        ? String(orgRaw)
        : undefined;
    let loadResult;
    try {
      loadResult = await loadEntrustCatalogOption({
        encounterId,
        patientId,
        organizationUnitId,
      });
    } catch {
      ElMessage.error('加载嘱托目录失败，请稍后重试');
      return;
    }
    if (!loadResult.ok) {
      if (loadResult.reason === 'MULTIPLE') {
        ElMessage.warning('检索到多条嘱托项目，无法开立，请联系管理员核对目录');
      } else {
        ElMessage.warning('未找到嘱托项目，请联系管理员配置');
      }
      return;
    }
    const catalogOpt = loadResult.option;
    const therapy = resolveDefaultInpatientEntrustTherapyType(listTherapyFilter.value);
    const t = terminologyDefaults(therapy);
    const def = defaultContractSelectionRef.value;
    const catalogRate = String(catalogOpt.rateCode ?? '').trim();
    const uCode = String(catalogOpt.defaultUnitCode ?? '').trim() || '次';
    const uName = String(catalogOpt.defaultUnitName ?? '').trim() || uCode;
    // 目录默认执行科室若为空（后端已剔除医院根），回落当前就诊开立科室
    const catalogOrgId = String(catalogOpt.defaultPerformOrgId ?? '').trim();
    const orgId = catalogOrgId || String(organizationUnitId ?? '').trim();
    const orgName = catalogOrgId
      ? String(catalogOpt.defaultPerformOrgName ?? '').trim()
      : '';
    const seedBase = createAdviceDrugItem(
      {
        selectedId: String(catalogOpt.id ?? '').trim(),
        selectedDrugName: catalogOpt.name || INPATIENT_ENTRUST_ACTIVITY_NAME,
        selectedDrugSpec: catalogOpt.spec || '',
        selectedDrugPrice: catalogOpt.price ?? '',
        productTableName:
          String(catalogOpt.productTableName ?? '').trim() || 'wkf_activity_definition',
        frequency: catalogRate || t.frequency,
        therapyEnum: therapy,
        serviceQuantity: 1,
        totalAmount: 1,
        totalAmountUnit: uCode,
        performOrgId: orgId || undefined,
        performOrgName: orgName || undefined,
        contractId: def.contractId || undefined,
        feeNature: def.feeNature,
        diagnosis: '',
        groupId: String(Date.now()),
        expanded: true,
      },
      {
        feeNatureOptions: feeNatureOptions.value,
        medicationRateOptions: medicationRateOptions.value,
        medicationRouteOptions: medicationRouteOptions.value,
      },
    );
    const seed: AdviceDrugItem = {
      ...seedBase,
      catalogCategoryCode:
        String(catalogOpt.categoryCode ?? '').trim() || INPATIENT_ENTRUST_CATEGORY_CODE,
      totalUnitSalesCode: uCode,
      totalUnitSalesName: uName,
      entrustContent: undefined,
      expanded: true,
    };
    editingAdviceResourceType.value = 'SERVICE';
    clearChangeDoseMode();
    clearEntrustCorrectionMode();
    editorInitialGroup.value = [seed];
    showEditor.value = true;
    editorSessionNonce.value += 1;
    editorForm.value = createEditForm(therapy);
    void nextTick(() => {
      scrollAdviceTableToFirstRow();
    });
  };

  /** 过滤虚拟 editor 行 */
  function onAdviceSelectionChange(selection: AdviceRowItem[]) {
    tableSelection.value = selection.filter((r) => !r.isEditor);
  }

  function clearAdviceTableSelection() {
    adviceTableRef.value?.clearSelection();
    tableSelection.value = [];
  }

  async function withAdviceMutationLoading(fn: () => Promise<void>) {
    adviceMutationLoading.value = true;
    try {
      await fn();
    } finally {
      adviceMutationLoading.value = false;
    }
  }

  /**
   * 签发：有勾选则只签发勾选中的草稿；未勾选则签发当前列表全部草稿。
   */
  const handleSign = async () => {
    if (showEditor.value && editorDirty.value) {
      ElMessage.warning('请先保存或关闭当前编辑卡片');
      return;
    }
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      ElMessage.warning('缺少就诊或患者信息');
      return;
    }
    // 勾选优先；未勾选回落全表草稿
    const flatSel = flattenAdviceRowsForResourceOps(tableSelection.value);
    const useSelection = flatSel.length > 0;
    const candidateRows = useSelection ? flatSel : flattenAdviceRowsForResourceOps(rows.value);
    // 仅 DRAFT 可进签发目标
    const draftRows = candidateRows.filter((r) => rowLooksDraftForSign(r));
    const targets = draftRows
      .map((r) => resourceKeyFromRow(r))
      .filter(Boolean) as DoctorStationAdviceResourceKeyDto[];
    if (targets.length === 0) {
      ElMessage.warning(
        useSelection
          ? '勾选行中没有状态为 DRAFT 的医嘱可签发'
          : '当前列表没有状态为 DRAFT 的医嘱可签发',
      );
      return;
    }
    if (useSelection && targets.length < flatSel.length) {
      ElMessage.warning('已跳过不可签发行（仅草稿可签）');
    }
    await withAdviceMutationLoading(async () => {
      try {
        const res = await httpSignInpatientDoctorStationAdviceBatch({
          encounterId,
          patientId,
          signTargets: targets,
        });
        if (res.success === false) {
          ElMessage.error(resolveUserFacingApiMessage(res.message, '签发失败'));
          return;
        }
        ElMessage.success(resolveUserFacingApiMessage(res.message, '签发成功'));
        clearAdviceTableSelection();
        await loadAdviceList();
      } catch (error: unknown) {
        const raw =
          error && typeof error === 'object' && 'message' in error
            ? (error as { message?: unknown }).message
            : '';
        ElMessage.error(resolveUserFacingApiMessage(raw, '签发失败'));
      }
    });
  };

  /** 将勾选行批量撤回（签退） */
  const handleWithdraw = async () => {
    if (showEditor.value && editorDirty.value) {
      ElMessage.warning('请先保存或关闭当前编辑卡片');
      return;
    }
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      ElMessage.warning('缺少就诊或患者信息');
      return;
    }
    const flatSel = flattenAdviceRowsForResourceOps(tableSelection.value);
    const withdrawable = flatSel.filter((r) => rowLooksWithdrawable(r, rowLooksDraft));
    const targets = withdrawable
      .map((r) => resourceKeyFromRow(r))
      .filter(Boolean) as DoctorStationAdviceResourceKeyDto[];
    if (targets.length === 0) {
      ElMessage.warning('请勾选至少一条已签发且可撤回的医嘱');
      return;
    }
    if (targets.length < flatSel.length) {
      ElMessage.warning('已跳过不可撤回行');
    }
    await withAdviceMutationLoading(async () => {
      try {
        const res = await httpWithdrawInpatientDoctorStationAdviceBatch({
          encounterId,
          patientId,
          targets,
        });
        if (res.success === false) {
          ElMessage.error(resolveUserFacingApiMessage(res.message, '撤回失败'));
          return;
        }
        ElMessage.success(resolveUserFacingApiMessage(res.message, '撤回成功'));
        clearAdviceTableSelection();
        await loadAdviceList();
      } catch (error: unknown) {
        if (isStaleCrossRoleError(error)) {
          await loadAdviceList();
          return;
        }
        const raw =
          error && typeof error === 'object' && 'message' in error
            ? (error as { message?: unknown }).message
            : '';
        ElMessage.error(resolveUserFacingApiMessage(raw, '撤回失败'));
      }
    });
  };

  /** 停嘱：仅长期且已签发医嘱（IF-IP-DOR-20） */
  const handleStopLongTerm = async () => {
    if (showEditor.value && editorDirty.value) {
      ElMessage.warning('请先保存或关闭当前编辑卡片');
      return;
    }
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      ElMessage.warning('缺少就诊或患者信息');
      return;
    }
    const flatSel = flattenAdviceRowsForResourceOps(tableSelection.value);
    const stoppable = flatSel.filter((r) => rowLooksStopLongTermEligible(r));
    const lines = stoppable
      .map((r) => {
        const requestId = String(r.requestId ?? '').trim();
        const productTableName = productTableNameForAdviceRow(r);
        if (!requestId || !productTableName) return null;
        return { requestId, productTableName };
      })
      .filter(Boolean) as Array<{ productTableName: string; requestId: string }>;
    if (lines.length === 0) {
      ElMessage.warning('请勾选至少一条可停嘱的长期医嘱');
      return;
    }
    if (lines.length < flatSel.length) {
      ElMessage.warning('已跳过不可停嘱行');
    }
    // 停嘱默认当前时刻：须晚于开立、不早于入院、不晚于出院（缺字段不拦主路径）
    const selectedPatient = doctorPatientStore.selectedPatient;
    const admissionTime = String(
      selectedPatient?.startTime ?? selectedPatient?.admissionTime ?? '',
    ).trim();
    const dischargeTime = String(selectedPatient?.endTime ?? '').trim();
    const stopNow = dayjs().second(0).millisecond(0).format('YYYY-MM-DD HH:mm:ss');
    for (const row of stoppable) {
      // 仅用接口原始开立时刻，避免列表展示分钟文案丢秒导致误拦
      const openedRaw = String(row.openedTimeRaw ?? '').trim();
      const stopErr = validateChangeStopBusinessTime(stopNow, {
        admissionTime,
        dischargeTime,
        openedTime: openedRaw || undefined,
      });
      if (stopErr) {
        ElMessage.warning(stopErr);
        return;
      }
    }
    await withAdviceMutationLoading(async () => {
      try {
        const res = await httpStopLongTermInpatientDoctorStationAdvice({
          encounterId,
          patientId,
          lines,
        });
        if (res.success === false) {
          ElMessage.error(String(res.message || '').trim() || '停嘱失败');
          return;
        }
        ElMessage.success(String(res.message || '').trim() || '停嘱成功');
        clearAdviceTableSelection();
        await loadAdviceList();
      } catch (error: unknown) {
        const msg =
          error && typeof error === 'object' && 'message' in error
            ? String((error as { message?: unknown }).message)
            : '停嘱失败';
        ElMessage.error(msg);
      }
    });
  };

  /** 取消停嘱：仅长期且已停嘱医嘱（IF-IP-DOR-25） */
  const handleCancelStopLongTerm = async () => {
    if (showEditor.value && editorDirty.value) {
      ElMessage.warning('请先保存或关闭当前编辑卡片');
      return;
    }
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      ElMessage.warning('缺少就诊或患者信息');
      return;
    }
    const flatSel = flattenAdviceRowsForResourceOps(tableSelection.value);
    const cancellable = flatSel.filter((r) => rowLooksCancelStopLongTermEligible(r));
    const lines = cancellable
      .map((r) => {
        const requestId = String(r.requestId ?? '').trim();
        const productTableName = productTableNameForAdviceRow(r);
        if (!requestId || !productTableName) return null;
        return { requestId, productTableName };
      })
      .filter(Boolean) as Array<{ productTableName: string; requestId: string }>;
    if (lines.length === 0) {
      // 已停嘱但护士已停嘱校对：须先退回停嘱校对，提示勿用笼统「无可取消停嘱」
      const blockedByStopCheck = flatSel.filter(
        (r) => rowLooksStopped(r) && rowLooksStopChecked(r),
      );
      if (blockedByStopCheck.length > 0) {
        ElMessage.warning('所选医嘱已停嘱校对，请先由护士在医嘱校对中退回后再取消停嘱');
        return;
      }
      ElMessage.warning('请勾选至少一条已停嘱且尚未停嘱校对的长期医嘱');
      return;
    }
    if (lines.length < flatSel.length) {
      const skippedStopChecked = flatSel.some((r) => rowLooksStopped(r) && rowLooksStopChecked(r));
      if (skippedStopChecked) {
        ElMessage.warning('已跳过已停嘱校对行（须护士先退回停嘱校对）');
      } else {
        ElMessage.warning('已跳过不可取消停嘱行');
      }
    }
    await withAdviceMutationLoading(async () => {
      try {
        const res = await httpCancelStopLongTermInpatientDoctorStationAdvice({
          encounterId,
          patientId,
          lines,
        });
        if (res.success === false) {
          ElMessage.error(String(res.message || '').trim() || '取消停嘱失败');
          return;
        }
        ElMessage.success(String(res.message || '').trim() || '取消停嘱成功');
        clearAdviceTableSelection();
        await loadAdviceList();
      } catch (error: unknown) {
        const msg =
          error && typeof error === 'object' && 'message' in error
            ? String((error as { message?: unknown }).message)
            : '取消停嘱失败';
        ElMessage.error(msg);
      }
    });
  };

  /** 追加皮试：长期且已勾皮试的药品（IF-IP-DOR-27，based_on→该药） */
  const handleAppendSkinTest = async () => {
    if (showEditor.value && editorDirty.value) {
      ElMessage.warning('请先保存或关闭当前编辑卡片');
      return;
    }
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      ElMessage.warning('缺少就诊或患者信息');
      return;
    }
    const flatSel = flattenAdviceRowsForResourceOps(tableSelection.value);
    // 仅长期皮试药可追加 companion「皮试检查」
    const appendable = flatSel.filter((r) => rowLooksAppendSkinTestEligible(r));
    const medicationRequestIds = appendable
      .map((r) => String(r.requestId ?? '').trim())
      .filter(Boolean);
    if (medicationRequestIds.length === 0) {
      ElMessage.warning('请勾选至少一条长期皮试药');
      return;
    }
    if (medicationRequestIds.length < flatSel.length) {
      ElMessage.warning('已跳过不可追加皮试行');
    }
    await withAdviceMutationLoading(async () => {
      try {
        const res = await httpAppendSkinTestCompanionForLongTermMedication({
          encounterId,
          patientId,
          medicationRequestIds,
        });
        if (res?.success === false) {
          ElMessage.error(String(res.message || '').trim() || '追加皮试失败');
          return;
        }
        ElMessage.success(
          String(res.message || '').trim() || '已追加皮试检查，请签发后通知护士执行',
        );
        clearAdviceTableSelection();
        await loadAdviceList();
      } catch (error: unknown) {
        const msg =
          error && typeof error === 'object' && 'message' in error
            ? String((error as { message?: unknown }).message)
            : '追加皮试失败';
        ElMessage.error(msg);
      }
    });
  };

  /**
   * 改量：勾选一条长期药品（VERIFIED/STOPPED），打开编辑卡改剂量频次等；
   * 保存时走 IF-IP-DOR-28，新嘱待签发。
   */
  const handleChangeDose = async () => {
    if (showEditor.value && editorDirty.value) {
      ElMessage.warning('请先保存或关闭当前编辑卡片');
      return;
    }
    const flatSel = flattenAdviceRowsForResourceOps(tableSelection.value);
    const eligible = flatSel.filter((r) => rowLooksChangeDoseEligible(r));
    if (eligible.length !== 1) {
      ElMessage.warning('请勾选一条已校对或已停嘱的长期药品进行改量');
      return;
    }
    const row = eligible[0];
    if (!row) return;
    const sourceId = String(row.requestId ?? '').trim();
    if (!sourceId) {
      ElMessage.warning('缺少源医嘱主键');
      return;
    }
    editingAdviceResourceType.value = (row.resourceType || 'MEDICATION').trim();
    changeDoseSourceRequestId.value = sourceId;
    // 在用改量须传停嘱时间；已停源嘱后端忽略 stopTime
    const sourceStopped = rowLooksStopped(row);
    changeDoseStopTimeEditable.value = !sourceStopped;
    changeDoseStopTime.value = sourceStopped
      ? ''
      : dayjs().second(0).millisecond(0).format('YYYY-MM-DD HH:mm:ss');
    changeDoseSourceOpenedTimeRaw.value = String(row.openedTimeRaw ?? '').trim();
    editorOpening.value = true;
    try {
      const hydrated = await hydrateAdviceDrugItemsForEdit([row]);
      // 改量不可换药：清 requestId；新嘱不得继承源嘱 groupId（否则与旧嘱并组）
      editorInitialGroup.value = hydrated.map((item, index) => ({
        ...item,
        medicationRequestId: undefined,
        groupId: undefined,
        expanded: index === 0,
        therapyEnum: 'LONG_TERM',
      }));
      showEditor.value = true;
      clearAdviceTableSelection();
    } finally {
      editorOpening.value = false;
    }
  };

  /** 起止时间就地改时（点时间展开 DatePicker；精确到秒，缺省秒为 00） */
  const inlineBusinessTimeEdit = reactive({
    rowKey: '',
    timeKind: 'OPENED' as 'OPENED' | 'STOP',
    title: '',
    /** DatePicker 值：YYYY-MM-DD HH:mm:ss */
    value: '',
    requestId: '',
    productTableName: '',
  });

  /** 就地 DatePicker 实例（进入编辑后自动展开面板） */
  const inlineBusinessTimePickerRef = ref<null | { handleOpen?: () => void }>(null);

  /** 绑定就地 DatePicker 实例 */
  const bindInlineBusinessTimePickerRef = (el: unknown) => {
    inlineBusinessTimePickerRef.value = el ? (el as { handleOpen?: () => void }) : null;
  };

  /** 退出就地改时 */
  const cancelInlineBusinessTimeEdit = () => {
    inlineBusinessTimeEdit.rowKey = '';
    inlineBusinessTimeEdit.value = '';
    inlineBusinessTimeEdit.requestId = '';
    inlineBusinessTimeEdit.productTableName = '';
    inlineBusinessTimePickerRef.value = null;
  };

  /** 当前行某类时间是否处于就地编辑 */
  const isInlineBusinessTimeEditing = (
    row: AdviceRowItem,
    timeKind: 'OPENED' | 'STOP',
  ): boolean => {
    return (
      Boolean(inlineBusinessTimeEdit.rowKey) &&
      inlineBusinessTimeEdit.rowKey === row.key &&
      inlineBusinessTimeEdit.timeKind === timeKind
    );
  };

  /** 将界面输入规范为后端 LocalDateTime（yyyy-MM-dd'T'HH:mm:ss） */
  const normalizeBusinessTimeInput = (raw: string): null | string => {
    const s = String(raw ?? '')
      .trim()
      .replaceAll('/', '-');
    if (!s) {
      return null;
    }
    if (/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(?::\d{2})?$/.test(s)) {
      if (s.length === 16) {
        return `${s}:00`;
      }
      return s;
    }
    const matched = s.match(/^(\d{4}-\d{2}-\d{2})[ T](\d{2}:\d{2})(?::(\d{2}))?$/);
    if (!matched) {
      return null;
    }
    const sec = matched[3] || '00';
    return `${matched[1]}T${matched[2]}:${sec}`;
  };

  /** 原始/展示时间 → DatePicker 用 YYYY-MM-DD HH:mm:ss（缺秒补 00） */
  const toBusinessTimePickerValue = (raw?: string, displayFallback?: string): string => {
    const fromRaw = String(raw ?? '').trim();
    let source = '';
    if (fromRaw) {
      const formatted = formatDateTime(fromRaw);
      if (formatted) {
        source = formatted;
      }
    }
    if (!source) {
      source = String(displayFallback ?? '').trim();
    }
    const matched = source.match(/^(\d{4}-\d{2}-\d{2})[ T](\d{2}:\d{2})(?::(\d{2}))?/);
    if (matched) {
      return `${matched[1]} ${matched[2]}:${matched[3] || '00'}`;
    }
    return source;
  };

  /** 当前行是否可点选改开立时间（改错走编辑卡顶栏，列表起止时间只读） */
  const canEditOpenedBusinessTime = (row: AdviceRowItem): boolean => {
    // 病案改错入口：列表起止时间禁止点选，时间改在编辑卡内
    if (props.allowSettledEntrustCorrection) {
      return false;
    }
    if (adviceWriteDisabled.value || row.isEditor) {
      return false;
    }
    return Boolean(String(row.requestId ?? '').trim() && productTableNameForAdviceRow(row));
  };

  /** 当前行是否可点选改停嘱时间（仅已停嘱长期；改错走编辑卡顶栏） */
  const canEditStopBusinessTime = (row: AdviceRowItem): boolean => {
    // 病案改错入口：列表起止时间禁止点选，时间改在编辑卡内
    if (props.allowSettledEntrustCorrection) {
      return false;
    }
    if (adviceWriteDisabled.value) {
      return false;
    }
    return rowLooksCancelStopLongTermEligible(row);
  };

  /**
   * 点起止时间就地改时（IF-IP-DOR-26）。
   * OPENED：可定位医嘱行；STOP：仅已停嘱长期行。
   */
  const beginInlineBusinessTimeEdit = async (timeKind: 'OPENED' | 'STOP', row: AdviceRowItem) => {
    if (showEditor.value && editorDirty.value) {
      ElMessage.warning('请先保存或关闭当前编辑卡片');
      return;
    }
    if (timeKind === 'STOP') {
      if (!canEditStopBusinessTime(row)) {
        return;
      }
    } else if (!canEditOpenedBusinessTime(row)) {
      return;
    }
    const requestId = String(row.requestId ?? '').trim();
    const productTableName = productTableNameForAdviceRow(row);
    if (!requestId || !productTableName) {
      ElMessage.warning('医嘱主键或产品表名缺失');
      return;
    }
    inlineBusinessTimeEdit.rowKey = row.key;
    inlineBusinessTimeEdit.timeKind = timeKind;
    inlineBusinessTimeEdit.title = timeKind === 'STOP' ? '改停嘱时间' : '改开立时间';
    inlineBusinessTimeEdit.requestId = requestId;
    inlineBusinessTimeEdit.productTableName = productTableName;
    inlineBusinessTimeEdit.value =
      timeKind === 'STOP'
        ? toBusinessTimePickerValue(row.stopTimeRaw, row.endTime)
        : toBusinessTimePickerValue(row.openedTimeRaw, row.startTime);
    await nextTick();
    inlineBusinessTimePickerRef.value?.handleOpen?.();
  };

  /**
   * 确认提交就地改开立/停嘱时间。
   * 成组行须展开组内全部成员逐条调 IF-IP-DOR-26（与批量改停嘱一致），
   * 禁止只改合并行首条 requestId，否则组内其余行停嘱/开立时间不同步。
   */
  const confirmInlineBusinessTime = async () => {
    if (!inlineBusinessTimeEdit.rowKey) {
      return;
    }
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      ElMessage.warning('缺少就诊或患者信息');
      cancelInlineBusinessTimeEdit();
      return;
    }
    const title = inlineBusinessTimeEdit.title || '改时间';
    const newTime = normalizeBusinessTimeInput(inlineBusinessTimeEdit.value);
    if (!newTime) {
      ElMessage.warning('请选择有效时间');
      return;
    }
    // 开立：仅入院/出院；停嘱：入院/出院 + 须晚于开立（仅前端提示）
    const selected = doctorPatientStore.selectedPatient;
    const admissionTime = String(selected?.startTime ?? selected?.admissionTime ?? '').trim();
    const dischargeTime = String(selected?.endTime ?? '').trim();
    const editRow =
      rows.value.find((r) => r.key === inlineBusinessTimeEdit.rowKey) ??
      flattenAdviceRowsForResourceOps(rows.value).find(
        (r) => r.key === inlineBusinessTimeEdit.rowKey,
      );
    if (!editRow) {
      ElMessage.warning('未找到当前医嘱行');
      cancelInlineBusinessTimeEdit();
      return;
    }
    // 成组：mergedAdviceRows 展开为多条；非成组：单行自身
    const memberRows = flattenAdviceRowsForResourceOps([editRow]);
    const timeKind = inlineBusinessTimeEdit.timeKind;
    // 仅保留当前操作类型下可改时的成员（与批量改时口径一致）
    const targets = memberRows
      .filter((r) =>
        timeKind === 'STOP' ? canEditStopBusinessTime(r) : canEditOpenedBusinessTime(r),
      )
      .map((r) => {
        const requestId = String(r.requestId ?? '').trim();
        const productTableName = productTableNameForAdviceRow(r);
        if (!requestId || !productTableName) {
          return null;
        }
        return {
          requestId,
          productTableName,
          openedTimeRaw: String(r.openedTimeRaw ?? '').trim(),
        };
      })
      .filter(Boolean) as Array<{
      openedTimeRaw: string;
      productTableName: string;
      requestId: string;
    }>;
    if (targets.length === 0) {
      ElMessage.warning(timeKind === 'STOP' ? '当前行不可改停嘱时间' : '当前行不可改开立时间');
      return;
    }
    if (timeKind === 'OPENED') {
      const openedErr = validateChangeOpenedBusinessTime(newTime, {
        admissionTime,
        dischargeTime,
      });
      if (openedErr) {
        ElMessage.warning(openedErr);
        return;
      }
    } else {
      // 成组逐成员校验：停嘱须晚于各自开立，且落在入出院窗内
      for (const line of targets) {
        const stopErr = validateChangeStopBusinessTime(newTime, {
          admissionTime,
          dischargeTime,
          openedTime: line.openedTimeRaw || undefined,
        });
        if (stopErr) {
          ElMessage.warning(stopErr);
          return;
        }
      }
    }
    // 先退出编辑再提交，避免面板关闭事件清空状态；targets 已快照
    cancelInlineBusinessTimeEdit();
    // 结算后嘱托改错：改时走 IF-IP-DOR-29（同步校对/停嘱校对/执行），不走 IF-IP-DOR-26
    if (editRow && isSettledEntrustCorrectionEligible(editRow)) {
      const requestId = String(editRow.requestId ?? '').trim();
      const content = String(
        editRow.entrustContent ?? entrustCorrectionContentRaw.value ?? editRow.content ?? '',
      ).trim();
      const openedRaw =
        timeKind === 'OPENED'
          ? newTime
          : String(editRow.openedTimeRaw ?? entrustCorrectionOpenedTimeRaw.value ?? '').trim();
      const stopRaw =
        timeKind === 'STOP'
          ? newTime
          : String(editRow.stopTimeRaw ?? entrustCorrectionStopTimeRaw.value ?? '').trim();
      await withAdviceMutationLoading(async () => {
        const ok = await submitSettledEntrustCorrection({
          requestId,
          entrustContent: content,
          newOpenedTime: openedRaw,
          ...(stopRaw ? { newStopTime: stopRaw } : {}),
        });
        if (!ok) {
          await loadAdviceList();
          return;
        }
        // 改错态下同步源行时间快照，便于随后保存正文
        if (timeKind === 'OPENED') {
          entrustCorrectionOpenedTimeRaw.value = toBusinessTimePickerValue(newTime, newTime);
        } else {
          entrustCorrectionStopTimeRaw.value = toBusinessTimePickerValue(newTime, newTime);
        }
        ElMessage.success(`${title}成功`);
        clearAdviceTableSelection();
        await loadAdviceList();
      });
      return;
    }
    await withAdviceMutationLoading(async () => {
      let failMsg = '';
      // 后端无成组扩写；同一 newTime 对组内每条 request 逐行提交
      for (const line of targets) {
        try {
          const res = await httpChangeInpatientDoctorStationAdviceBusinessTime({
            encounterId,
            patientId,
            requestId: line.requestId,
            productTableName: line.productTableName,
            timeKind,
            newTime,
          });
          if (res.success === false) {
            failMsg = String(res.message || '').trim() || `${title}失败`;
            break;
          }
        } catch (error: unknown) {
          failMsg =
            error && typeof error === 'object' && 'message' in error
              ? String((error as { message?: unknown }).message)
              : `${title}失败`;
          break;
        }
      }
      if (failMsg) {
        ElMessage.error(failMsg);
        await loadAdviceList();
        return;
      }
      // 成组多条与单条提示区分，便于操作员确认已整组改时
      if (targets.length > 1) {
        const kindLabel = timeKind === 'STOP' ? '停嘱' : '开立';
        ElMessage.success(`已将成组 ${targets.length} 条医嘱${kindLabel}时间改为同一时刻`);
      } else {
        ElMessage.success(`${title}成功`);
      }
      clearAdviceTableSelection();
      await loadAdviceList();
    });
  };

  /**
   * 勾选中可批量改开立时间的目标行（requestId + 产品表）。
   */
  const resolveBatchOpenedBusinessTimeTargets = (): Array<{
    productTableName: string;
    requestId: string;
  }> => {
    const flatSel = flattenAdviceRowsForResourceOps(tableSelection.value);
    return flatSel
      .filter((r) => canEditOpenedBusinessTime(r))
      .map((r) => {
        const requestId = String(r.requestId ?? '').trim();
        const productTableName = productTableNameForAdviceRow(r);
        if (!requestId || !productTableName) {
          return null;
        }
        return { requestId, productTableName };
      })
      .filter(Boolean) as Array<{ productTableName: string; requestId: string }>;
  };

  /**
   * 批量改开立时间：勾选行统一写成同一时刻（IF-IP-DOR-26 逐行调用）。
   * @param pickerValue DatePicker 值 YYYY-MM-DD HH:mm:ss
   */
  const handleBatchChangeOpenedBusinessTime = async (pickerValue: string) => {
    if (showEditor.value && editorDirty.value) {
      ElMessage.warning('请先保存或关闭当前编辑卡片');
      return;
    }
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      ElMessage.warning('缺少就诊或患者信息');
      return;
    }
    const newTime = normalizeBusinessTimeInput(pickerValue);
    if (!newTime) {
      ElMessage.warning('请选择有效时间');
      return;
    }
    const selectedPatient = doctorPatientStore.selectedPatient;
    const admissionTime = String(
      selectedPatient?.startTime ?? selectedPatient?.admissionTime ?? '',
    ).trim();
    const dischargeTime = String(selectedPatient?.endTime ?? '').trim();
    const openedErr = validateChangeOpenedBusinessTime(newTime, {
      admissionTime,
      dischargeTime,
    });
    if (openedErr) {
      ElMessage.warning(openedErr);
      return;
    }
    const flatSel = flattenAdviceRowsForResourceOps(tableSelection.value);
    const targets = resolveBatchOpenedBusinessTimeTargets();
    if (targets.length === 0) {
      ElMessage.warning('请勾选至少一条可改开立时间的医嘱');
      return;
    }
    if (targets.length < flatSel.length) {
      ElMessage.warning('已跳过不可改开立时间的行');
    }
    await withAdviceMutationLoading(async () => {
      let failMsg = '';
      // 后端无批量改时接口，同一 newTime 逐行提交
      for (const line of targets) {
        try {
          const res = await httpChangeInpatientDoctorStationAdviceBusinessTime({
            encounterId,
            patientId,
            requestId: line.requestId,
            productTableName: line.productTableName,
            timeKind: 'OPENED',
            newTime,
          });
          if (res.success === false) {
            failMsg = String(res.message || '').trim() || '改开立时间失败';
            break;
          }
        } catch (error: unknown) {
          failMsg =
            error && typeof error === 'object' && 'message' in error
              ? String((error as { message?: unknown }).message)
              : '改开立时间失败';
          break;
        }
      }
      if (failMsg) {
        ElMessage.error(failMsg);
        await loadAdviceList();
        return;
      }
      ElMessage.success(`已将 ${targets.length} 条医嘱开立时间改为同一时刻`);
      clearAdviceTableSelection();
      await loadAdviceList();
    });
  };

  /**
   * 勾选中可批量改停嘱时间的目标行（已停嘱长期且未护核）。
   */
  const resolveBatchStopBusinessTimeTargets = (): Array<{
    openedTimeRaw: string;
    productTableName: string;
    requestId: string;
  }> => {
    const flatSel = flattenAdviceRowsForResourceOps(tableSelection.value);
    return flatSel
      .filter((r) => canEditStopBusinessTime(r))
      .map((r) => {
        const requestId = String(r.requestId ?? '').trim();
        const productTableName = productTableNameForAdviceRow(r);
        if (!requestId || !productTableName) {
          return null;
        }
        return {
          requestId,
          productTableName,
          openedTimeRaw: String(r.openedTimeRaw ?? '').trim(),
        };
      })
      .filter(Boolean) as Array<{
      openedTimeRaw: string;
      productTableName: string;
      requestId: string;
    }>;
  };

  /**
   * 批量改停嘱时间：勾选行统一写成同一时刻（IF-IP-DOR-26 逐行调用）。
   * @param pickerValue DatePicker 值 YYYY-MM-DD HH:mm:ss
   */
  const handleBatchChangeStopBusinessTime = async (pickerValue: string) => {
    if (showEditor.value && editorDirty.value) {
      ElMessage.warning('请先保存或关闭当前编辑卡片');
      return;
    }
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      ElMessage.warning('缺少就诊或患者信息');
      return;
    }
    const newTime = normalizeBusinessTimeInput(pickerValue);
    if (!newTime) {
      ElMessage.warning('请选择有效时间');
      return;
    }
    const selectedPatient = doctorPatientStore.selectedPatient;
    const admissionTime = String(
      selectedPatient?.startTime ?? selectedPatient?.admissionTime ?? '',
    ).trim();
    const dischargeTime = String(selectedPatient?.endTime ?? '').trim();
    const flatSel = flattenAdviceRowsForResourceOps(tableSelection.value);
    const targets = resolveBatchStopBusinessTimeTargets();
    if (targets.length === 0) {
      ElMessage.warning('请勾选至少一条可改停嘱时间的医嘱');
      return;
    }
    if (targets.length < flatSel.length) {
      ElMessage.warning('已跳过不可改停嘱时间的行');
    }
    // 逐行校验：停嘱须晚于各自开立，且落在入出院窗内
    for (const line of targets) {
      const stopErr = validateChangeStopBusinessTime(newTime, {
        admissionTime,
        dischargeTime,
        openedTime: line.openedTimeRaw || undefined,
      });
      if (stopErr) {
        ElMessage.warning(stopErr);
        return;
      }
    }
    await withAdviceMutationLoading(async () => {
      let failMsg = '';
      // 后端无批量改时接口，同一 newTime 逐行提交
      for (const line of targets) {
        try {
          const res = await httpChangeInpatientDoctorStationAdviceBusinessTime({
            encounterId,
            patientId,
            requestId: line.requestId,
            productTableName: line.productTableName,
            timeKind: 'STOP',
            newTime,
          });
          if (res.success === false) {
            failMsg = String(res.message || '').trim() || '改停嘱时间失败';
            break;
          }
        } catch (error: unknown) {
          failMsg =
            error && typeof error === 'object' && 'message' in error
              ? String((error as { message?: unknown }).message)
              : '改停嘱时间失败';
          break;
        }
      }
      if (failMsg) {
        ElMessage.error(failMsg);
        await loadAdviceList();
        return;
      }
      ElMessage.success(`已将 ${targets.length} 条医嘱停嘱时间改为同一时刻`);
      clearAdviceTableSelection();
      await loadAdviceList();
    });
  };

  /** DatePicker 面板关闭：未提交则退出编辑态 */
  const handleInlineBusinessTimeVisible = (open: boolean) => {
    if (open) {
      return;
    }
    void nextTick(() => {
      if (!inlineBusinessTimeEdit.rowKey) {
        return;
      }
      cancelInlineBusinessTimeEdit();
    });
  };

  /** 将勾选草稿行以 DELETE 行方式提交暂存批次 */
  const handleDelete = async () => {
    if (showEditor.value && editorDirty.value) {
      ElMessage.warning('请先保存或关闭当前编辑卡片');
      return;
    }
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      ElMessage.warning('缺少就诊或患者信息');
      return;
    }
    const flatSelDel = flattenAdviceRowsForResourceOps(tableSelection.value);
    const deletable = flatSelDel.filter((r) => rowLooksDeletable(r, rowLooksDraft));
    const lines: InpatientDoctorStationAdviceDraftLineRequest[] = [];
    let skippedMissingTherapy = 0;
    for (const row of deletable) {
      const therapyFields = therapyDraftFieldsFromAdviceRow(row);
      if (!therapyFields) {
        skippedMissingTherapy += 1;
        continue;
      }
      const rid = String(row.requestId ?? '').trim();
      const ptn = productTableNameForAdviceRow(row);
      lines.push({
        lineOp: 'DELETE',
        requestId: rid,
        ...therapyFields,
        ...(ptn ? { productTableName: ptn } : {}),
      });
    }
    if (lines.length === 0) {
      if (skippedMissingTherapy > 0) {
        ElMessage.warning('无法删除：所选医嘱缺少长期/临时类型');
      } else {
        ElMessage.warning('请勾选至少一条可删除的草稿医嘱');
      }
      return;
    }
    if (lines.length < flatSelDel.length) {
      const parts: string[] = ['已跳过不可删除行（仅草稿可删）'];
      if (skippedMissingTherapy > 0) {
        parts.push('已跳过缺少长期/临时类型的医嘱');
      }
      ElMessage.warning(parts.join('；'));
    } else if (skippedMissingTherapy > 0) {
      ElMessage.warning('已跳过缺少长期/临时类型的医嘱');
    }
    await withAdviceMutationLoading(async () => {
      try {
        const res = await httpSaveInpatientDoctorStationAdviceDraftBatch({
          encounterId,
          patientId,
          lines,
        });
        if (res.success === false) {
          ElMessage.error(String(res.message || '').trim() || '删除失败');
          return;
        }
        ElMessage.success('删除成功');
        clearAdviceTableSelection();
        await loadAdviceList();
      } catch (error: unknown) {
        const msg =
          error && typeof error === 'object' && 'message' in error
            ? String((error as { message?: unknown }).message)
            : '删除失败';
        ElMessage.error(msg);
      }
    });
  };

  function handleToolbarPlaceholder(featureLabel: string) {
    ElMessage.info(`${featureLabel}功能开发中`);
  }

  /** 勾选行中：西药 + 草稿 + 有 `requestId`（IF-DOR-17 仅药品申请主键可操作组号）。 */
  function medicationDraftRowsWithRequestId(from: AdviceRowItem[]) {
    return from.filter((r) => {
      if (r.isEditor) return false;
      if (!rowLooksDraft(r)) return false;
      const rt = String(r.resourceType ?? '')
        .trim()
        .toUpperCase();
      if (rt !== 'MEDICATION') return false;
      return Boolean(String(r.requestId ?? '').trim());
    });
  }

  /** 签发/批量写前：编辑卡不能有未保存内容 */
  function assertEditorSavedForToolbarBatch(): boolean {
    if (showEditor.value && editorDirty.value) {
      ElMessage.warning('请先保存或关闭当前编辑卡片');
      return false;
    }
    return true;
  }

  /** IF-DOR-17：拆组（`clearGroupIds` → domain `group_id=null`） */
  const handleMedicationUngroup = async () => {
    if (!assertEditorSavedForToolbarBatch()) return;
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      ElMessage.warning('缺少就诊或患者信息');
      return;
    }
    const flatUg = flattenAdviceRowsForResourceOps(tableSelection.value);
    const meds = medicationDraftRowsWithRequestId(flatUg);
    const withGroup = meds.filter((r) => String(r.groupId ?? '').trim() !== '');
    if (withGroup.length === 0) {
      ElMessage.warning('请勾选已并组（带组号）的草稿药品医嘱');
      return;
    }
    if (withGroup.length < flatUg.length) {
      ElMessage.warning('已跳过非药品、非草稿或无组号的行');
    }
    const clearGroupIds = withGroup.map((r) => String(r.requestId).trim());
    try {
      const res = await httpUpdateInpatientDoctorStationMedicationAdviceGroups({
        encounterId,
        patientId,
        clearGroupIds,
      });
      if (res.success === false) {
        ElMessage.error(String(res.message || '').trim() || '拆组失败');
        return;
      }
      ElMessage.success(String(res.message || '').trim() || '拆组成功');
      clearAdviceTableSelection();
      await loadAdviceList();
    } catch (error: unknown) {
      const msg =
        error && typeof error === 'object' && 'message' in error
          ? String((error as { message?: unknown }).message)
          : '拆组失败';
      ElMessage.error(msg);
    }
  };

  /** IF-DOR-17：并组（`assignGroup` → 写入同一 `group_id`） */
  const handleMedicationAssignGroup = async () => {
    if (!assertEditorSavedForToolbarBatch()) return;
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      ElMessage.warning('缺少就诊或患者信息');
      return;
    }
    const flatAg = flattenAdviceRowsForResourceOps(tableSelection.value);
    const meds = medicationDraftRowsWithRequestId(flatAg);
    if (meds.length === 0) {
      ElMessage.warning('请勾选至少一条草稿药品医嘱（需已暂存含 requestId）');
      return;
    }
    if (meds.length < flatAg.length) {
      ElMessage.warning('已跳过非药品或非草稿的行');
    }
    // 并组前本地校验频次唯一（与后端 BR-IP-ORD-033 / EX-IP-ORD-308 同口径）
    const rateSet = new Set(
      meds.map((r) => String(r.frequency ?? '').trim()).filter((c) => c !== ''),
    );
    if (rateSet.size > 1) {
      ElMessage.warning('同组成组药品的用药频次须一致，请统一后再并组');
      return;
    }
    /** 每组并组操作使用新的毫秒时间戳，保证与近期其他并组组号不冲突 */
    const groupIdRaw = String(Date.now());
    try {
      const res = await httpUpdateInpatientDoctorStationMedicationAdviceGroups({
        encounterId,
        patientId,
        assignGroup: {
          groupId: groupIdRaw,
          medicationRequestIds: meds.map((r) => String(r.requestId).trim()),
        },
      });
      if (res.success === false) {
        ElMessage.error(String(res.message || '').trim() || '并组失败');
        return;
      }
      ElMessage.success(String(res.message || '').trim() || '并组成功');
      clearAdviceTableSelection();
      await loadAdviceList();
    } catch (error: unknown) {
      const msg =
        error && typeof error === 'object' && 'message' in error
          ? String((error as { message?: unknown }).message)
          : '并组失败';
      ElMessage.error(msg);
    }
  };

  /** 切换列表长临/出院带药筛选并重新拉数 */
  function setListTherapyFilter(code: '' | InpatientAdviceTherapyType) {
    if (listTherapyFilter.value === code) return;
    listTherapyFilter.value = code;
    void loadAdviceList();
  }

  /** 按当前时间排序方向，用缓存的原始行重算列表 */
  function applyAdviceListFromSource() {
    const merged = mergeMedicationAdviceRowsForListDisplay(
      adviceListSourceDtos.value,
      timeSortOrder.value,
      { includeTcmPrescriptions: props.includeTcmPrescriptions === true },
    );
    // 同申请单一行；耗材/采血费等挂主行辅助行（对齐门诊）
    rows.value = prepareInpatientAdviceListWithServiceApplyBoundChildren(merged);
  }

  /** 表头切换开立时间升序 / 倒序（仅两种状态） */
  function toggleTimeSortOrder() {
    timeSortOrder.value = timeSortOrder.value === 'desc' ? 'asc' : 'desc';
    applyAdviceListFromSource();
  }

  /** 选中就诊变化时拉取医嘱主表 */
  async function loadAdviceList() {
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      adviceListSourceDtos.value = [];
      rows.value = [];
      adviceListLoading.value = false;
      return;
    }
    adviceListLoading.value = true;
    try {
      const therapyTypeCode = String(listTherapyFilter.value ?? '').trim() || undefined;
      const res = await httpListInpatientDoctorStationAdvice({
        encounterId,
        patientId,
        ...(therapyTypeCode ? { therapyTypeCode } : {}),
        ...(props.includeTcmPrescriptions === true ? { includeTcmMedication: true } : {}),
      });
      const { content: list } = parsePagedRowsFromApiData<InpatientDoctorStationAdviceRowDto>(res);
      adviceListSourceDtos.value = list;
      applyAdviceListFromSource();
      notifyEncounterFeeRefresh();
    } catch {
      adviceListSourceDtos.value = [];
      rows.value = [];
    } finally {
      adviceListLoading.value = false;
    }
  }

  /** IF-DOR-18：术语下拉 */
  async function loadAdviceInit() {
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      medicationRateOptions.value = [];
      dayTimesCountByRateCode.value = {};
      medicationRouteOptions.value = [];
      medicationSpeedOptions.value = [];
      feeNatureOptions.value = [];
      return;
    }
    try {
      const [res, chargeTypes] = await Promise.all([
        httpInitInpatientDoctorStationAdvice({ encounterId, patientId }),
        getChargeTypeListApi().catch(() => []),
      ]);
      medicationRateOptions.value = res.medicationRateOptions ?? [];
      dayTimesCountByRateCode.value = res.dayTimesCountByRateCode ?? {};
      medicationRouteOptions.value = res.medicationRouteOptions ?? [];
      medicationSpeedOptions.value = res.medicationSpeedOptions ?? [];
      feeNatureOptions.value = enrichFeeNatureOptionsWithCategory(
        res.feeNatureOptions ?? [],
        chargeTypes,
      );
    } catch {
      medicationRateOptions.value = [];
      dayTimesCountByRateCode.value = {};
      medicationRouteOptions.value = [];
      medicationSpeedOptions.value = [];
      feeNatureOptions.value = [];
    }
  }

  /** 医嘱目录远程分页 */
  const queryProductOptions = async (params: ProductQueryParams) => {
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      return { content: [] as AdviceProductOption[], totalElements: 0 };
    }
    const orgRaw = authStore.getSelectedOrganization();
    const organizationUnitId =
      orgRaw !== null && orgRaw !== undefined && String(orgRaw).trim() !== ''
        ? String(orgRaw)
        : undefined;
    try {
      const catalogTables =
        params.productTableNames && params.productTableNames.length > 0
          ? params.productTableNames.filter((t) =>
              (INPATIENT_ADVICE_CATALOG_TABLE_NAMES as readonly string[]).includes(t),
            )
          : [...INPATIENT_ADVICE_CATALOG_TABLE_NAMES];
      const res = await httpPageInpatientDoctorStationAdviceCatalog({
        encounterId,
        patientId,
        organizationUnitId,
        keyword: params.keyword?.trim() || undefined,
        pageNo: params.pageNo,
        pageSize: params.pageSize,
        productTableNames: catalogTables,
        excludeMedicationCategoryCodes: [
          ...WESTERN_ADVICE_CATALOG_EXCLUDE_MEDICATION_CATEGORY_CODES,
        ],
        // 院点可排除检验/检查/治疗，迫使仅走申请单（申请单选品不传）
        excludeCategoryCodes: [...ADVICE_CATALOG_EXCLUDE_SERVICE_APPLY_CATEGORY_CODES],
        positiveQuantityOnly: params.positiveQuantityOnly,
      });
      const { content: rawRows, totalCount } =
        parsePagedRowsFromApiData<InpatientDoctorStationAdviceCatalogRowDto>(res);
      // 护理级别（category 26）仅快捷「护理」入口开立，普通选品下拉按类型过滤掉（BR-IP-ORD-026⑥）
      const content = rawRows
        .filter((row) => !isNursingLevelCatalogRow(row))
        .map((item) => mapCatalogRowToOption(item));
      return { content, totalElements: totalCount };
    } catch {
      return { content: [] as AdviceProductOption[], totalElements: 0 };
    }
  };

  async function fetchCatalogOptionsByPrepickedKeys(
    keys: PrepickedProductKeyDto[],
  ): Promise<AdviceProductOption[]> {
    if (keys.length === 0) return [];
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) return [];
    const orgRaw = authStore.getSelectedOrganization();
    const organizationUnitId =
      orgRaw !== null && orgRaw !== undefined && String(orgRaw).trim() !== ''
        ? String(orgRaw)
        : undefined;
    try {
      const res = await httpPageInpatientDoctorStationAdviceCatalog({
        encounterId,
        patientId,
        organizationUnitId,
        pageNo: 1,
        pageSize: Math.max(keys.length, 20),
        prepickedProductKeys: keys,
        productTableNames: [...INPATIENT_ADVICE_CATALOG_TABLE_NAMES],
        excludeMedicationCategoryCodes: [
          ...WESTERN_ADVICE_CATALOG_EXCLUDE_MEDICATION_CATEGORY_CODES,
        ],
        excludeCategoryCodes: [...ADVICE_CATALOG_EXCLUDE_SERVICE_APPLY_CATEGORY_CODES],
      });
      const { content: rawRows } =
        parsePagedRowsFromApiData<InpatientDoctorStationAdviceCatalogRowDto>(res);
      return rawRows.map((item) => mapCatalogRowToOption(item));
    } catch {
      return [];
    }
  }

  async function hydrateAdviceDrugItemsForEdit(
    rows: AdviceRowItem[],
    options?: { skipCatalog?: boolean },
  ): Promise<AdviceDrugItem[]> {
    const keys = rows
      .map((row) => prepickedKeyFromListRow(row))
      .filter((k): k is PrepickedProductKeyDto => k !== null);
    // 目录分页查询较重（库存库位/定价）；仅用列表行回填时跳过
    const catalogList = options?.skipCatalog ? [] : await fetchCatalogOptionsByPrepickedKeys(keys);
    const catalogMap = new Map<string, AdviceProductOption>();
    for (const opt of catalogList) {
      const id = String(opt.productDefinitionId ?? '').trim();
      const tbl = String(opt.productTableName ?? '').trim();
      if (id && tbl) catalogMap.set(`${tbl}:${id}`, opt);
    }
    const ctx = {
      feeNatureOptions: feeNatureOptions.value,
      medicationRateOptions: medicationRateOptions.value,
      medicationRouteOptions: medicationRouteOptions.value,
    };

    return rows.map((row, index) => {
      const seed = buildAdviceDrugItemSeedFromListRow(row);
      const key = prepickedKeyFromListRow(row);
      const catalog = key
        ? catalogMap.get(`${key.productTableName}:${key.productDefinitionId}`)
        : undefined;
      const base = createAdviceDrugItem(seed, ctx);
      const therapyCode = String(row.therapyTypeCode ?? seed.therapyEnum ?? '')
        .trim()
        .toUpperCase();
      const merged = catalog
        ? mergeCatalogIntoAdviceDrugItemForEdit({ ...base, ...seed }, catalog, {
            resourceType: row.resourceType,
            therapyTypeCode: row.therapyTypeCode,
          })
        : {
            ...seed,
            // 无目录时仍回显分次 schedule，避免撤回后再编辑丢「用量不一致」
            ...hydrateDoseScheduleSlots({ doseSchedule: seed.listDoseSchedule }),
          };
      // 临时：后端可能清空 rate_code，回填时默认「立即」
      const frequency =
        String(merged.frequency ?? seed.frequency ?? base.frequency ?? '').trim() ||
        defaultMedicationRateCode(ctx.medicationRateOptions, therapyCode);
      return inferDoseBandConvertK({
        ...base,
        ...merged,
        frequency,
        medicationRequestId:
          String(row.requestId ?? '').trim() || seed.medicationRequestId || undefined,
        expanded: index === 0,
      } as AdviceDrugItem);
    });
  }

  const handleCloseEditor = () => {
    showEditor.value = false;
    editorDirty.value = false;
    editingAdviceResourceType.value = '';
    clearChangeDoseMode();
    clearEntrustCorrectionMode();
    editorInitialGroup.value = [];
  };

  /**
   * 结算后嘱托改错：打开编辑卡改正文 + 顶栏开立/停嘱时间，一次保存提交。
   *
   * @param row 本人开立的嘱托行
   */
  const handleOpenSettledEntrustCorrection = async (row: AdviceRowItem) => {
    if (!isSettledEntrustCorrectionEligible(row)) {
      ElMessage.warning('仅本人开立的嘱托医嘱可改错');
      return;
    }
    if (showEditor.value && editorDirty.value) {
      ElMessage.warning('请先保存或关闭当前编辑卡片');
      return;
    }
    const requestId = String(row.requestId ?? '').trim();
    if (!requestId) {
      ElMessage.warning('缺少医嘱主键');
      return;
    }
    clearChangeDoseMode();
    editingAdviceResourceType.value = (row.resourceType || 'SERVICE').trim();
    entrustCorrectionRequestId.value = requestId;
    // 与行内改时同一归一：避免列表展示串无法过保存校验
    entrustCorrectionOpenedTimeRaw.value = toBusinessTimePickerValue(
      row.openedTimeRaw,
      row.startTime,
    );
    const stopPicker = toBusinessTimePickerValue(row.stopTimeRaw, row.endTime);
    const stopped =
      rowLooksStopped(row) || Boolean(String(row.stopTimeRaw ?? '').trim());
    entrustCorrectionStopTimeEditable.value = stopped;
    entrustCorrectionStopTimeRaw.value = stopped ? stopPicker : '';
    entrustCorrectionContentRaw.value = String(row.entrustContent ?? row.content ?? '').trim();
    editorOpening.value = true;
    try {
      // 改错只动正文/频次/时间，目录的单价与单位用不上，直接用列表行回填
      const hydrated = await hydrateAdviceDrugItemsForEdit([row], { skipCatalog: true });
      editorInitialGroup.value = hydrated.map((item, index) => ({
        ...item,
        // 资格已按嘱托判定；列表行类目可能只落在 serviceCategoryEnum，保存门禁按此识别嘱托
        catalogCategoryCode: INPATIENT_ENTRUST_CATEGORY_CODE,
        expanded: index === 0,
      }));
      showEditor.value = true;
      clearAdviceTableSelection();
    } catch {
      clearEntrustCorrectionMode();
      ElMessage.error('加载嘱托编辑数据失败');
    } finally {
      editorOpening.value = false;
    }
  };

  /**
   * 提交结算后嘱托改错（IF-IP-DOR-29）。
   *
   * @param params 正文与开立/停嘱时间
   */
  async function submitSettledEntrustCorrection(params: {
    entrustContent: string;
    newOpenedTime: string;
    newStopTime?: string;
    rateCode?: string;
    requestId: string;
  }): Promise<boolean> {
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      ElMessage.warning('缺少就诊或患者信息');
      return false;
    }
    const content = String(params.entrustContent ?? '').trim();
    if (!content) {
      ElMessage.warning('请填写嘱托内容');
      return false;
    }
    const opened = normalizeBusinessTimeInput(params.newOpenedTime);
    if (!opened) {
      ElMessage.warning('请选择有效开立时间');
      return false;
    }
    let stopIso: string | undefined;
    const stopRaw = String(params.newStopTime ?? '').trim();
    if (stopRaw) {
      const stopNorm = normalizeBusinessTimeInput(stopRaw);
      if (!stopNorm) {
        ElMessage.warning('请选择有效停嘱时间');
        return false;
      }
      stopIso = stopNorm;
    }
    // 与 IF-IP-DOR-26 同口径：开立/停嘱不得早于入院、不得晚于出院；停嘱须晚于开立
    const selectedPatient = doctorPatientStore.selectedPatient;
    const admissionTime = String(
      selectedPatient?.startTime ?? selectedPatient?.admissionTime ?? '',
    ).trim();
    const dischargeTime = String(selectedPatient?.endTime ?? '').trim();
    const openedBoundErr = validateChangeOpenedBusinessTime(opened, {
      admissionTime,
      dischargeTime,
    });
    if (openedBoundErr) {
      ElMessage.warning(openedBoundErr);
      return false;
    }
    // 代执行=开立+2分钟，亦不得晚于出院
    const executeBoundErr = validateSettledEntrustCorrectionExecuteNotAfterDischarge(
      opened,
      dischargeTime,
    );
    if (executeBoundErr) {
      ElMessage.warning(executeBoundErr);
      return false;
    }
    if (stopIso) {
      const stopBoundErr = validateChangeStopBusinessTime(stopIso, {
        admissionTime,
        dischargeTime,
        openedTime: opened,
      });
      if (stopBoundErr) {
        ElMessage.warning(stopBoundErr);
        return false;
      }
    }
    try {
      const rateCode = String(params.rateCode ?? '').trim();
      const res = await httpCorrectSettledEntrustInpatientDoctorStationAdvice({
        encounterId,
        patientId,
        requestId: params.requestId,
        entrustContent: content,
        newOpenedTime: opened,
        ...(stopIso ? { newStopTime: stopIso } : {}),
        ...(rateCode ? { rateCode } : {}),
      });
      if (res.success === false) {
        ElMessage.error(String(res.message || '').trim() || '改错失败');
        return false;
      }
      return true;
    } catch (error: unknown) {
      const msg =
        error && typeof error === 'object' && 'message' in error
          ? String((error as { message?: unknown }).message)
          : '改错失败';
      ElMessage.error(msg);
      return false;
    }
  }

  function isInAdviceEscOverlay(target: EventTarget | null): boolean {
    const el = target instanceof HTMLElement ? target : null;
    return Boolean(el?.closest?.(ADVICE_ESC_OVERLAY_SELECTOR));
  }

  let adviceEscKeydownAttached = false;

  function onAdviceTabDocumentKeydown(event: KeyboardEvent) {
    if (event.key !== 'Escape') return;
    if (!showEditor.value) return;
    if (isInAdviceEscOverlay(event.target)) return;
    if (isInAdviceEscOverlay(document.activeElement)) return;

    event.preventDefault();
    event.stopPropagation();
    handleCloseEditor();
  }

  function attachAdviceEscKeydown() {
    if (adviceEscKeydownAttached) return;
    document.addEventListener('keydown', onAdviceTabDocumentKeydown, true);
    adviceEscKeydownAttached = true;
  }

  function detachAdviceEscKeydown() {
    if (!adviceEscKeydownAttached) return;
    document.removeEventListener('keydown', onAdviceTabDocumentKeydown, true);
    adviceEscKeydownAttached = false;
  }

  /** 编辑卡「保存」：普通暂存或改量提交（IF-IP-DOR-28） */
  const handleSaveGroup = async (groupItems: AdviceDrugItem[]) => {
    if (groupItems.length === 0) return;
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      ElMessage.warning('缺少就诊或患者信息，无法保存');
      return;
    }
    const invalidEntry = groupItems
      .map((item, i) => ({ item, i }))
      .find(({ item }) => !validateWesternRow(item));
    if (invalidEntry) {
      const { item, i } = invalidEntry;
      const n = i + 1;
      const kind = String(item.selectedId ?? '').trim()
        ? inferAdviceLineEditorKind(item)
        : 'MEDICATION';
      if (kind === 'SERVICE') {
        if (isInpatientDischargeMedicationTherapy(item.therapyEnum)) {
          ElMessage.warning(`第${n}条医嘱：出院带药仅允许开立药品`);
        } else if (isEntrustAdviceDrugItem(item)) {
          ElMessage.warning(`第${n}条嘱托医嘱：请填写频次与嘱托内容`);
        } else {
          const longTerm =
            String(item.therapyEnum ?? '')
              .trim()
              .toUpperCase() === 'LONG_TERM';
          ElMessage.warning(
            longTerm
              ? `第${n}条诊疗医嘱：请完善数量、频次与执行科室`
              : `第${n}条诊疗医嘱：请完善数量、执行次数与执行科室`,
          );
        }
      } else if (kind === 'DEVICE') {
        ElMessage.warning(`第${n}条耗材医嘱：数量须大于 0，并须填写单位`);
      } else {
        const longTerm =
          String(item.therapyEnum ?? '')
            .trim()
            .toUpperCase() === 'LONG_TERM';
        ElMessage.warning(
          longTerm
            ? `第${n}条药品医嘱：请完善费用性质、用法、频次、单次用量等必填项`
            : `第${n}条药品医嘱：请完善费用性质、用法、频次、单次用量、总量与单位等必填项`,
        );
      }
      return;
    }

    // 结算后嘱托改错：正文 + 顶栏开立/停嘱时间一次提交（IF-IP-DOR-29）
    const correctionRequestId = entrustCorrectionRequestId.value.trim();
    if (correctionRequestId) {
      const first = groupItems[0];
      if (!first || !isEntrustAdviceDrugItem(first)) {
        ElMessage.warning('改错仅支持嘱托医嘱');
        return;
      }
      const content = String(first.entrustContent ?? '').trim();
      const rateCode = String(first.frequency ?? '').trim();
      const openedRaw = String(entrustCorrectionOpenedTimeRaw.value ?? '').trim();
      // 仅源嘱已停嘱时提交停嘱时间
      const stopRaw = entrustCorrectionStopTimeEditable.value
        ? String(entrustCorrectionStopTimeRaw.value ?? '').trim()
        : '';
      if (entrustCorrectionStopTimeEditable.value && !stopRaw) {
        ElMessage.warning('请选择有效停嘱时间');
        return;
      }
      await withAdviceMutationLoading(async () => {
        const ok = await submitSettledEntrustCorrection({
          requestId: correctionRequestId,
          entrustContent: content,
          newOpenedTime: openedRaw,
          ...(stopRaw ? { newStopTime: stopRaw } : {}),
          ...(rateCode ? { rateCode } : {}),
        });
        if (!ok) {
          return;
        }
        ElMessage.success('改错成功');
        handleCloseEditor();
        clearAdviceTableSelection();
        await loadAdviceList();
      });
      return;
    }

    // 改量：停旧+同药草稿，落待签发，不走普通暂存 UPDATE
    const doseChangeSourceId = changeDoseSourceRequestId.value.trim();
    if (doseChangeSourceId) {
      const first = groupItems[0];
      if (!first) return;
      let lines: InpatientDoctorStationAdviceDraftLineRequest[];
      try {
        // 强制当新建行组包，避免带上源嘱 requestId 走 UPDATE
        lines = buildAdviceDraftLines(
          groupItems.map((it) => ({
            ...it,
            medicationRequestId: undefined,
          })),
        );
      } catch (error) {
        ElMessage.error(error instanceof Error ? error.message : '请求组包失败');
        return;
      }
      const payload = lines[0]?.medicationPayload;
      if (!payload) {
        ElMessage.warning('改量须为药品医嘱');
        return;
      }
      let stopTimeIso: string | undefined;
      if (changeDoseStopTimeEditable.value) {
        const normalized = normalizeBusinessTimeInput(changeDoseStopTime.value);
        if (!normalized) {
          ElMessage.warning('请填写原嘱停嘱时间');
          return;
        }
        const selectedPatient = doctorPatientStore.selectedPatient;
        const admissionTime = String(
          selectedPatient?.startTime ?? selectedPatient?.admissionTime ?? '',
        ).trim();
        const dischargeTime = String(selectedPatient?.endTime ?? '').trim();
        const stopErr = validateChangeStopBusinessTime(normalized, {
          admissionTime,
          dischargeTime,
          openedTime: changeDoseSourceOpenedTimeRaw.value || undefined,
        });
        if (stopErr) {
          ElMessage.warning(stopErr);
          return;
        }
        stopTimeIso = normalized;
      }
      await withAdviceMutationLoading(async () => {
        try {
          const res = await httpChangeLongTermMedicationDoseInpatientDoctorStationAdvice({
            encounterId,
            patientId,
            sourceMedicationRequestId: doseChangeSourceId,
            medicationPayload: payload,
            ...(stopTimeIso ? { stopTime: stopTimeIso } : {}),
          });
          if (res?.success === false) {
            ElMessage.error(String(res.message || '').trim() || '改量失败');
            return;
          }
          ElMessage.success(
            String(res.message || '').trim() || '改量成功，新嘱为待签发，请签发后生效',
          );
          clearChangeDoseMode();
          showEditor.value = false;
          editorDirty.value = false;
          editingAdviceResourceType.value = '';
          editorInitialGroup.value = [];
          clearAdviceTableSelection();
          await loadAdviceList();
        } catch (error: unknown) {
          const msg =
            error && typeof error === 'object' && 'message' in error
              ? String((error as { message?: unknown }).message)
              : '改量失败';
          ElMessage.error(msg);
        }
      });
      return;
    }

    let lines: InpatientDoctorStationAdviceDraftLineRequest[];
    try {
      // 换药：UPDATE 不改 medicationId → 清空 requestId 走 CREATE，并由 removed 发出旧行 DELETE
      const itemsForSave = clearRequestIdForReplacedMedicationDefinitions(
        editorInitialGroup.value,
        groupItems,
      );
      const removedDeleteLines = collectRemovedAdviceDraftDeleteLines(
        editorInitialGroup.value,
        itemsForSave,
      );
      lines = [...removedDeleteLines, ...buildAdviceDraftLines(itemsForSave)];
    } catch (error) {
      ElMessage.error(error instanceof Error ? error.message : '请求组包失败');
      return;
    }
    await withAdviceMutationLoading(async () => {
      try {
        const res = await saveInpatientAdviceDraftBatchWithManualUsageBind({
          encounterId,
          patientId,
          lines,
          existingAdviceRows: rows.value,
        });
        if (res.success === false) {
          ElMessage.error(String(res.message || '').trim() || '保存失败');
          return;
        }
        ElMessage.success('保存成功');
        await loadAdviceList();
        editingAdviceResourceType.value = '';
        editorDirty.value = false;
        editorInitialGroup.value = [createEmptyWesternDrugLine()];
        void nextTick(() => {
          void nextTick(() => {
            bumpOrderSelectFocusTrigger();
          });
        });
      } catch (error: unknown) {
        const msg =
          error && typeof error === 'object' && 'message' in error
            ? String((error as { message?: unknown }).message)
            : '保存失败';
        ElMessage.error(msg);
      }
    });
  };

  /** 编辑卡删除已保存行：立即以 DELETE 行提交暂存批次 */
  const handleDeleteDrugInEditor = async (index: number, item: AdviceDrugItem) => {
    const line = buildAdviceDraftDeleteLineFromDrugItem(item);
    if (!line) {
      return;
    }
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      ElMessage.warning('缺少就诊或患者信息，无法删除');
      return;
    }
    const deletedRequestId = String(item.medicationRequestId ?? '').trim();
    await withAdviceMutationLoading(async () => {
      try {
        const res = await saveInpatientAdviceDraftBatchDirect({
          encounterId,
          patientId,
          lines: [line],
        });
        if (res.success === false) {
          ElMessage.error(String(res.message || '').trim() || '删除失败');
          return;
        }
        ElMessage.success('删除成功');
        const nextGroup = editorInitialGroup.value.filter(
          (row) => String(row.medicationRequestId ?? '').trim() !== deletedRequestId,
        );
        if (nextGroup.length === 0) {
          showEditor.value = false;
          editorDirty.value = false;
          editingAdviceResourceType.value = '';
          editorInitialGroup.value = [];
          clearChangeDoseMode();
        } else {
          editorInitialGroup.value = nextGroup.map((row, rowIndex) => ({
            ...row,
            expanded: rowIndex === Math.min(index, nextGroup.length - 1),
          }));
          editorDirty.value = nextGroup.some((row) => Boolean(row.selectedId));
        }
        clearAdviceTableSelection();
        await loadAdviceList();
      } catch (error: unknown) {
        const msg =
          error && typeof error === 'object' && 'message' in error
            ? String((error as { message?: unknown }).message)
            : '删除失败';
        ElMessage.error(msg);
      }
    });
  };

  const handleEditorDirtyChange = (dirty: boolean) => {
    editorDirty.value = dirty;
  };

  /** 双击草稿行进入编辑；申请单行由工作区拦截后走弹窗 */
  const handleRowDblclick = async (row: AdviceRowItem) => {
    if (adviceWriteDisabled.value) return;
    if (row.isEditor) return;
    // 中药方在中医处方 Tab 编辑，开立列表（含病案侧栏）不进西药编辑卡
    if (row.tcmFlag === true) {
      return;
    }
    if (String(row.applyFormNo ?? '').trim()) {
      // 申请单编辑入口在 workspace（弹窗回显），此处不进入药品编辑卡
      return;
    }
    if (!rowLooksDraft(row)) {
      ElMessage.warning('仅草稿/待签发类医嘱允许编辑');
      return;
    }
    if (showEditor.value && editorDirty.value) {
      ElMessage.warning('卡片中有未保存数据，不允许编辑其他行');
      return;
    }
    editingAdviceResourceType.value = (row.resourceType || '').trim();
    clearChangeDoseMode();
    clearEntrustCorrectionMode();
    const members = row.mergedAdviceRows;
    editorOpening.value = true;
    try {
      if (members !== undefined && members.length >= 2) {
        editorInitialGroup.value = await hydrateAdviceDrugItemsForEdit(members);
      } else if (
        row.groupItems &&
        row.groupItems.length > 0 &&
        row.groupItems[0] !== undefined &&
        isAdviceDrugEditorLine(row.groupItems[0])
      ) {
        const editItems = row.groupItems as AdviceDrugItem[];
        editorInitialGroup.value = editItems.map((item, index) => ({
          ...item,
          expanded: index === 0,
          medicationRequestId:
            item.medicationRequestId?.trim() || String(row.requestId ?? '').trim() || undefined,
        }));
      } else {
        editorInitialGroup.value = await hydrateAdviceDrugItemsForEdit([row]);
      }
      showEditor.value = true;
    } catch {
      ElMessage.error('加载医嘱编辑数据失败');
    } finally {
      editorOpening.value = false;
    }
  };

  /** 按申请单号聚组当前列表行（供弹窗编辑回显） */
  function buildServiceApplyEditGroup(row: AdviceRowItem): null | {
    applyFormNo: string;
    lines: AdviceRowItem[];
  } {
    const applyFormNo = String(row.applyFormNo ?? '').trim();
    if (!applyFormNo) return null;
    const lines = flattenAdviceRowsForResourceOps(rows.value)
      .filter((item) => String(item.applyFormNo ?? '').trim() === applyFormNo)
      .sort((left, right) => (left.sortNumber ?? 0) - (right.sortNumber ?? 0));
    return {
      applyFormNo,
      lines: lines.length > 0 ? lines : [row],
    };
  }

  /** Tab 激活或切换患者后：并行拉列表与初始化下拉 */
  async function loadAdviceTabData() {
    const encounterId = props.encounterId?.trim() || '';
    const patientId = props.patientId?.trim() || '';
    if (!encounterId || !patientId) {
      adviceListSourceDtos.value = [];
      rows.value = [];
      medicationRateOptions.value = [];
      medicationRouteOptions.value = [];
      medicationSpeedOptions.value = [];
      feeNatureOptions.value = [];
      return;
    }
    await Promise.all([loadAdviceList(), loadAdviceInit()]);
  }

  /** KeepAlive 内仅激活页签拉数；换患者时由 watch 刷新当前可见 Tab */
  const isTabActive = ref(false);

  watch(
    () => [props.encounterId, props.patientId],
    () => {
      if (!isTabActive.value) return;
      if (showEditor.value) {
        showEditor.value = false;
        editorDirty.value = false;
        editingAdviceResourceType.value = '';
      }
      clearAdviceTableSelection();
      void loadAdviceTabData();
    },
  );

  onMounted(() => {
    attachAdviceEscKeydown();
    // 无 KeepAlive（如病案首页弹层）时 onActivated 不触发，须挂载即拉数
    isTabActive.value = true;
    void loadAdviceTabData();
  });

  onActivated(() => {
    attachAdviceEscKeydown();
    // KeepAlive 首次：onMounted 已拉过且 isTabActive 仍为 true，跳过避免双请求
    if (isTabActive.value) {
      return;
    }
    isTabActive.value = true;
    void loadAdviceTabData();
  });

  onDeactivated(() => {
    isTabActive.value = false;
    detachAdviceEscKeydown();
  });

  onUnmounted(() => {
    detachAdviceEscKeydown();
  });

  /** 对外：父级 KeepAlive 刷新 */
  async function reload() {
    await withAdviceMutationLoading(async () => {
      await loadAdviceTabData();
    });
  }

  return {
    adviceMutationLoading,
    adviceTableRef,
    adviceWorkspaceTableLoading,
    adviceWriteDisabled,
    addDrugGuardWestern,
    bumpOrderSelectExpand,
    bumpOrderSelectFocusTrigger,
    calcDrugLineTotalFee,
    clearAdviceTableSelection,
    defaultContractSelectionRef,
    feeNatureOptions,
    editorDirty,
    editorForm,
    editorInitialGroup,
    editorOpening,
    editorSessionNonce,
    encounterId: computed(() => props.encounterId ?? ''),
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
    handleRowDblclick,
    buildServiceApplyEditGroup,
    handleSaveGroup,
    handleSign,
    handleSpanMethod,
    handleToolbarPlaceholder,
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
    loadAdviceList,
    medicationRateOptions,
    dayTimesCountByRateCode,
    setListTherapyFilter,
    medicationRouteOptions,
    medicationSpeedOptions,
    onAdviceSelectionChange,
    tableSelection,
    orderSelectExpandNonce,
    orderSelectFocusNonce,
    patientId: computed(() => props.patientId ?? ''),
    productColumns,
    queryProductOptions,
    reload,
    showEditor,
    timeSortOrder,
    toggleTimeSortOrder,
    validateWesternRow,
  };
}
