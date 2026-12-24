<script setup lang="ts">
import { Page } from '@zxplat/common-ui';

import NurseWorkloadPanel from './nurse-workload-panel.vue';

defineOptions({ name: 'NurseWorkloadReportPage' });
</script>

<template>
  <Page
    auto-content-height
    content-class="!overflow-hidden flex h-full min-h-0 flex-col !p-0"
  >
    <NurseWorkloadPanel />
  </Page>
</template>
