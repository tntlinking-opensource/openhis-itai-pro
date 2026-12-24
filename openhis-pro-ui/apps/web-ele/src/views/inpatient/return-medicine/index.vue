<script setup lang="ts">
import type {
  InpatientReturnMedicineDetailRow,
  InpatientReturnMedicineQueuePatient,
} from './components/types';

import type { InpatientReturnMedicineDetailRowDto } from '#/api/inpatient-pharmacy-return-medicine/inpatient-pharmacy-return-medicine.types';

import { computed, nextTick, onMounted, ref, watch } from 'vue';

import { useDebounceFn } from '@vueuse/core';
import dayjs from 'dayjs';
import { ElMessage, ElMessageBox } from 'element-plus';

import {
  httpConfirmInpatientMedicineReturn,
  httpRejectInpatientMedicineReturn,
  httpGetInpatientReturnMedicineDetail,
  httpLoadInpatientReturnMedicineInit,
  httpPageInpatientReturnPatientQueue,
} from '#/api/inpatient-pharmacy-return-medicine/inpatient-pharmacy-return-medicine.http';
import StationTriPaneLayout from '#/components/layouts/station-tri-pane-layout.vue';
import { MSFX_HIS_SCENE } from '#/msfx/constants';
import { parseListItemsFromApiData } from '#/utils/api/unwrap-list-response';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { getDateRangeQuick } from '#/utils/format/date-range-quick';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import {
  readInpatientReturnAutoPrintPreference,
  writeInpatientReturnAutoPrintPreference,
} from '#/utils/medication/auto-print-inpatient-preference';
import { resolvePrintHospitalName } from '#/utils/print/resolve-print-hospital-name';
import { PRINT_SCENARIO, print } from '#/utils/print/runtime';

import InpatientReturnMedicineDetailCenter from './components/inpatient-return-medicine-detail-center.vue';
import InpatientReturnMedicineQueuePanel from './components/inpatient-return-medicine-queue-panel.vue';
import {
  groupInpatientReturnRowsByApplyDay,
  mapApiOptionItems,
  mapInpatientReturnDetailRowToUi,
  mapInpatientReturnPatientRowToQueuePatient,
} from './services/map-api-to-return-ui';

defineOptions({
  name: 'PharmacyReturnMedicineInpatient',
});

const keyword = ref('');
const queueScope = ref<'completed' | 'pending'>('pending');
const selectedPatientId = ref<null | string>(null);
const selectedWardId = ref<string | undefined>(undefined);

/** 左侧患者队列：默认近 15 天申请退药时段，避免全量在院患者列出 */
const defaultQueueDateRange = (): [string, string] =>
  getDateRangeQuick({ strategy: 'rolling-days', spanDays: 15 });
const queueDateRange = ref<[string, string] | null>(defaultQueueDateRange());

/**
 * 右侧明细申请日筛选；默认 null=在院期间全部。
 * 与左侧队列日期独立；仅收窄当前患者展示与打印。
 */
const detailDateRange = ref<[string, string] | null>(null);

const detailCenterRef = ref<InstanceType<typeof InpatientReturnMedicineDetailCenter> | null>(null);

const queuePatients = ref<InpatientReturnMedicineQueuePatient[]>([]);
const wardOptions = ref<{ label: string; value: string }[]>([]);

const refundQueueStatus = computed(() =>
  queueScope.value === 'pending' ? 'PENDING_REFUND' : 'REFUNDED',
);
const queueTab = computed(() => (queueScope.value === 'pending' ? 'PENDING' : 'COMPLETED'));

const detailRows = ref<InpatientReturnMedicineDetailRow[]>([]);

const queueLoading = ref(false);
const detailLoading = ref(false);
const initLoading = ref(false);
const submitLoading = ref(false);
const printLoading = ref(false);
/** 确认退药成功后是否自动打印本次退药单（按登录用户缓存在本机）。 */
const autoPrintEnabled = ref(readInpatientReturnAutoPrintPreference());

const selectedPatient = computed(() => {
  const id = selectedPatientId.value;
  if (!id) return null;
  return queuePatients.value.find((p) => p.id === id) ?? null;
});

