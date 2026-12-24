<script setup lang="ts">
/**
 * 门诊病案处方查看：已签发药品 L2 列表；成组复用 AdviceOrderDisplayCell。
 */
import type { TableColumnCtx } from 'element-plus';

import type { OutpatientEmrPrescriptionListRow } from './outpatient-emr-prescription-list';

import { computed, ref, watch } from 'vue';

import { ElButton, ElEmpty, ElTable, ElTableColumn, ElTag } from 'element-plus';

import AppDialog from '#/components/app-dialog.vue';
import AdviceOrderDisplayCell from '#/components/outpatient/advice-order-display-cell.vue';
import { useRequest } from '#/hooks/use-request';
import {
  resolveAdviceStatusTagClassFromCode,
  resolveAdviceStatusTagTypeFromCode,
} from '#/utils/advice/advice-status-display';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import { fetchDoctorStationPrescriptionAdviceRows } from '#/views/outpatient/doctor-station/services/prescription-sheet.service';

import { buildOutpatientEmrPrescriptionListRows } from './outpatient-emr-prescription-list';

defineOptions({ name: 'MrmsOutpatientEmrPrescriptionDialog' });

interface Props {
  encounterId?: string;
  patientId?: string;
  patientName?: string;
}

const props = withDefaults(defineProps<Props>(), {
  encounterId: '',
  patientId: '',
  patientName: '',
});

const visible = defineModel<boolean>('visible', { default: false });

const tableRows = ref<OutpatientEmrPrescriptionListRow[]>([]);

const dialogTitle = computed(() => {
  const name = String(props.patientName ?? '').trim();
  return name ? `处方查看 · ${name}` : '处方查看';
});

const { run: runLoadPrescriptions, loading } = useRequest(
  fetchDoctorStationPrescriptionAdviceRows,
  {
    manual: true,
    onSuccess: (rows) => {
      tableRows.value = buildOutpatientEmrPrescriptionListRows(rows ?? []);
    },
    onError: () => {
      tableRows.value = [];
    },
  },
);

/** 拉取本次就诊已签发药品并铺成列表 */
async function loadPrescriptionList() {
  const encounterId = preserveApiIdForRequest(props.encounterId);
  const patientId = preserveApiIdForRequest(props.patientId);
  if (!encounterId || !patientId) {
    tableRows.value = [];
    return;
  }
  await runLoadPrescriptions({
    encounterId,
    patientId,
    prescriptionScopeTabCode: 'CURRENT_ENCOUNTER',
  });
}

/** 空单元格占位（基线 `--`；兼容医嘱行 em dash） */
function cellText(v: unknown): string {
  const text = String(v ?? '').trim();
  if (!text || text === '—') {
    return '--';
  }
  return text;
}

/** 处方号列合并：组首跨行，后续行隐藏 */
function prescriptionSpanMethod({
  row,
  column,
}: {
  column: TableColumnCtx<OutpatientEmrPrescriptionListRow>;
  row: OutpatientEmrPrescriptionListRow;
}): [number, number] | undefined {
  if (column.property !== 'prescriptionNo') {
    return undefined;
  }
  const span = row.prescriptionRowSpan;
  if (span > 0) {
    return [span, 1];
  }
  return [0, 0];
}

/** 关闭弹层 */
function handleClose() {
  visible.value = false;
}

watch(visible, (open) => {
  if (!open) {
    return;
  }
  tableRows.value = [];
  void loadPrescriptionList();
});
</script>

<template>
  <AppDialog
    v-model="visible"
    :title="dialogTitle"
    width="min(1120px, 96vw)"
    top="4vh"
    destroy-on-close
    align-center
  >
    <L2ListShell class="mrms-oemr-rx-dialog__list" :show-pagination="false">
      <ElTable
        v-loading="loading"
        class="h-full"
        height="100%"
        :data="tableRows"
        border
        stripe
        row-key="key"
        :span-method="prescriptionSpanMethod"
      >
        <ElTableColumn
          prop="prescriptionNo"
          label="处方号"
          width="160"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">{{ cellText(row.prescriptionNo) }}</template>
        </ElTableColumn>
        <ElTableColumn label="医嘱" min-width="280" align="left" header-align="left">
          <template #default="{ row }">
            <AdviceOrderDisplayCell
              :row-key="row.key"
              :group-items="row.groupItems"
              :content="row.content"
              :dosage-text="row.dosageText"
              :extension="row.extension"
              :skin-test-outcome-code="row.skinTestOutcomeCode"
              :skin-test-outcome-text="
                row.skinTestOutcomeCode ? row.skinTestText : undefined
              "
            />
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="diagnosisSummary"
          label="诊断"
          min-width="160"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">{{ cellText(row.diagnosisSummary) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="orderingDoctor" label="开单医生" width="100" align="center">
          <template #default="{ row }">{{ cellText(row.orderingDoctor) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="startTime" label="开立时间" width="168" align="center">
          <template #default="{ row }">{{ cellText(row.startTime) }}</template>
        </ElTableColumn>
        <ElTableColumn label="医嘱状态" width="96" align="center">
          <template #default="{ row }">
            <ElTag
              :type="resolveAdviceStatusTagTypeFromCode(row.statusEnum)"
              :class="resolveAdviceStatusTagClassFromCode(row.statusEnum)"
              effect="light"
            >
              {{ cellText(row.status) }}
            </ElTag>
          </template>
        </ElTableColumn>
        <template #empty>
          <ElEmpty v-if="!loading" description="本次就诊暂无已签发处方" :image-size="56" />
        </template>
      </ElTable>
    </L2ListShell>
    <template #footer>
      <ElButton @click="handleClose">关闭</ElButton>
    </template>
  </AppDialog>
</template>

<style scoped>
.mrms-oemr-rx-dialog__list {
  height: min(64vh, 640px);
  min-height: 280px;
}
</style>
