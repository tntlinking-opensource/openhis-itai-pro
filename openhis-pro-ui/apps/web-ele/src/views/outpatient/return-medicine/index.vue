<script setup lang="ts">
import type { ReturnMedicineDetailRow, ReturnMedicineQueuePatient } from './components/types';

import type {
  ReturnMedicineDetailRowDto,
  ReturnPatientRowDto,
} from '#/api/outpatient-pharmacy-return-medicine/outpatient-pharmacy-return-medicine.types';
import type { ChargeType } from '#/chs/constants/insurance-contract';

import { computed, nextTick, onMounted, ref, watch } from 'vue';

import { useDebounceFn } from '@vueuse/core';
import dayjs from 'dayjs';
import { ElMessage, ElMessageBox, ElOption, ElSelect } from 'element-plus';

import { getChargeTypeListApi } from '#/api/core/common';
import {
  httpConfirmMedicineReturn,
  httpGetReturnMedicineDetail,
  httpLoadReturnMedicineInit,
  httpPageReturnPatientQueue,
} from '#/api/outpatient-pharmacy-return-medicine/outpatient-pharmacy-return-medicine.http';
import { MED_MEDICATION_REQUEST_TABLE } from '#/api/outpatient-pharmacy-return-medicine/outpatient-pharmacy-return-medicine.types';
import {
  filterInsuranceChargeTypes,
  resolveDefaultInsuranceBusNo,
} from '#/chs/constants/insurance-contract';
import StationTriPaneLayout from '#/components/layouts/station-tri-pane-layout.vue';
import { parseListItemsFromApiData } from '#/utils/api/unwrap-list-response';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import {
  getDateRangeQuick,
  getLocalDayRangeDateTimeStrings,
} from '#/utils/format/date-range-quick';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { MSFX_HIS_SCENE } from '#/msfx/constants';
import {
  readOutpatientReturnAutoPrintPreference,
  writeOutpatientReturnAutoPrintPreference,
} from '#/utils/medication/auto-print-outpatient-return-preference';
import { resolvePrintHospitalName } from '#/utils/print/resolve-print-hospital-name';
import { PRINT_SCENARIO, print } from '#/utils/print/runtime';

import ReturnMedicineDetailCenter from './components/return-medicine-detail-center.vue';
import ReturnMedicineQueuePanel from './components/return-medicine-queue-panel.vue';
import {
  filterQueuePatientsByRefundTab,
  mapReturnDetailRowToUi,
  mapReturnPatientRowToQueuePatient,
} from './services/map-api-to-return-ui';

defineOptions({
  name: 'PharmacyReturnMedicineOutpatient',
});

const keyword = ref('');
/** 退药队列默认近一周（筛拟退 ChargeItem.occurrence_time） */
const QUEUE_DEFAULT_SPAN_DAYS = 7;
const queueDateRange = ref<[string, string] | null>(
  getDateRangeQuick({ strategy: 'rolling-days', spanDays: QUEUE_DEFAULT_SPAN_DAYS }),
);
/** 与门诊发药一致：pending=待退药 / completed=已退药 */
const queueScope = ref<'completed' | 'pending'>('pending');
const selectedPatientId = ref<null | string>(null);

const detailCenterRef = ref<InstanceType<typeof ReturnMedicineDetailCenter> | null>(null);

const queuePatientsAll = ref<ReturnMedicineQueuePatient[]>([]);

/** 队列 Tab → 后端 refundStatus / 明细过滤 */
const refundQueueStatus = computed(() =>
  queueScope.value === 'pending' ? 'PENDING_REFUND' : 'REFUNDED',
);
const detailRows = ref<ReturnMedicineDetailRow[]>([]);

const queueLoading = ref(false);
const detailLoading = ref(false);
const initLoading = ref(false);
const submitLoading = ref(false);
const printLoading = ref(false);
/** 确认退药成功后是否自动打印本次退药单（按登录用户缓存在本机；院点默认开）。 */
const autoPrintEnabled = ref(readOutpatientReturnAutoPrintPreference());
const insuranceContractBusNo = ref<string>();
const insuranceChargeTypeOptions = ref<ChargeType[]>([]);