/** 进入页时拉初始化元数据 */
async function loadPageInit() {
  initLoading.value = true;
  try {
    const res = await httpLoadInpatientReturnMedicineInit({ pageNo: 1, pageSize: 10 });
    wardOptions.value = mapApiOptionItems(res.wardOptions);
  } catch {
    wardOptions.value = [];
  } finally {
    initLoading.value = false;
  }
}

/** 按 Tab、病区、关键字与申请退药时段拉取退药患者队列 */
async function reloadQueue() {
  queueLoading.value = true;
  try {
    const range = queueDateRange.value;
    if (!range?.[0] || !range?.[1]) {
      queuePatients.value = [];
      return;
    }
    const [startDay, endDay] = range;
    const res = await httpPageInpatientReturnPatientQueue({
      wardId: preserveApiIdForRequest(selectedWardId.value) ?? undefined,
      queueTab: queueTab.value,
      keyword: keyword.value.trim() || undefined,
      startDate: `${startDay} 00:00:00`,
      endDate: `${endDay} 23:59:59`,
      pageNo: 1,
      pageSize: 50,
    });
    const { content: rows } = parsePagedRowsFromApiData(res);
    const next = rows.map((r) => mapInpatientReturnPatientRowToQueuePatient(r));
    queuePatients.value = next;
    // 队列刷新后：当前人仍在列表则同步重拉右侧明细（避免只刷左侧、明细卡旧）
    const enc = selectedPatientId.value;
    if (enc && next.some((p) => p.id === enc)) {
      await reloadDetail();
    }
  } catch {
    queuePatients.value = [];
  } finally {
    queueLoading.value = false;
  }
}

const debouncedReloadQueue = useDebounceFn(() => {
  void reloadQueue();
}, 400);

/**
 * 查询当前就诊药品退药明细。
 * 后端按申请日+药品 id+批号+单价汇总；前端再按申请日分块展示。
 */
async function reloadDetail() {
  const enc = selectedPatientId.value;
  if (!enc) {
    detailRows.value = [];
    return;
  }
  detailLoading.value = true;
  try {
    const res = await httpGetInpatientReturnMedicineDetail({
      encounterId: preserveApiIdForRequest(enc) ?? enc,
      refundStatus: refundQueueStatus.value,
    });
    const items = parseListItemsFromApiData<InpatientReturnMedicineDetailRowDto>(res);
    detailRows.value = items.map((row) => mapInpatientReturnDetailRowToUi(row));
  } catch {
    detailRows.value = [];
    ElMessage.warning('退药明细加载失败，请刷新后重试');
  } finally {
    detailLoading.value = false;
  }
}

watch(queuePatients, (list) => {
  const sid = selectedPatientId.value;
  if (!sid) return;
  if (!list.some((p) => p.id === sid)) {
    selectedPatientId.value = null;
  }
});

watch([selectedPatientId, queueScope], () => {
  // 换患者/Tab 时右侧明细日筛选回到「在院期间」
  detailDateRange.value = null;
  void reloadDetail();
});

watch([queueScope, selectedWardId], () => {
  void reloadQueue();
});

watch(keyword, () => {
  debouncedReloadQueue();
});

/** 左侧申请退药时段变更：重新拉患者队列 */
function handleQueueDateRangeChange(_range: [string, string] | null) {
  void reloadQueue();
}

/** 自动打印开关变更：写入本机缓存，并提示开/关后的退药行为 */
watch(autoPrintEnabled, (enabled) => {
  writeInpatientReturnAutoPrintPreference(enabled);
  if (enabled) {
    ElMessage.success('已开启退药后自动打印退药单：确认退药成功后将自动打印本次退药单');
    return;
  }
  ElMessage.info('已关闭退药后自动打印退药单：退药成功后需手工打印');
});

watch(queueScope, () => {
  selectedPatientId.value = null;
  detailRows.value = [];
});

