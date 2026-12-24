/**
 * 手术/麻醉工作站：执行列表挂划价（医嘱补费 + 子行展示/冲销）。
 * 复用护士站 IF-IP-PRC-01/04/06；按站别分轨 Charge generate_source
 *（surgery-pricing / anesthesia-pricing），禁止与护士划价串页。
 */
import type { NurseStationModulePatient } from '../../components/nurse-station-module-patient.types';
import type {
  OrderBillingTableRow,
  PricingCatalogCategory,
} from '../../inpatient-billing/services/map-nurse-station-inpatient-billing';
import type { NurseStationOrderExecuteTableRow } from '../services/map-nurse-station-order-execute';

import type { OrderTemplateHeaderItem } from '#/api/basic/order-template';
import type {
  NurseStationPricingCatalogRowDto,
  NurseStationPricingWriteItemDto,
} from '#/api/inpatient/nurse-station/inpatient-nurse-station-inpatient-billing.types';

import type { ComputedRef, Ref } from 'vue';

import { computed, ref } from 'vue';

import dayjs from 'dayjs';
import { ElMessage, ElMessageBox } from 'element-plus';

import {
  httpCancelNurseStationPricing,
  httpConfirmSupplementNurseStationPricing,
  httpListNurseStationPricedOrders,
  httpPageNurseStationPricingCatalog,
} from '#/api/inpatient/nurse-station/inpatient-nurse-station-inpatient-billing.http';
import { useRequest } from '#/hooks/use-request';
import { useAuthStore } from '#/store';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import {
  calcMoneyLineTotal,
  sumMoneyThenSettle,
} from '#/utils/format/money-scale';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import {
  ENCOUNTER_CLINICAL_ORDER_MUTATION_BLOCKED_MESSAGE,
  isEncounterClinicalOrderMutationBlocked,
} from '#/utils/inpatient/encounter-clinical-order-gate';
import { validateChangeOpenedBusinessTime } from '#/utils/inpatient/encounter-order-time-bounds';

import {
  buildPricingCatalogRowKey,
  buildSupplementPricingWriteItem,
  convertPricingQtyBetweenBandKinds,
  listSupplementPricingWriteItemMissingFields,
  mapOrderBillingChildRowToCancelItem,
  mapPricedOrderRowToOrderBillingChildRow,
  normalizePricingCatalogRow,
  PRICING_PRODUCT_TABLE_DEVICE,
  PRICING_PRODUCT_TABLE_SERVICE,
  resolvePricingDefaultBandKind,
  resolvePricingDisplayUnitCode,
  resolvePricingDisplayUnitName,
  resolvePricingDisplayUnitPrice,
} from '../../inpatient-billing/services/map-nurse-station-inpatient-billing';
import {
  applyPricingOrderTemplateToSelectedItems,
  PricingOrderTemplateApplyError,
} from '../../inpatient-billing/services/pricing-order-template-apply.service';

interface SelectedPricingCatalogItem {
  rowKey: string;
  catalog: NurseStationPricingCatalogRowDto;
  category: PricingCatalogCategory;
  quantity: number;
  selectedBandKind: string;
  displayUnitPrice: number;
  displayUnitCode: string;
  displayUnitName: string;
}

const WRITE_BATCH_LIMIT = 50;
const CATALOG_PAGE_SIZE = 30;

export type HandMazuPricingWorkstationKind = 'anesthesia' | 'surgery';

