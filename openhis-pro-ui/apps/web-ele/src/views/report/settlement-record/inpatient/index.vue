<!--
  报表中心 · 出院病人费用统计（AS-RPT-018 · reportScope=IMP）
-->
<script setup lang="ts">
import { REPORT_SCOPE_IMP } from '#/api/report/settlement-record';

import SettlementRecordReportPage from '../settlement-record-report-page.vue';

defineOptions({ name: 'InpatientSettlementRecordReport' });
</script>

<template>
  <SettlementRecordReportPage
    :report-scope="REPORT_SCOPE_IMP"
    page-title="出院病人费用统计"
    export-file-label="出院病人费用统计明细.xlsx"
  />
</template>