/** 选中左侧患者卡片；再点同一人仍强制重拉明细（selectedPatientId 不变时 watch 不触发） */
async function handleQueueCardSelect(patient: { id: string }) {
  const id = patient.id;
  if (selectedPatientId.value === id) {
    await reloadDetail();
    return;
  }
  selectedPatientId.value = id;
}

/**
 * 勾选汇总行 → 展开组内全部 dispenseIds 提交确认退药。
 * 输入框与明细上的码一致时不提交 traceNo，避免把合并码覆盖到每一行。
 * 禁止只提交代表行 dispenseId，否则同组其余待退行不会入账。
 */
function buildSubmitItems() {
  const selected = detailCenterRef.value?.getSelectedDetailRows() ?? [];
  const items: { dispenseId: string; traceNo?: string }[] = [];
  const seen = new Set<string>();
  const traceMap = detailCenterRef.value?.getReturnTraceByDispenseId() ?? {};
  for (const row of selected) {
    const ids = row.dispenseIds?.length ? row.dispenseIds : [row.dispenseId];
    const rowKey = preserveApiIdForRequest(row.dispenseId) ?? row.dispenseId;
    const edited = String(traceMap[rowKey] ?? '').trim();
    const shown = String(row.traceNo ?? '').trim();
    // 输入框没改：不提交码，组内每一行沿用自己发药时的码。改过才覆盖整组。
    let submitTrace: string | undefined;
    if (edited && edited !== '—' && edited !== shown) {
      submitTrace = edited;
    }
    for (const rawId of ids) {
      const id = preserveApiIdForRequest(rawId) ?? rawId;
      if (!id || seen.has(id)) {
        continue;
      }
      seen.add(id);
      items.push({
        dispenseId: id,
        traceNo: submitTrace,
      });
    }
  }
  return items;
}

/**
 * 右侧明细申请日筛选文案（打印表头）；空区间表示在院期间未筛。
 */
function resolveApplyRangeTextForPrint(): string {
  const range = detailDateRange.value;
  if (!range?.[0] || !range?.[1]) {
    return '';
  }
  const startDay = String(range[0]).trim();
  const endDay = String(range[1]).trim();
  if (!startDay || !endDay) {
    return '';
  }
  if (startDay === endDay) {
    return startDay;
  }
  return `${startDay} 至 ${endDay}`;
}

/**
 * 打印当前患者一张退药单（明细与右侧申请日筛选同源；列与页面明细对齐）。
 * @param rows 待打明细
 * @param options.background 自动打印时失败不打断退药成功
 * @param options.refunded 确认退药后打单，状态展示为已退药
 */
async function printReturnSlip(
  rows: InpatientReturnMedicineDetailRow[],
  options?: { background?: boolean; refunded?: boolean },
): Promise<boolean> {
  const patient = selectedPatient.value;
  if (!patient) {
    if (!options?.background) {
      ElMessage.warning('请先选择退药患者');
    }
    return false;
  }
  if (rows.length === 0) {
    if (!options?.background) {
      ElMessage.warning(
        refundQueueStatus.value === 'PENDING_REFUND' ? '请先勾选要打印的退药明细' : '暂无已退药明细',
      );
    }
    return false;
  }
  const gender = patient.genderEnumText.trim();
  const age = patient.ageLabel.trim();
  const genderAgeText = [gender, age].filter((part) => part && part !== '—').join(' / ');
  const statusText = options?.refunded ? '已退药' : patient.refundEnumText;
  const applyRangeText = resolveApplyRangeTextForPrint();
  // 按申请日排序后扁平打印；申请日走列字段，不插分隔假行
  const dayBlocks = groupInpatientReturnRowsByApplyDay(rows).map((block) => ({
    dayKey: block.dayKey,
    dayTitle: block.dayKey === 'empty' ? '申请退药 日期未知' : `申请退药 ${block.title}`,
    drugRows: block.rows.map((row) => ({
      seqText: '',
      itemBusNo: row.itemBusNo === '—' ? '' : row.itemBusNo,
      drugName: row.itemName,
      lotNumber: row.lotNumber === '—' ? '' : row.lotNumber,
      quantityText: row.quantity,
      unitText: row.unitText === '—' ? '' : row.unitText,
      unitPriceText: row.unitPriceText === '—' ? '' : row.unitPriceText,
      totalPriceText: row.totalPriceText === '—' ? '' : row.totalPriceText,
      doctorName: row.doctorName === '—' ? '' : row.doctorName,
      applicantName: row.applicantName === '—' ? '' : row.applicantName,
      applyDayText: row.applyDayKey && row.applyDayKey !== 'empty' ? row.applyDayKey : '',
      statusText: options?.refunded ? '已退药' : row.refundEnumText,
    })),
  }));
  const result = await print({
    scenarioCode: PRINT_SCENARIO.ipReturnMedicinePrint,
    jobName: applyRangeText
      ? `住院退药单-${patient.patientName}-${applyRangeText}`
      : `住院退药单-${patient.patientName}`,
    background: options?.background === true,
    source: {
      hospitalName: resolvePrintHospitalName(),
      documentTitle: '住院退药单',
      patientName: patient.patientName,
      genderAgeText,
      hospitalizationNo: patient.hospitalizationNo,
      wardName: patient.wardName,
      bedName: patient.bedName,
      feeNatureText: patient.feeNatureLabel?.trim() || '自费',
      statusText,
      printedAtText: dayjs().format('YYYY-MM-DD HH:mm'),
      applyRangeText,
      dayBlocks,
    },
    bizRef: {
      encounterId: patient.id,
      hospitalizationNo: patient.hospitalizationNo,
      refundStatus: options?.refunded ? 'REFUNDED' : refundQueueStatus.value,
      applyRangeText: applyRangeText || undefined,
    },
  });
  return result.ok;
}