export function useSurgeryOrderExecutePricing(options: {
  enabled: ComputedRef<boolean> | Ref<boolean>;
  patients: ComputedRef<NurseStationModulePatient[]> | Ref<NurseStationModulePatient[]>;
  /** 站别：决定已划价/冲销分轨码与文案；默认手术站 */
  workstationKind?: ComputedRef<HandMazuPricingWorkstationKind> | Ref<HandMazuPricingWorkstationKind>;
}) {
  const authStore = useAuthStore();

  /** 当前站别（空则按手术站） */
  const resolveWorkstationKind = (): HandMazuPricingWorkstationKind => {
    const kind = options.workstationKind?.value;
    if (kind === 'anesthesia') {
      return 'anesthesia';
    }
    return 'surgery';
  };

  /** 本站 Charge 分轨码（列表/冲销同码，BR-IP-PRC-015/037） */
  const resolvePricingChargeSourceEnum = (): 'anesthesia-pricing' | 'surgery-pricing' => {
    if (resolveWorkstationKind() === 'anesthesia') {
      return 'anesthesia-pricing';
    }
    return 'surgery-pricing';
  };

  /** 划价弹窗/成功提示文案 */
  const resolvePricingModeLabel = (): string => {
    if (resolveWorkstationKind() === 'anesthesia') {
      return '麻醉划价';
    }
    return '手术划价';
  };

  /** 父医嘱 requestId → 已划价子行 */
  const pricingChildrenByParentId = ref<Map<string, OrderBillingTableRow[]>>(new Map());
  const pricingChildrenLoading = ref(false);

  const batchDialogVisible = ref(false);
  const pricingOrderTemplateApplying = ref(false);
  const projectKeyword = ref('');
  const projectType = ref<PricingCatalogCategory>('device');
  const positiveQuantityOnly = ref(true);
  const batchPricingTime = ref(dayjs().format('YYYY-MM-DD HH:mm:ss'));
  const selectedPricingMap = ref<Map<string, SelectedPricingCatalogItem>>(new Map());
  const catalogRows = ref<NurseStationPricingCatalogRowDto[]>([]);
  const catalogPageNo = ref(1);
  const catalogTotal = ref(0);
  const saving = ref(false);
  const supplementFeeOrderRow = ref<OrderBillingTableRow | null>(null);
  /** 打开划价弹窗时锚定的患者（按医嘱就诊） */
  const pricingPatient = ref<NurseStationModulePatient | null>(null);

  const catalogRequest = useRequest(httpPageNurseStationPricingCatalog, { manual: true });
  const confirmSupplementPricingRequest = useRequest(httpConfirmSupplementNurseStationPricing, {
    manual: true,
  });
  const cancelPricingRequest = useRequest(httpCancelNurseStationPricing, { manual: true });

  const selectedPricingItems = computed(() => [...selectedPricingMap.value.values()]);
  const selectedQuantityTotal = computed(() =>
    selectedPricingItems.value.reduce((sum, item) => sum + item.quantity, 0),
  );
  const selectedAmountTotal = computed(() =>
    sumMoneyThenSettle(
      selectedPricingItems.value.map((item) =>
        calcMoneyLineTotal(item.displayUnitPrice, item.quantity),
      ),
    ),
  );

  const batchPricingPatientLabel = computed(() =>
    pricingPatient.value
      ? `${pricingPatient.value.bedNo}${pricingPatient.value.name}`
      : '-',
  );

  const canOperatePricingForPatient = (patient: NurseStationModulePatient | null | undefined) => {
    if (!patient) {
      return false;
    }
    return !isEncounterClinicalOrderMutationBlocked(patient.statusEnum);
  };

  /**
   * 已执行的诊疗父项才允许划价（BR-IP-PRC-036）。
   * 药品行不作手麻补费父项（麻醉药品走发退药，不走划价挂靠）。
   */
  function canOpenSurgeryPricing(row: NurseStationOrderExecuteTableRow): boolean {
    if (!options.enabled.value) {
      return false;
    }
    const orderType = String(row.orderType ?? '')
      .trim()
      .toUpperCase();
    // 药嘱不是手麻划价父项
    if (orderType === 'MED_REQUEST') {
      return false;
    }
    const status = String(row.statusDisplay ?? '').trim();
    return status === '已执行';
  }

  function resolvePatientByEncounterId(encounterId: string): NurseStationModulePatient | null {
    const id = preserveApiIdForRequest(encounterId);
    if (!id) {
      return null;
    }
    return options.patients.value.find((p) => preserveApiIdForRequest(p.id) === id) ?? null;
  }

  function resolvePricingChildren(orderId: string): OrderBillingTableRow[] {
    const key = preserveApiIdForRequest(orderId) ?? '';
    if (!key) {
      return [];
    }
    return pricingChildrenByParentId.value.get(key) ?? [];
  }

  function clearPricingChildren() {
    pricingChildrenByParentId.value = new Map();
  }

  /** 按就诊拉取已划价，按父医嘱 requestId 归组 */
  async function refreshSurgeryPricingChildren(encounterIds: string[]) {
    if (!options.enabled.value) {
      clearPricingChildren();
      return;
    }
    const ids = encounterIds.map((id) => preserveApiIdForRequest(id) ?? '').filter(Boolean);
    if (ids.length === 0) {
      clearPricingChildren();
      return;
    }
    pricingChildrenLoading.value = true;
    try {
      // 本站仅看本站划价分轨，不与护士/异域划价串页（BR-IP-PRC-015/037）
      const res = await httpListNurseStationPricedOrders({
        encounterIds: ids,
        pricingChargeSourceEnum: resolvePricingChargeSourceEnum(),
      });
      const next = new Map<string, OrderBillingTableRow[]>();
      for (const group of res.groups ?? []) {
        const fallbackEncounterId = preserveApiIdForRequest(group.encounterId) ?? '';
        for (const priced of group.pricedOrders ?? []) {
          const child = mapPricedOrderRowToOrderBillingChildRow(priced, fallbackEncounterId);
          if (!child?.basedOnId) {
            continue;
          }
          const parentId = preserveApiIdForRequest(child.basedOnId) ?? '';
          if (!parentId) {
            continue;
          }
          const list = next.get(parentId) ?? [];
          list.push(child);
          next.set(parentId, list);
        }
      }
      pricingChildrenByParentId.value = next;
    } finally {
      pricingChildrenLoading.value = false;
    }
  }

  function mapExecuteRowToSupplementParent(
    row: NurseStationOrderExecuteTableRow,
    patient: NurseStationModulePatient,
  ): OrderBillingTableRow {
    const requestId = preserveApiIdForRequest(row.orderId) ?? '';
    const therapy = String(row.therapyTypeCode ?? '')
      .trim()
      .toUpperCase();
    return {
      id: row.id,
      requestId,
      orderType: row.orderType || 'SERVICE_REQUEST',
      encounterId: preserveApiIdForRequest(row.encounterId) ?? '',
      patientId: preserveApiIdForRequest(patient.patientId) ?? '',
      isChild: false,
      category: therapy === 'LONG_TERM' ? 'long' : 'temp',
      categoryText: row.therapyLabel || '',
      content: row.content,
      dosage: row.dosage,
      executionCount: row.statusDisplay || '',
      startStopAt: row.startStopText || '—',
    };
  }

  function clearSelectedPricingItems() {
    selectedPricingMap.value = new Map();
  }

  function closeBatchPricingDialog() {
    batchDialogVisible.value = false;
    supplementFeeOrderRow.value = null;
    pricingPatient.value = null;
    clearSelectedPricingItems();
  }

  /** 打开工作站医嘱划价弹窗（医嘱补费，挂本站父项） */
  function openSurgeryOrderPricing(row: NurseStationOrderExecuteTableRow) {
    if (!options.enabled.value) {
      return;
    }
    if (!canOpenSurgeryPricing(row)) {
      const tip =
        resolveWorkstationKind() === 'anesthesia'
          ? '请先执行麻醉项目后再划价'
          : '请先执行手术后再划价';
      ElMessage.warning(tip);
      return;
    }
    const patient = resolvePatientByEncounterId(row.encounterId);
    if (!patient) {
      ElMessage.warning('未找到对应患者，无法划价');
      return;
    }
    if (!canOperatePricingForPatient(patient)) {
      ElMessage.warning(ENCOUNTER_CLINICAL_ORDER_MUTATION_BLOCKED_MESSAGE);
      return;
    }
    projectKeyword.value = '';
    projectType.value = 'device';
    positiveQuantityOnly.value = true;
    batchPricingTime.value = dayjs().format('YYYY-MM-DD HH:mm:ss');
    clearSelectedPricingItems();
    pricingPatient.value = patient;
    supplementFeeOrderRow.value = mapExecuteRowToSupplementParent(row, patient);
    catalogPageNo.value = 1;
    catalogRows.value = [];
    catalogTotal.value = 0;
    batchDialogVisible.value = true;
  }

  /**
   * 划价目录取药模板键：手术/麻醉站均用登录科室（手术室/麻醉室），
   * 与护士站「患者住院科室」分轨，互不影响。
   */
  function resolvePricingOrganizationUnitId(): string | undefined {
    // 手麻划价：取药模板跟登录科室走，禁止跟患者病区
    const orgRaw = authStore.getSelectedOrganization();
    return preserveApiIdForRequest(orgRaw) ?? undefined;
  }

  function resolveCatalogProductTableNames() {
    return projectType.value === 'device'
      ? [PRICING_PRODUCT_TABLE_DEVICE]
      : [PRICING_PRODUCT_TABLE_SERVICE];
  }

  async function loadPricingCatalog() {
    const patient = pricingPatient.value;
    const encounterId = patient ? preserveApiIdForRequest(patient.id) : undefined;
    const patientId = patient ? preserveApiIdForRequest(patient.patientId) : undefined;
    const organizationUnitId = resolvePricingOrganizationUnitId();
    const res = await catalogRequest.run({
      encounterId,
      patientId,
      organizationUnitId,
      pricingChargeSourceEnum: resolvePricingChargeSourceEnum(),
      keyword: projectKeyword.value.trim() || undefined,
      productTableNames: resolveCatalogProductTableNames(),
      pageNo: catalogPageNo.value,
      pageSize: CATALOG_PAGE_SIZE,
      ...(projectType.value === 'device' && positiveQuantityOnly.value
        ? { positiveQuantityOnly: true }
        : {}),
    });
    const parsed = parsePagedRowsFromApiData<NurseStationPricingCatalogRowDto>(res);
    catalogRows.value = parsed.content.map((row) =>
      normalizePricingCatalogRow(row, projectType.value),
    );
    catalogTotal.value = parsed.totalCount;
  }

  function handleBatchPricingDialogOpened() {
    void loadPricingCatalog();
  }

  function handleCatalogSearch() {
    catalogPageNo.value = 1;
    void loadPricingCatalog();
  }

  function handlePositiveQuantityOnlyChange() {
    catalogPageNo.value = 1;
    void loadPricingCatalog();
  }

  function handleCatalogPageChange(page: number) {
    catalogPageNo.value = page;
    void loadPricingCatalog();
  }

  function handleProjectTypeChange(value: PricingCatalogCategory) {
    projectType.value = value;
    catalogPageNo.value = 1;
    void loadPricingCatalog();
  }

  function handleCatalogRowClick(row: NurseStationPricingCatalogRowDto) {
    const category = projectType.value;
    const catalog = normalizePricingCatalogRow(row, category);
    const rowKey = buildPricingCatalogRowKey(catalog, category);
    const nextMap = new Map(selectedPricingMap.value);
    const existingItem = nextMap.get(rowKey);
    if (existingItem) {
      nextMap.set(rowKey, {
        ...existingItem,
        quantity: existingItem.quantity + 1,
      });
      selectedPricingMap.value = nextMap;
      return;
    }
    const selectedBandKind = resolvePricingDefaultBandKind(catalog, category);
    nextMap.set(rowKey, {
      rowKey,
      catalog,
      category,
      quantity: 1,
      selectedBandKind,
      displayUnitPrice: resolvePricingDisplayUnitPrice(catalog, selectedBandKind),
      displayUnitCode: resolvePricingDisplayUnitCode(catalog, selectedBandKind),
      displayUnitName: resolvePricingDisplayUnitName(catalog, selectedBandKind),
    });
    selectedPricingMap.value = nextMap;
  }

  function handleSelectedBandKindChange(rowKey: string, bandKind: string) {
    const target = selectedPricingMap.value.get(rowKey);
    if (!target) {
      return;
    }
    const nextKind = String(bandKind ?? '')
      .trim()
      .toUpperCase();
    if (!nextKind || nextKind === target.selectedBandKind) {
      return;
    }
    const nextQty = convertPricingQtyBetweenBandKinds(
      target.quantity,
      target.selectedBandKind,
      nextKind,
      target.catalog,
    );
    const nextMap = new Map(selectedPricingMap.value);
    nextMap.set(rowKey, {
      ...target,
      quantity: nextQty,
      selectedBandKind: nextKind,
      displayUnitPrice: resolvePricingDisplayUnitPrice(target.catalog, nextKind),
      displayUnitCode: resolvePricingDisplayUnitCode(target.catalog, nextKind),
      displayUnitName: resolvePricingDisplayUnitName(target.catalog, nextKind),
    });
    selectedPricingMap.value = nextMap;
  }

  function handleQuantityChange(rowKey: string, value: null | number | undefined) {
    const target = selectedPricingMap.value.get(rowKey);
    if (!target) {
      return;
    }
    const nextQty = !value || value < 1 ? 1 : value;
    const nextMap = new Map(selectedPricingMap.value);
    nextMap.set(rowKey, {
      ...target,
      quantity: nextQty,
    });
    selectedPricingMap.value = nextMap;
  }

  function removeSelectedPricingItem(rowKey: string) {
    const nextMap = new Map(selectedPricingMap.value);
    nextMap.delete(rowKey);
    selectedPricingMap.value = nextMap;
  }

  function validatePricingSubmit() {
    if (selectedPricingItems.value.length === 0) {
      ElMessage.warning('请先选择至少一个耗材或诊疗项目');
      return false;
    }
    if (selectedPricingItems.value.length > WRITE_BATCH_LIMIT) {
      ElMessage.warning(`单次划价最多 ${WRITE_BATCH_LIMIT} 行，请减少已选项目`);
      return false;
    }
    for (const row of selectedPricingItems.value) {
      if (row.quantity < 1) {
        ElMessage.warning(`项目「${row.catalog.name ?? '—'}」数量必须大于 0`);
        return false;
      }
      const unitPrice = Number(row.displayUnitPrice ?? 0);
      if (unitPrice <= 0) {
        ElMessage.warning(`项目「${row.catalog.name ?? '—'}」单价无效，请检查价格维护`);
        return false;
      }
    }
    return true;
  }

  function formatPricingMissingFieldsMessage(itemName: string, missingFields: string[]): string {
    const name = itemName?.trim() || '—';
    if (missingFields.includes('发放库房')) {
      return `项目「${name}」未配置发放库房，请联系管理员配置`;
    }
    return `项目「${name}」缺少：${missingFields.join('、')}，请补全后重试`;
  }

  function validatePricingNewTime(raw: string): null | string {
    const pricingTime = String(raw ?? '').trim();
    if (!pricingTime) {
      ElMessage.warning('请选择有效的划价时间');
      return null;
    }
    const patient = pricingPatient.value;
    if (patient) {
      const boundErr = validateChangeOpenedBusinessTime(pricingTime, {
        admissionTime: patient.admissionAt,
        dischargeTime: patient.dischargeAt,
      });
      if (boundErr) {
        ElMessage.warning(boundErr.replace(/开嘱时间/g, '划价时间'));
        return null;
      }
    }
    return pricingTime;
  }

  async function submitSurgerySupplementPricing() {
    const patient = pricingPatient.value;
    const parentOrder = supplementFeeOrderRow.value;
    if (!patient || !parentOrder) {
      ElMessage.warning('划价上下文丢失，请关闭后重试');
      return;
    }
    if (!canOperatePricingForPatient(patient)) {
      ElMessage.warning(ENCOUNTER_CLINICAL_ORDER_MUTATION_BLOCKED_MESSAGE);
      return;
    }
    if (!validatePricingSubmit()) {
      return;
    }
    const pricingTime = validatePricingNewTime(batchPricingTime.value);
    if (!pricingTime) {
      return;
    }
    const encounterId = preserveApiIdForRequest(patient.id);
    const patientId = preserveApiIdForRequest(patient.patientId);
    const accountId = preserveApiIdForRequest(patient.accountId);
    const items: NurseStationPricingWriteItemDto[] = [];
    for (const row of selectedPricingItems.value) {
      const supplementOptions = {
        encounterId: encounterId ?? '',
        patientId: patientId ?? '',
        accountId: accountId ?? '',
        catalogRow: row.catalog,
        quantity: row.quantity,
        categoryHint: row.category,
        selectedBandKind: row.selectedBandKind,
        displayUnitPrice: row.displayUnitPrice,
        parentRequestAnchor: {
          orderType: parentOrder.orderType,
          requestId: parentOrder.requestId,
        },
      };
      const missingFields = listSupplementPricingWriteItemMissingFields(supplementOptions);
      if (missingFields.length > 0) {
        ElMessage.warning(
          formatPricingMissingFieldsMessage(row.catalog.name ?? '—', missingFields),
        );
        return;
      }
      const writeItem = buildSupplementPricingWriteItem(supplementOptions);
      if (!writeItem) {
        return;
      }
      items.push(writeItem);
    }

    saving.value = true;
    try {
      const res = await confirmSupplementPricingRequest.run({ items, pricingTime });
      const count = res.processedCount ?? items.length;
      ElMessage.success(`${resolvePricingModeLabel()}成功：${count} 个项目`);
      closeBatchPricingDialog();
      const encounterIds = options.patients.value
        .map((p) => preserveApiIdForRequest(p.id) ?? '')
        .filter(Boolean);
      await refreshSurgeryPricingChildren(encounterIds);
    } finally {
      saving.value = false;
    }
  }

  async function handleCancelSurgeryPricingChild(childRow: OrderBillingTableRow) {
    const patient = resolvePatientByEncounterId(childRow.encounterId);
    if (!canOperatePricingForPatient(patient)) {
      ElMessage.warning(
        patient
          ? ENCOUNTER_CLINICAL_ORDER_MUTATION_BLOCKED_MESSAGE
          : '未找到对应患者，无法冲销',
      );
      return;
    }
    const item = mapOrderBillingChildRowToCancelItem(childRow);
    if (!item) {
      ElMessage.warning('当前划价行不可冲销（须待结算）');
      return;
    }
    const parentKeepHint =
      resolveWorkstationKind() === 'anesthesia' ? '麻醉医嘱不变' : '手术医嘱不变';
    try {
      await ElMessageBox.confirm(
        `确认冲销「${childRow.content}」？冲销后费用与耗材发放将整行对冲留痕，${parentKeepHint}。`,
        '冲销',
        {
          type: 'warning',
          confirmButtonText: '确定',
          cancelButtonText: '取消',
        },
      );
    } catch {
      return;
    }
    // 冲销同码分轨：仅冲本站划价，避免误冲护士/异域划价
    const res = await cancelPricingRequest.run({
      items: [item],
      pricingChargeSourceEnum: resolvePricingChargeSourceEnum(),
    });
    const count = res.processedCount ?? 1;
    ElMessage.success(`已成功冲销 ${count} 条划价记录`);
    const encounterIds = options.patients.value
      .map((p) => preserveApiIdForRequest(p.id) ?? '')
      .filter(Boolean);
    await refreshSurgeryPricingChildren(encounterIds);
  }

  async function handlePricingOrderTemplateSelect(header: OrderTemplateHeaderItem) {
    const patient = pricingPatient.value;
    if (!canOperatePricingForPatient(patient)) {
      ElMessage.warning(
        patient
          ? ENCOUNTER_CLINICAL_ORDER_MUTATION_BLOCKED_MESSAGE
          : '未找到对应患者，无法套用组套',
      );
      return;
    }
    if (pricingOrderTemplateApplying.value) {
      return;
    }
    const orderTemplateId = preserveApiIdForRequest(header.orderTemplateId);
    if (!orderTemplateId) {
      ElMessage.warning('组套无效，无法套用');
      return;
    }
    pricingOrderTemplateApplying.value = true;
    try {
      const result = await applyPricingOrderTemplateToSelectedItems({
        orderTemplateId,
        organizationUnitId: resolvePricingOrganizationUnitId(),
        encounterId: preserveApiIdForRequest(patient?.id) ?? undefined,
        pricingChargeSourceEnum: resolvePricingChargeSourceEnum(),
        existingSelected: selectedPricingItems.value,
        positiveQuantityOnly: positiveQuantityOnly.value,
      });
      selectedPricingMap.value = new Map(
        result.items.map((item) => [
          item.rowKey,
          {
            rowKey: item.rowKey,
            catalog: item.catalog,
            category: item.category,
            quantity: item.quantity,
            selectedBandKind: item.selectedBandKind,
            displayUnitPrice: item.displayUnitPrice,
            displayUnitCode: item.displayUnitCode,
            displayUnitName: item.displayUnitName,
          },
        ]),
      );
      if (result.missingProductNames.length > 0) {
        const previewNames = result.missingProductNames.slice(0, 3).join('、');
        const more =
          result.missingProductNames.length > 3
            ? `等 ${result.missingProductNames.length} 项`
            : '';
        ElMessage.warning(
          `已套用组套「${result.templateName}」（${result.appliedLineCount} 项）；未找到：${previewNames}${more}`,
        );
      } else {
        ElMessage.success(`已套用组套「${result.templateName}」（${result.appliedLineCount} 项）`);
      }
    } catch (error) {
      if (error instanceof PricingOrderTemplateApplyError) {
        ElMessage.error(error.message);
        return;
      }
      ElMessage.error('组套套用失败，请稍后重试');
    } finally {
      pricingOrderTemplateApplying.value = false;
    }
  }

  const pricingModeLabel = computed(() => resolvePricingModeLabel());

  return {
    CATALOG_PAGE_SIZE,
    batchDialogVisible,
    batchPricingPatientLabel,
    batchPricingTime,
    canOpenSurgeryPricing,
    catalogLoading: catalogRequest.loading,
    catalogPageNo,
    catalogRows,
    catalogTotal,
    closeBatchPricingDialog,
    handleBatchPricingDialogOpened,
    handleCancelSurgeryPricingChild,
    handleCatalogPageChange,
    handleCatalogRowClick,
    handleCatalogSearch,
    handlePositiveQuantityOnlyChange,
    handlePricingOrderTemplateSelect,
    handleProjectTypeChange,
    handleQuantityChange,
    handleSelectedBandKindChange,
    openSurgeryOrderPricing,
    positiveQuantityOnly,
    pricingChildrenLoading,
    pricingModeLabel,
    pricingOrderTemplateApplying,
    projectKeyword,
    projectType,
    refreshSurgeryPricingChildren,
    clearPricingChildren,
    removeSelectedPricingItem,
    clearSelectedPricingItems,
    resolvePricingChildren,
    saving,
    selectedAmountTotal,
    selectedPricingItems,
    selectedQuantityTotal,
    submitSurgerySupplementPricing,
    supplementFeeOrderRow,
  };
}
