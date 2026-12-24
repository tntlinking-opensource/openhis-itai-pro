<script setup lang="ts">
import { Page } from '@zxplat/common-ui';

import PractitionerWorkloadPanel from './practitioner-workload-panel.vue';

defineOptions({ name: 'PractitionerWorkloadReportPage' });
</script>

<template>
  <Page
    auto-content-height
    content-class="!overflow-hidden flex h-full min-h-0 flex-col !p-0"
  >
    <PractitionerWorkloadPanel />
  </Page>
</template>