/**
 * 当前患者一张退药单：
 * 待退药打勾选行（勾选仅来自右侧可见日块）；已退药打右侧筛选后的可见列表。
 */
async function handlePrintReturn() {
  const rows =
    refundQueueStatus.value === 'PENDING_REFUND'
      ? (detailCenterRef.value?.getSelectedDetailRows() ?? [])
      : (detailCenterRef.value?.getVisibleDetailRows() ?? detailRows.value);
  printLoading.value = true;
  try {
    const ok = await printReturnSlip(rows);
    if (ok) {
      ElMessage.success(
        detailDateRange.value ? '已按所选申请日发送退药单打印' : '退药单已发送打印',
      );
    }
  } finally {
    printLoading.value = false;
  }
}

/**
 * 确认退药成功后按开关自动打印。
 * 默认只打「申请退药日=当日」的本次确认行，禁止默认打在院期间全部。
 * 打印失败只软提示，不回滚已成功退药。
 */
async function tryAutoPrintReturn(rows: InpatientReturnMedicineDetailRow[]): Promise<void> {
  if (!autoPrintEnabled.value) {
    return;
  }
  if (rows.length === 0) {
    ElMessage.warning('退药成功，但未找到可自动打印的退药明细');
    return;
  }
  const today = dayjs().format('YYYY-MM-DD');
  const todayRows = rows.filter((row) => row.applyDayKey === today);
  if (todayRows.length === 0) {
    ElMessage.info('退药成功；本次确认无当日申请退药明细，已跳过自动打印（可手工按日筛选后打印）');
    return;
  }
  // 自动打印强制当日范围文案，避免表头落成「在院期间」
  const prevRange = detailDateRange.value;
  detailDateRange.value = [today, today];
  try {
    const ok = await printReturnSlip(todayRows, { background: true, refunded: true });
    if (ok) {
      ElMessage.success(`已自动打印当日（${today}）退药单`);
      return;
    }
    ElMessage.warning('退药成功，但退药单未自动打印，请稍后手工打印');
  } catch {
    ElMessage.warning('退药成功，但退药单未自动打印，请稍后手工打印');
  } finally {
    detailDateRange.value = prevRange;
  }
}

