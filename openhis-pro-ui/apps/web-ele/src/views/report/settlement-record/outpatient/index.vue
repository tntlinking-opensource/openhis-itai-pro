<!--
  报表中心 · 门诊结算记录统计（AS-RPT-018 · reportScope=AMB）
-->
<script setup lang="ts">
import { REPORT_SCOPE_AMB } from '#/api/report/settlement-record';

import SettlementRecordReportPage from '../settlement-record-report-page.vue';

defineOptions({ name: 'OutpatientSettlementRecordReport' });
</script>

<template>
  <SettlementRecordReportPage
    :report-scope="REPORT_SCOPE_AMB"
    page-title="门诊结算记录统计"
    export-file-label="门诊结算记录统计.xlsx"
  />
</template>
