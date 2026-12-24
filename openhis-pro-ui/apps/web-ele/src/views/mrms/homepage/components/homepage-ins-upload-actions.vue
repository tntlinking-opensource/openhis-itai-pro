<script setup lang="ts">
import type { HomepageListRow } from '../homepage-list.types';
import type { HomepageInsActionCode, HomepageInsActionDef } from '../homepage.constants';

import { computed } from 'vue';

import { ArrowDown } from '@element-plus/icons-vue';
import { ElButton, ElDropdown, ElDropdownItem, ElDropdownMenu, ElIcon } from 'element-plus';

import { isChsJilinUi, isChsTongliaoUi } from '#/utils/project-optional-modules';
import {
  MRMS_HOMEPAGE_4401_UPLOAD_ENABLED,
  MRMS_HOMEPAGE_4402_ORDER_UPLOAD_ENABLED,
  MRMS_HOMEPAGE_4701_EMR_UPLOAD_ENABLED,
} from '#/views/mrms/homepage/homepage-ins-upload.config';

import {
  HOMEPAGE_INS_ONE_CLICK,
  HOMEPAGE_INS_QUERY_ACTIONS,
  HOMEPAGE_INS_SETTLE_PRIMARY,
  HOMEPAGE_INS_UPLOAD_ACTIONS,
} from '../homepage.constants';

defineOptions({ name: 'HomepageInsUploadActions' });

interface Props {
  row: HomepageListRow;
  /** 当前行医保操作进行中 */
  loading?: boolean;
}

const props = withDefaults(defineProps<Props>(), {
  loading: false,
});

const emit = defineEmits<{
  action: [payload: { code: HomepageInsActionCode; row: HomepageListRow }];
}>();

/**
 * 主按钮：院点开 4401 → 一键上传含首页(4401→4101A→4102)；否则仅清算一键(4101A→4102)。
 */
const primaryAction = computed<HomepageInsActionDef>(() => {
  if (MRMS_HOMEPAGE_4401_UPLOAD_ENABLED) {
    return HOMEPAGE_INS_ONE_CLICK;
  }
  return HOMEPAGE_INS_SETTLE_PRIMARY;
});

/**
 * 「上传」菜单：按院点开关过滤 4401/4402/4701；提交/撤回按行态只留一项。
 */
const uploadActions = computed(() => {
  const settleCode = props.row.settleUploadStatusCode;
  // 已正式提交只出撤回；其余出提交（未传清单时点击侧再拦）
  const preferWithdraw = settleCode === '2';
  return HOMEPAGE_INS_UPLOAD_ACTIONS.filter((action) => {
    if (action.code === 'upload-homepage') {
      return MRMS_HOMEPAGE_4401_UPLOAD_ENABLED;
    }
    if (action.code === 'upload-order') {
      return MRMS_HOMEPAGE_4402_ORDER_UPLOAD_ENABLED;
    }
    if (action.code === 'upload-emr') {
      return MRMS_HOMEPAGE_4701_EMR_UPLOAD_ENABLED;
    }
    if (action.code === 'settle-submit') {
      return !preferWithdraw;
    }
    if (action.code === 'settle-pending') {
      return preferWithdraw;
    }
    return true;
  });
});

/**
 * 「查询」菜单：院点 VITE_CHS_VARIANT——tongliao 挂 3604–07；jilin 挂 4104。
 */
const queryActions = computed(() => {
  const tongliao = isChsTongliaoUi();
  const jilin = isChsJilinUi();
  return HOMEPAGE_INS_QUERY_ACTIONS.filter((action) => {
    if (action.code === 'query-settle') {
      return true;
    }
    if (
      action.code === 'query-3604' ||
      action.code === 'query-3605' ||
      action.code === 'query-3606' ||
      action.code === 'query-3607'
    ) {
      return tongliao;
    }
    if (action.code === 'query-4104') {
      return jilin;
    }
    return false;
  });
});

/** 是否有「上传/查询」次行 */
const hasSecondaryRow = computed(() => {
  return uploadActions.value.length > 0 || queryActions.value.length > 0;
});

/** 触发指定医保入口 */
function emitAction(code: HomepageInsActionCode, current: HomepageListRow) {
  if (props.loading) {
    return;
  }
  emit('action', { code, row: current });
}

/** 下拉选中：把 command 转回入口码 */
function onDropdownCommand(code: string | number, current: HomepageListRow) {
  emitAction(String(code) as HomepageInsActionCode, current);
}
</script>

<template>
  <div class="hp-ins-actions">
    <div class="hp-ins-actions__row">
      <ElButton
        link
        type="primary"
        :loading="loading"
        :disabled="loading"
        @click="emitAction(primaryAction.code, row)"
      >
        {{ primaryAction.label }}
      </ElButton>
    </div>
    <div v-if="hasSecondaryRow" class="hp-ins-actions__row">
      <ElDropdown
        v-if="uploadActions.length > 0"
        trigger="hover"
        :disabled="loading"
        @command="(c) => onDropdownCommand(c, row)"
      >
        <ElButton link type="primary" :disabled="loading">
          上传
          <ElIcon class="hp-ins-actions__caret"><ArrowDown /></ElIcon>
        </ElButton>
        <template #dropdown>
          <ElDropdownMenu>
            <ElDropdownItem
              v-for="action in uploadActions"
              :key="action.code"
              :command="action.code"
            >
              {{ action.label }}
            </ElDropdownItem>
          </ElDropdownMenu>
        </template>
      </ElDropdown>
      <ElDropdown
        v-if="queryActions.length > 0"
        trigger="hover"
        :disabled="loading"
        @command="(c) => onDropdownCommand(c, row)"
      >
        <ElButton link type="primary" :disabled="loading">
          查询
          <ElIcon class="hp-ins-actions__caret"><ArrowDown /></ElIcon>
        </ElButton>
        <template #dropdown>
          <ElDropdownMenu>
            <ElDropdownItem
              v-for="action in queryActions"
              :key="action.code"
              :command="action.code"
            >
              {{ action.label }}
            </ElDropdownItem>
          </ElDropdownMenu>
        </template>
      </ElDropdown>
    </div>
  </div>
</template>

<style scoped>
.hp-ins-actions {
  display: inline-flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  width: 100%;
  line-height: 1.2;
}

.hp-ins-actions__row {
  display: inline-flex;
  flex-wrap: nowrap;
  align-items: center;
  gap: 8px;
  white-space: nowrap;
}

.hp-ins-actions__caret {
  margin-left: 2px;
}
</style>
