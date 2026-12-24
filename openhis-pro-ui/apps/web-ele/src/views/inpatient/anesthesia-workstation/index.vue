<script setup lang="ts">
/**
 * 住院麻醉工作站：开立 / 直接划价 / 麻醉药品 / 费用清单。
 * 划价为直接划价（无父项），Charge 分轨 anesthesia-pricing，与护士站 nurse-pricing 互斥。
 */
import {
  httpListAnesthesiaWorkstationOrganizations,
  httpPageAnesthesiaWorkstationPatientQueue,
} from '#/api/inpatient/anesthesia-workstation/inpatient-anesthesia-workstation.http';

import SurgeryAnesthWorkbench from '../surgery-anesth-workstation/surgery-anesth-workbench.vue';

defineOptions({ name: 'InpatientAnesthesiaWorkstation' });

const OPERATION_TABS = [
  { key: 'anesthesia-apply', label: '麻醉开立' },
  { key: 'anesthesia-pricing', label: '麻醉划价' },
  { key: 'anesthesia-meds', label: '麻醉药品' },
  { key: 'anesthesia-fees', label: '费用清单' },
];
</script>

<template>
  <SurgeryAnesthWorkbench
    station-kind="anesthesia"
    :list-organizations="httpListAnesthesiaWorkstationOrganizations"
    :page-patient-queue="httpPageAnesthesiaWorkstationPatientQueue"
    scoped-filter-label="已校手术"
    empty-no-org-description="请先在人员维护中为当前账号配置手麻科室"
    empty-no-patient-description="暂无符合条件的患者"
    :operation-tabs="OPERATION_TABS"
    main-empty-description="请先选择左侧患者"
  />
</template>
