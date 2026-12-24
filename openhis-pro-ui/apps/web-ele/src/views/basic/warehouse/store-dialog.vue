<script setup lang="ts">
import type { Warehouse } from '#/api/basic/warehouse';

import { computed, ref, watch } from 'vue';

import {
  ElButton,
  ElDialog,
  ElForm,
  ElFormItem,
  ElInput,
  ElMessage,
} from 'element-plus';

import {
  createWarehouseApi,
  editWarehouseApi,
  WAREHOUSE_FORM_ENUM,
} from '#/api/basic/warehouse';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

defineOptions({
  name: 'WarehouseStoreDialog',
});

interface Props {
  /** 是否显示货位编辑弹窗 */
  visible?: boolean;
  /** 父库房（新增时必填；编辑时用于展示归属） */
  warehouse?: null | Warehouse;
  /** 编辑中的货位；为空表示新增 */
  store?: null | Warehouse;
}

const props = withDefaults(defineProps<Props>(), {
  visible: false,
  warehouse: null,
  store: null,
});

const emit = defineEmits<{
  success: [];
  'update:visible': [value: boolean];
}>();

const dialogVisible = computed({
  get: () => props.visible,
  set: (value: boolean) => emit('update:visible', value),
});

const storeName = ref('');
const submitting = ref(false);

/** 是否编辑已有货位 */
const isEditMode = computed(() => !!props.store?.id);

/** 弹窗标题 */
const dialogTitle = computed(() => {
  const parentName = props.warehouse?.name || '库房';
  if (isEditMode.value) {
    return `编辑货位 — ${parentName}`;
  }
  return `新增货位 — ${parentName}`;
});

/** 打开时回填名称 */
function resetForm() {
  if (isEditMode.value) {
    storeName.value = String(props.store?.name ?? '').trim();
    return;
  }
  storeName.value = '';
}

/** 提交新建或改名 */
async function handleSubmit() {
  const name = storeName.value.trim();
  if (!name) {
    ElMessage.warning('请输入货位名称');
    return;
  }
  const parentId =
    preserveApiIdForRequest(props.warehouse?.id) ??
    preserveApiIdForRequest(props.store?.parentId);
  if (!parentId) {
    ElMessage.warning('缺少所属库房');
    return;
  }

  submitting.value = true;
  try {
    if (isEditMode.value) {
      const storeId = preserveApiIdForRequest(props.store?.id);
      if (!storeId) {
        ElMessage.warning('缺少货位ID');
        return;
      }
      await editWarehouseApi({
        id: storeId,
        formEnum: WAREHOUSE_FORM_ENUM.STORE,
        name,
        parentId,
      });
      ElMessage.success('货位已更新');
    } else {
      await createWarehouseApi({
        formEnum: WAREHOUSE_FORM_ENUM.STORE,
        name,
        parentId,
      });
      ElMessage.success('货位已创建');
    }
    dialogVisible.value = false;
    emit('success');
  } catch (error) {
    console.error(isEditMode.value ? '更新货位失败:' : '创建货位失败:', error);
    ElMessage.error(isEditMode.value ? '更新货位失败，请稍后重试' : '创建货位失败，请稍后重试');
  } finally {
    submitting.value = false;
  }
}

watch(
  () => props.visible,
  (open) => {
    if (open) {
      resetForm();
    }
  },
);
</script>

<template>
  <ElDialog
    v-model="dialogVisible"
    :title="dialogTitle"
    width="420px"
    destroy-on-close
    :close-on-click-modal="false"
  >
    <ElForm label-width="88px" @submit.prevent>
      <ElFormItem label="所属库房">
        <span class="warehouse-store-dialog__parent">
          {{ warehouse?.name || '—' }}
        </span>
      </ElFormItem>
      <ElFormItem label="货位名称" required>
        <ElInput
          v-model="storeName"
          placeholder="请输入货位名称，如 A区-01柜"
          clearable
          maxlength="64"
          @keyup.enter="handleSubmit"
        />
      </ElFormItem>
    </ElForm>
    <template #footer>
      <ElButton @click="dialogVisible = false">取消</ElButton>
      <ElButton type="primary" :loading="submitting" @click="handleSubmit">
        确定
      </ElButton>
    </template>
  </ElDialog>
</template>

<style scoped>
.warehouse-store-dialog__parent {
  color: var(--el-text-color-regular);
}
</style>