/** 后端队列含待退/已退混合，按 Tab 过滤展示 */
const filteredQueuePatients = computed(() =>
  filterQueuePatientsByRefundTab(queuePatientsAll.value, refundQueueStatus.value),
);

/** 日期区间变更：清空时回退近一周产生退窗 */
function handleQueueDateRangeChange(range: [string, string] | null) {
  if (!range || range.length !== 2) {
    queueDateRange.value = getDateRangeQuick({
      strategy: 'rolling-days',
      spanDays: QUEUE_DEFAULT_SPAN_DAYS,
    });
    return;
  }
  queueDateRange.value = range;
}

const selectedPatient = computed(() => {
  const id = selectedPatientId.value;
  if (!id) return null;
  return filteredQueuePatients.value.find((p) => p.id === id) ?? null;
});

/** 进入页时拉初始化元数据（与发药页 loadPageInit 同位） */
async function loadPageInit() {
  initLoading.value = true;
  try {
    await httpLoadReturnMedicineInit({ pageNo: 1, pageSize: 10 });
  } catch {
    /* 初始化失败不阻断队列 */
  } finally {
    initLoading.value = false;
  }
}

/** 按产生退日窗、Tab 与关键字拉取退药患者队列（与门诊发药 reloadQueue 同构） */
async function reloadQueue() {
  queueLoading.value = true;
  try {
    const range = queueDateRange.value;
    const startBound = getLocalDayRangeDateTimeStrings(String(range?.[0] ?? '').trim());
    const endBound = getLocalDayRangeDateTimeStrings(String(range?.[1] ?? '').trim());
    // Gate：无有效日窗不请求，避免后端空 scope 全空页被误当成「无退药」
    if (!startBound.startDate || !endBound.endDate) {
      queuePatientsAll.value = [];
      return;
    }
    const res = await httpPageReturnPatientQueue({
      startDate: startBound.startDate,
      endDate: endBound.endDate,
      searchKey: keyword.value.trim() || undefined,
      pageNo: 1,
      pageSize: 50,
    });
    const { content: rows } = parsePagedRowsFromApiData<ReturnPatientRowDto>(res);
    const next = rows.map((r) => mapReturnPatientRowToQueuePatient(r));
    queuePatientsAll.value = next;
    // 队列刷新后：当前人仍在列表则同步重拉右侧明细（避免只刷左侧、明细卡旧）
    const enc = selectedPatientId.value;
    if (enc && next.some((p) => p.id === enc)) {
      await reloadDetail();
    }
  } catch {
    queuePatientsAll.value = [];
  } finally {
    queueLoading.value = false;
  }
}

const debouncedReloadQueue = useDebounceFn(() => {
  void reloadQueue();
}, 400);

/** 查询当前就诊药品退药明细（refundStatus 与 Tab 一致） */
async function reloadDetail() {
  const enc = selectedPatientId.value;
  if (!enc) {
    detailRows.value = [];
    return;
  }
  detailLoading.value = true;
  try {
    const res = await httpGetReturnMedicineDetail({
      encounterId: preserveApiIdForRequest(enc) ?? enc,
      refundStatus: refundQueueStatus.value,
    });
    const items = parseListItemsFromApiData<ReturnMedicineDetailRowDto>(res);
    detailRows.value = items.map((row) => mapReturnDetailRowToUi(row));
  } catch {
    detailRows.value = [];
    ElMessage.warning('退药明细加载失败，请刷新后重试');
  } finally {
    detailLoading.value = false;
  }
}

watch(filteredQueuePatients, (list) => {
  const sid = selectedPatientId.value;
  if (!sid) return;
  if (!list.some((p) => p.id === sid)) {
    selectedPatientId.value = null;
  }
});

watch([selectedPatientId, queueScope], () => {
  void reloadDetail();
});

