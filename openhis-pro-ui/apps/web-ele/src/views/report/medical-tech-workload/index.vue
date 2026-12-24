<script setup lang="ts">
import { Page } from '@zxplat/common-ui';

import MedicalTechWorkloadPanel from './medical-tech-workload-panel.vue';

defineOptions({ name: 'MedicalTechWorkloadReportPage' });
</script>

<template>
  <Page auto-content-height>
    <MedicalTechWorkloadPanel />
  </Page>
</template>
