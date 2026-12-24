<script setup lang="ts">
/**
 * 住院手术工作站：执行主 Tab（执行时自动校对）；费用清单单独 Tab。
 */
import {
  httpListSurgeryWorkstationOrganizations,
  httpPageSurgeryWorkstationPatientQueue,
} from '#/api/inpatient/surgery-workstation/inpatient-surgery-workstation.http';

import SurgeryAnesthWorkbench from '../surgery-anesth-workstation/surgery-anesth-workbench.vue';

defineOptions({ name: 'InpatientSurgeryWorkstation' });

const OPERATION_TABS = [
  { key: 'surgery-execute-pricing', label: '手术执行' },
  { key: 'surgery-fees', label: '费用清单' },
];
</script>

<template>
  <SurgeryAnesthWorkbench
    station-kind="surgery"
    :list-organizations="httpListSurgeryWorkstationOrganizations"
    :page-patient-queue="httpPageSurgeryWorkstationPatientQueue"
    scoped-filter-label="有手术"
    empty-no-org-description="请先在人员维护中为当前账号配置手麻科室"
    empty-no-patient-description="暂无符合条件的患者"
    :operation-tabs="OPERATION_TABS"
    main-empty-description="请先选择左侧患者"
  />
</template>