watch([queueDateRange, queueScope], () => {
  void reloadQueue();
});

watch(keyword, () => {
  debouncedReloadQueue();
});

watch(queueScope, () => {
  selectedPatientId.value = null;
  detailRows.value = [];
});

/** 自动打印开关变更：写入本机缓存，并提示开/关后的退药行为 */
watch(autoPrintEnabled, (enabled) => {
  writeOutpatientReturnAutoPrintPreference(enabled);
  if (enabled) {
    ElMessage.success('已开启退药后自动打印退药单：确认退药成功后将自动打印本次退药单');
    return;
  }
  ElMessage.info('已关闭退药后自动打印退药单：退药成功后需手工打印');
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

/** 勾选行 → 提交 items（tableName 固定药品表） */
function buildSubmitItems() {
  const selected = detailCenterRef.value?.getSelectedDetailRows() ?? [];
  return selected.map((row) => ({
    dispenseId: preserveApiIdForRequest(row.dispenseId) ?? row.dispenseId,
    requestId: preserveApiIdForRequest(row.requestId) ?? row.requestId,
    tableName: MED_MEDICATION_REQUEST_TABLE,
  }));
}

function dashToEmpty(value: string): string {
  const text = value.trim();
  return text === '—' ? '' : text;
}

/**
 * 打印当前患者一张退药单。
 * @param rows 待打明细
 * @param options.background 自动打印时失败不打断退药成功
 * @param options.refunded 确认退药后打单，状态展示为已退药
 */
async function printReturnSlip(
  rows: ReturnMedicineDetailRow[],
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
  const result = await print({
    scenarioCode: PRINT_SCENARIO.opReturnMedicinePrint,
    jobName: `门诊退药单-${patient.patientName}`,
    background: options?.background === true,
    source: {
      hospitalName: resolvePrintHospitalName(),
      documentTitle: '门诊退药单',
      patientName: patient.patientName,
      genderAgeText,
      visitNo: dashToEmpty(patient.visitNo),
      departmentName: dashToEmpty(patient.departmentName),
      visitTimeText: dashToEmpty(patient.visitTimeLabel),
      feeNatureText: patient.feeNatureLabel?.trim() || '自费',
      statusText,
      printedAtText: dayjs().format('YYYY-MM-DD HH:mm'),
      drugRows: rows.map((row, index) => ({
        seqText: String(index + 1),
        drugName: dashToEmpty(row.itemName),
        lotNumber: dashToEmpty(row.lotNumber),
        quantityText: dashToEmpty(row.quantity),
        unitText: dashToEmpty(row.unitText),
        totalPriceText: dashToEmpty(row.totalPriceLabel),
        doctorName: dashToEmpty(row.doctorName),
        statusText: options?.refunded ? '已退药' : dashToEmpty(row.refundEnumText),
      })),
    },
    bizRef: {
      encounterId: patient.id,
      visitNo: patient.visitNo,
      refundStatus: options?.refunded ? 'REFUNDED' : refundQueueStatus.value,
    },
  });
  return result.ok;
}

/**
 * 当前患者一张退药单：待退药打勾选行；已退药打当前明细列表。
 */
async function handlePrintReturn() {
  const rows =
    refundQueueStatus.value === 'PENDING_REFUND'
      ? (detailCenterRef.value?.getSelectedDetailRows() ?? [])
      : detailRows.value;
  printLoading.value = true;
  try {
    const ok = await printReturnSlip(rows);
    if (ok) {
      ElMessage.success('退药单已发送打印');
    }
  } finally {
    printLoading.value = false;
  }
}

/**
 * 确认退药成功后按开关自动打印本次勾选行。
 * 打印失败只软提示，不回滚已成功退药。
 */
async function tryAutoPrintReturn(rows: ReturnMedicineDetailRow[]): Promise<void> {
  if (!autoPrintEnabled.value) {
    return;
  }
  if (rows.length === 0) {
    ElMessage.warning('退药成功，但未找到可自动打印的退药明细');
    return;
  }
  try {
    const ok = await printReturnSlip(rows, { background: true, refunded: true });
    if (ok) {
      ElMessage.success('已自动打印退药单');
      return;
    }
    ElMessage.warning('退药成功，但退药单未自动打印，请稍后手工打印');
  } catch {
    ElMessage.warning('退药成功，但退药单未自动打印，请稍后手工打印');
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
    const res = await httpConfirmMedicineReturn({
      items,
      confirmType: 'CONFIRM',
      contractBusNo: insuranceContractBusNo.value,
    });
    if (res.success === false && (res.failedItems?.length ?? 0) > 0) {
      ElMessage.error(res.message?.trim() || '退药失败，请刷新后重试');
    } else {
      const message = res.message?.trim() || '退药成功';
      if (message.includes('EX-OPP-207')) {
        ElMessage.warning(message);
      } else {
        ElMessage.success(message);
      }
      await tryAutoPrintReturn(rowsToPrint);
    }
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
  try {
    const chargeTypes = await getChargeTypeListApi();
    const eligible = filterInsuranceChargeTypes(chargeTypes);
    insuranceChargeTypeOptions.value = eligible;
    insuranceContractBusNo.value = resolveDefaultInsuranceBusNo(eligible);
  } catch {
    insuranceContractBusNo.value = undefined;
    insuranceChargeTypeOptions.value = [];
  }
  await reloadQueue();
});
</script>

<template>
  <div
    v-loading="initLoading"
    class="pharmacy-return-medicine-outpatient-root flex h-[calc(100vh-120px)] min-h-[480px] w-full min-w-0 flex-col overflow-hidden"
  >
    <StationTriPaneLayout
      :show-right="false"
      :show-footer="false"
      class="pharmacy-return-medicine-outpatient min-h-0 min-w-0 flex-1"
      left-track="minmax(228px, 260px)"
      left-track-lg="minmax(228px, 260px)"
      center-track="minmax(0, 1fr)"
    >
      <template #left>
        <div class="flex h-full min-h-0 flex-col">
          <div
            v-if="insuranceChargeTypeOptions.length > 0"
            class="border-b border-solid border-[var(--el-border-color-lighter)] px-2 pb-2"
          >
            <div class="flex min-w-0 items-center gap-1.5">
              <span class="shrink-0 text-xs text-[var(--el-text-color-secondary)]">医保契约</span>
              <ElSelect
                v-model="insuranceContractBusNo"
                class="!min-w-0 flex-1"
                placeholder="请选择医保契约"
                filterable
                clearable
              >
                <ElOption
                  v-for="item in insuranceChargeTypeOptions"
                  :key="item.busNo"
                  :label="item.busNo ? `${item.label}（${item.busNo}）` : item.label"
                  :value="item.busNo"
                />
              </ElSelect>
            </div>
          </div>
          <div class="min-h-0 flex-1 overflow-hidden">
            <ReturnMedicineQueuePanel
              v-model:keyword="keyword"
              v-model:queue-date-range="queueDateRange"
              v-model:queue-scope="queueScope"
              :filtered-patients="filteredQueuePatients"
              :loading-queue="queueLoading"
              :selected-patient-id="selectedPatientId"
              @queue-date-range-change="handleQueueDateRangeChange"
              @refresh="reloadQueue"
              @select-patient="handleQueueCardSelect"
            />
          </div>
        </div>
      </template>

      <template #center>
        <ReturnMedicineDetailCenter
          ref="detailCenterRef"
          v-model:auto-print-enabled="autoPrintEnabled"
          :action-disabled="submitLoading"
          :detail-loading="detailLoading"
          :detail-rows="detailRows"
          :print-loading="printLoading"
          :refund-queue-status="refundQueueStatus"
          :selected-patient="selectedPatient"
          :msfx-his-scene="MSFX_HIS_SCENE.OP_RETURN"
          @confirm-return="handleConfirmReturn"
          @print-return="handlePrintReturn"
        />
      </template>
    </StationTriPaneLayout>
  </div>
</template>