/** 确认退药（reason 选填） */
async function handleConfirmReturn() {
  const items = buildSubmitItems();
  if (items.length === 0) {
    ElMessage.warning('请先勾选待退药明细');
    return;
  }
  try {
    await ElMessageBox.confirm('确认对所选药品执行退药并回补库存？', '确认退药', {
      type: 'warning',
    });
  } catch {
    return;
  }
  const rowsToPrint = [...(detailCenterRef.value?.getSelectedDetailRows() ?? [])];
  submitLoading.value = true;
  try {
    const res = await httpConfirmInpatientMedicineReturn({
      items,
    });
    const message = res.message?.trim() || '退药成功';
    if (message.includes('EX-OPP-207')) {
      ElMessage.warning(message);
    } else {
      ElMessage.success(message);
    }
    await tryAutoPrintReturn(rowsToPrint);
    await reloadDetail();
    await reloadQueue();
    await nextTick(() => {
      detailCenterRef.value?.clearDetailSelection();
    });
  } catch {
    /* 拦截器提示 */
  } finally {
    submitLoading.value = false;
  }
}

/**
 * 驳回所选待退药。原因必填。驳回后不退库存，护士站退药列表回显已驳回。
 */
async function handleRejectReturn() {
  const items = buildSubmitItems();
  if (items.length === 0) {
    ElMessage.warning('请先勾选待退药明细');
    return;
  }
  let rejectReasonText = '';
  try {
    const result = await ElMessageBox.prompt('请填写驳回原因', '驳回退药', {
      confirmButtonText: '驳回',
      cancelButtonText: '取消',
      inputType: 'textarea',
      inputValidator: (value) => {
        if (value == null || value.trim() === '') {
          return '请填写驳回原因';
        }
        return true;
      },
    });
    rejectReasonText = result.value.trim();
  } catch {
    return;
  }
  submitLoading.value = true;
  try {
    const res = await httpRejectInpatientMedicineReturn({
      items,
      rejectReasonText,
    });
    ElMessage.success(res.message?.trim() || '已驳回退药');
    await reloadDetail();
    await reloadQueue();
    await nextTick(() => {
      detailCenterRef.value?.clearDetailSelection();
    });
  } catch {
    /* 拦截器提示 */
  } finally {
    submitLoading.value = false;
  }
}

onMounted(async () => {
  await loadPageInit();
  await reloadQueue();
});
</script>

<template>
  <div
    v-loading="initLoading"
    class="pharmacy-return-medicine-inpatient-root flex h-[calc(100vh-120px)] min-h-[480px] w-full min-w-0 flex-col overflow-hidden"
  >
    <StationTriPaneLayout
      :show-right="false"
      :show-footer="false"
      class="pharmacy-return-medicine-inpatient min-h-0 min-w-0 flex-1"
      left-track="minmax(228px, 260px)"
      left-track-lg="minmax(228px, 260px)"
      center-track="minmax(0, 1fr)"
    >
      <template #left>
        <div class="flex h-full min-h-0 flex-col">
          <div class="min-h-0 flex-1 overflow-hidden">
            <InpatientReturnMedicineQueuePanel
              v-model:keyword="keyword"
              v-model:queue-date-range="queueDateRange"
              v-model:queue-scope="queueScope"
              v-model:selected-ward-id="selectedWardId"
              :filtered-patients="queuePatients"
              :loading-queue="queueLoading"
              :selected-patient-id="selectedPatientId"
              :ward-options="wardOptions"
              @queue-date-range-change="handleQueueDateRangeChange"
              @refresh="reloadQueue"
              @select-patient="handleQueueCardSelect"
            />
          </div>
        </div>
      </template>

      <template #center>
        <InpatientReturnMedicineDetailCenter
          ref="detailCenterRef"
          v-model:auto-print-enabled="autoPrintEnabled"
          v-model:detail-date-range="detailDateRange"
          :action-disabled="submitLoading"
          :detail-loading="detailLoading"
          :detail-rows="detailRows"
          :print-loading="printLoading"
          :refund-queue-status="refundQueueStatus"
          :selected-patient="selectedPatient"
          :msfx-his-scene="MSFX_HIS_SCENE.IP_RETURN"
          @confirm-return="handleConfirmReturn"
          @reject-return="handleRejectReturn"
          @print-return="handlePrintReturn"
        />
      </template>
    </StationTriPaneLayout>
  </div>
</template>
