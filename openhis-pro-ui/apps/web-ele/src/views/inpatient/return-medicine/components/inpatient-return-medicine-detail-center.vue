<script setup lang="ts">
import type { TableInstance } from 'element-plus/es/components/table';
import type { DispensePrescriptionItemRow } from '#/views/outpatient/dispense/components/types';

import type {
  InpatientReturnMedicineDayBlock,
  InpatientReturnMedicineDetailRow,
  InpatientReturnMedicineQueuePatient,
} from './types';

import { computed, nextTick, ref, watch } from 'vue';

import {
  ElButton,
  ElDatePicker,
  ElEmpty,
  ElInput,
  ElMessage,
  ElSwitch,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import SectionTitle from '#/components/layouts/section-title.vue';
import TraceScanDialog from '#/views/outpatient/dispense/components/trace-scan-dialog.vue';
import { MSFX_HIS_SCENE } from '#/msfx/constants';
import MsfxUploadStatusBar from '#/msfx/components/msfx-upload-status-bar.vue';

import {
  filterInpatientReturnRowsByApplyDayRange,
  groupInpatientReturnRowsByApplyDay,
} from '../services/map-api-to-return-ui';

defineOptions({
  name: 'InpatientReturnMedicineDetailCenter',
});

const props = withDefaults(
  defineProps<{
    actionDisabled?: boolean;
    detailLoading?: boolean;
    detailRows: InpatientReturnMedicineDetailRow[];
    printLoading?: boolean;
    refundQueueStatus: string;
    selectedPatient: InpatientReturnMedicineQueuePatient | null;
    msfxHisScene?: string;
  }>(),
  {
    actionDisabled: false,
    detailLoading: false,
    printLoading: false,
    msfxHisScene: MSFX_HIS_SCENE.IP_RETURN,
  },
);

const emit = defineEmits<{
  confirmReturn: [];
  printReturn: [];
  rejectReturn: [];
}>();

/** 确认退药成功后是否自动打印退药单（与父级双向绑定）。 */
const autoPrintEnabled = defineModel<boolean>('autoPrintEnabled', {
  default: false,
});

/**
 * 右侧明细申请退药日筛选；默认 null=在院期间全部。
 * 与左侧患者队列日期无关，仅收窄当前患者明细与打印范围。
 */
const detailDateRange = defineModel<[string, string] | null>('detailDateRange', {
  default: null,
});

/** 各日块表格实例，用于跨块勾选汇总 */
const dayTableRefs = ref<Record<string, TableInstance | null>>({});

/**
 * 绑定某日块表格 ref（模板回调）。
 * @param dayKey 自然日键
 * @param el 表格实例或 null
 */
function setDayTableRef(dayKey: string, el: unknown) {
  dayTableRefs.value[dayKey] = (el as TableInstance | null) ?? null;
}

/** 经右侧日期筛选后的明细（打印/展示同源） */
const visibleDetailRows = computed(() =>
  filterInpatientReturnRowsByApplyDayRange(props.detailRows, detailDateRange.value),
);

/** 按申请退药自然日分块（新日在前） */
const dayBlocks = computed<InpatientReturnMedicineDayBlock[]>(() =>
  groupInpatientReturnRowsByApplyDay(visibleDetailRows.value),
);

/** 码上放心上传键：优先勾选行，否则可见明细首个非空 busNo */
const msfxBusNo = computed(() => {
  const selected = getSelectedDetailRows();
  const fromSelected = selected.map((r) => String(r.busNo ?? '').trim()).filter((b) => b !== '');
  if (fromSelected.length > 0) {
    return fromSelected[0]!;
  }
  for (const row of visibleDetailRows.value) {
    const b = String(row.busNo ?? '').trim();
    if (b) return b;
  }
  return '';
});

const isPendingQueue = computed(() => props.refundQueueStatus === 'PENDING_REFUND');

/** 待退行退药扫码，键为明细主键 dispenseId */
const returnTraceByDispenseId = ref<Record<string, string>>({});
const returnScanVisible = ref(false);
const returnScanRows = ref<InpatientReturnMedicineDetailRow[]>([]);

/** 退药扫码弹窗行，id 用代表发放行，确认时再铺到同组发放行 */
watch(
  () => props.selectedPatient?.id ?? '',
  () => {
    returnTraceByDispenseId.value = {};
  },
);

/** 发药或分配时已经写上的码带进输入框；药房没改就按这个码退 */
watch(visibleDetailRows, (rows) => {
  const next = { ...returnTraceByDispenseId.value };
  for (const row of rows) {
    const id = String(row.dispenseId ?? '').trim();
    if (!id || next[id] !== undefined) {
      continue;
    }
    const existing = String(row.traceNo ?? '').trim();
    if (existing && existing !== '—') {
      next[id] = existing;
    }
  }
  returnTraceByDispenseId.value = next;
});

const returnScanDialogLines = computed((): DispensePrescriptionItemRow[] =>
  returnScanRows.value.map((row) => {
    const quantityNumber = Number(row.quantity);
    const scanned = String(returnTraceByDispenseId.value[row.dispenseId] ?? '').trim();
    return {
      id: row.dispenseId,
      itemName: row.itemName || '—',
      quantity: `${row.quantity}${row.unitText ? row.unitText : ''}`,
      quantityValue:
        Number.isFinite(quantityNumber) && quantityNumber > 0 ? quantityNumber : undefined,
      spec: '',
      traceCode: scanned || row.traceNo || '',
      batchNo: row.lotNumber || '—',
      amount: row.totalPriceText || '—',
      pharmacy: '—',
      factory: '—',
      diagnosis: '—',
      freq: '—',
      rxId: row.dispenseId,
      rxNo: row.dispenseId,
      rxType: 'western',
      deptName: '—',
      doctorName: row.doctorName || '—',
      issuedAt: row.applyDayKey || '—',
      status: 'pending',
      rxGroupIndex: 0,
      rxRowSpan: 1,
      isFirstInRx: true,
      isLastInRx: true,
    };
  }),
);

/** 打开退药扫码。待退、已退都能扫 */
function openReturnTraceScan(onlyRow?: InpatientReturnMedicineDetailRow) {
  let rows: InpatientReturnMedicineDetailRow[] = [];
  if (onlyRow) {
    rows = [onlyRow];
  } else {
    const selected = getSelectedDetailRows();
    rows = selected.length > 0 ? selected : visibleDetailRows.value;
  }
  if (rows.length === 0) {
    ElMessage.warning('没有退药明细');
    return;
  }
  returnScanRows.value = rows;
  returnScanVisible.value = true;
}

const canOperate = computed(
  () => isPendingQueue.value && !props.actionDisabled && !!props.selectedPatient,
);

/** 已选出患者且当前筛选下有明细即可打；待退药打勾选行，已退药打当前可见列表 */
const canPrint = computed(
  () => !!props.selectedPatient && visibleDetailRows.value.length > 0 && !props.detailLoading,
);

const tableEmptyText = computed(() => {
  if (!props.selectedPatient) return '请从左侧选择退药患者';
  if (detailDateRange.value && props.detailRows.length > 0 && visibleDetailRows.value.length === 0) {
    return '所选申请退药日内暂无明细';
  }
  return isPendingQueue.value ? '暂无待退药药品明细' : '暂无已退药或已驳回记录';
});

/**
 * 取当前筛选下用于打印的明细行（已退药整表；待退药由父级取勾选）。
 */
function getVisibleDetailRows(): InpatientReturnMedicineDetailRow[] {
  return visibleDetailRows.value;
}

/** 退药状态 → 标签类型 */
function refundStatusTagType(refundEnum: string) {
  if (refundEnum === 'PENDING_REFUND') return 'warning' as const;
  if (refundEnum === 'REFUNDED') return 'success' as const;
  if (refundEnum === 'DECLINED') return 'danger' as const;
  return 'info' as const;
}

/** 仅待退药行可勾选 */
function rowSelectable(row: InpatientReturnMedicineDetailRow) {
  return row.selectable;
}

/** 取各日块当前勾选的明细行 */
function getSelectedDetailRows(): InpatientReturnMedicineDetailRow[] {
  const selected: InpatientReturnMedicineDetailRow[] = [];
  for (const block of dayBlocks.value) {
    const table = dayTableRefs.value[block.dayKey];
    const rows = (table?.getSelectionRows() ?? []) as InpatientReturnMedicineDetailRow[];
    selected.push(...rows);
  }
  return selected;
}

/** 清空各日块表格勾选 */
async function clearDetailSelection() {
  await nextTick();
  for (const table of Object.values(dayTableRefs.value)) {
    table?.clearSelection();
  }
}

/** 待退药明细加载或右侧日筛选变更后，默认全选各可见日块可勾选行 */
watch(
  () => {
    const pid = props.selectedPatient?.id ?? '';
    const keys = visibleDetailRows.value.map((r) => `${r.id}:${r.selectable}`).join('|');
    const rangeKey = detailDateRange.value?.join('|') ?? '';
    return { pid, keys, rangeKey, loading: props.detailLoading, can: canOperate.value };
  },
  async ({ pid, keys, loading, can }) => {
    if (!pid || loading) return;
    await nextTick();
    for (const block of dayBlocks.value) {
      const table = dayTableRefs.value[block.dayKey];
      if (!table) continue;
      table.clearSelection();
      if (!can || !keys) continue;
      for (const row of block.rows) {
        if (row.selectable) table.toggleRowSelection(row, true);
      }
    }
  },
  { flush: 'post' },
);

defineExpose({
  clearDetailSelection,
  getSelectedDetailRows,
  getVisibleDetailRows,
  getReturnTraceByDispenseId: () => returnTraceByDispenseId.value,
});
</script>

<template>
  <section class="flex h-full min-h-0 flex-col overflow-hidden">
    <section class="flex min-h-0 flex-1 flex-col gap-2 overflow-hidden px-3 pb-2 pt-2">
      <header
        class="return-detail-toolbar flex flex-col gap-2 border-b border-[var(--el-border-color-lighter)] pb-2"
      >
        <SectionTitle title="退药明细（药品）" class="!mb-0 shrink-0" />
        <p
          v-if="selectedPatient"
          class="return-patient-summary m-0 flex flex-wrap gap-x-4 gap-y-1 text-sm text-[var(--el-text-color-regular)]"
        >
          <span class="font-medium text-[var(--el-text-color-primary)]">{{
            selectedPatient.patientName
          }}</span>
          <span>{{ selectedPatient.genderEnumText }} / {{ selectedPatient.ageLabel }}</span>
          <span>住院号：{{ selectedPatient.hospitalizationNo }}</span>
          <span>病区：{{ selectedPatient.wardName }}</span>
          <span>床位：{{ selectedPatient.bedName || '—' }}</span>
          <ElTag
            :type="refundStatusTagType(selectedPatient.refundEnum)"
            effect="light"
            size="small"
          >
            {{ selectedPatient.refundEnumText }}
          </ElTag>
        </p>
        <div class="mb-2 flex w-full min-w-0 flex-wrap items-center gap-2">
          <ElButton type="primary" :disabled="!canOperate" @click="emit('confirmReturn')">
            确认退药
          </ElButton>
          <ElButton @click="openReturnTraceScan()">退药扫码</ElButton>
          <ElButton type="danger" :disabled="!canOperate" @click="emit('rejectReturn')">
            驳回
          </ElButton>
          <ElButton :disabled="!canPrint" :loading="printLoading" @click="emit('printReturn')">
            退药打印
          </ElButton>
          <div
            class="return-detail-daterange-wrap min-w-0"
            title="按申请退药日筛选本患者明细；清空=在院期间全部"
          >
            <ElDatePicker
              v-model="detailDateRange"
              class="return-detail-daterange"
              type="daterange"
              unlink-panels
              clearable
              range-separator="至"
              start-placeholder="申请日开始"
              end-placeholder="申请日结束"
              format="YYYY-MM-DD"
              value-format="YYYY-MM-DD"
            />
          </div>
          <div
            class="flex shrink-0 items-center gap-1.5 whitespace-nowrap"
            title="开启后，确认退药成功会自动打印本次退药单"
          >
            <span class="text-xs text-[var(--el-text-color-regular)]">退药后自动打印退药单</span>
            <ElSwitch v-model="autoPrintEnabled" inline-prompt active-text="开" inactive-text="关" />
          </div>
          <MsfxUploadStatusBar
            :bus-no="msfxBusNo"
            :his-scene-enum="msfxHisScene"
            :need-supplier-ent-id="false"
            compact
          />
        </div>
      </header>
      <div
        v-loading="detailLoading"
        class="return-detail-body-wrap flex min-h-0 min-w-0 flex-1 flex-col gap-3 overflow-y-auto"
      >
        <template v-if="selectedPatient && dayBlocks.length > 0">
          <section
            v-for="block in dayBlocks"
            :key="block.dayKey"
            class="return-day-block flex min-h-0 shrink-0 flex-col gap-1.5"
          >
            <h3
              class="m-0 flex items-center gap-2 text-sm font-medium text-[var(--el-text-color-primary)]"
            >
              <span>申请退药 {{ block.title }}</span>
              <span class="text-xs font-normal text-[var(--el-text-color-secondary)]"
                >共 {{ block.rows.length }} 种</span
              >
            </h3>
            <ElTable
              :ref="(el) => setDayTableRef(block.dayKey, el)"
              :data="block.rows"
              border
              stripe
              row-key="id"
              class="return-detail-table w-full min-w-0"
              :empty-text="tableEmptyText"
            >
              <ElTableColumn
                v-if="isPendingQueue"
                type="selection"
                width="48"
                align="center"
                :selectable="rowSelectable"
              />
              <ElTableColumn type="index" label="序号" width="56" align="center" />
              <ElTableColumn prop="itemBusNo" label="药品编号" width="110" show-overflow-tooltip />
              <ElTableColumn prop="itemName" label="药品名称" min-width="140" show-overflow-tooltip />
              <ElTableColumn prop="lotNumber" label="批号" width="110" show-overflow-tooltip />
              <ElTableColumn prop="quantity" label="应退数量" width="88" align="center" />
              <ElTableColumn prop="unitText" label="单位" width="72" align="center" />
              <ElTableColumn prop="unitPriceText" label="单价" width="88" align="right" />
              <ElTableColumn prop="totalPriceText" label="总价" width="96" align="right" />
              <ElTableColumn prop="doctorName" label="开单医生" width="96" show-overflow-tooltip />
              <ElTableColumn
                prop="applicantName"
                label="申请退药人"
                width="110"
                show-overflow-tooltip
              />
              <ElTableColumn label="退药状态" width="96" align="center">
                <template #default="{ row }">
                  <ElTag :type="refundStatusTagType(row.refundEnum)" effect="light">
                    {{ row.refundEnumText }}
                  </ElTag>
                </template>
              </ElTableColumn>
              <ElTableColumn
                v-if="!isPendingQueue"
                label="驳回原因"
                min-width="140"
                show-overflow-tooltip
              >
                <template #default="{ row }">
                  {{ row.rejectReasonText || '—' }}
                </template>
              </ElTableColumn>
              <ElTableColumn prop="traceNo" label="追溯码" min-width="180">
                <template #default="{ row }">
                  <div class="flex items-center gap-1">
                    <ElInput
                      v-model="returnTraceByDispenseId[row.dispenseId]"
                      :placeholder="row.traceNo || '扫退回码'"
                      clearable
                    />
                    <ElButton @click="openReturnTraceScan(row)">扫码</ElButton>
                  </div>
                </template>
              </ElTableColumn>
            </ElTable>
          </section>
        </template>
        <ElEmpty
          v-else-if="selectedPatient && !detailLoading"
          class="return-detail-empty flex flex-1 flex-col justify-center"
          :description="tableEmptyText"
        />
        <ElEmpty
          v-else-if="!selectedPatient"
          class="return-detail-empty flex flex-1 flex-col justify-center"
          description="请从左侧选择退药患者"
        />
      </div>
    </section>
    <TraceScanDialog
      v-model="returnScanVisible"
      v-model:trace-by-line-id="returnTraceByDispenseId"
      :lines="returnScanDialogLines"
      :patient-name="props.selectedPatient?.patientName ?? ''"
    />
  </section>
</template>

<style scoped lang="scss">
:deep(.return-detail-table.el-table) {
  --el-table-header-bg-color: var(--el-fill-color-light);
}

:deep(.return-detail-table .el-table__header .cell) {
  color: var(--el-text-color-primary);
  font-weight: 500;
}

.return-detail-daterange-wrap {
  width: min(280px, 100%);
}

.return-detail-daterange-wrap :deep(.el-date-editor.el-date-editor--daterange) {
  width: 100%;
  max-width: 100%;
  box-sizing: border-box;
  --el-date-editor-daterange-width: 100%;
}
</style>
