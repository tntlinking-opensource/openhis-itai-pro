<script lang="ts" setup>
import type { BuiltInActivityBindingItem, ServiceCatalogItem } from '#/api';

import { computed, ref, watch } from 'vue';

import { ElAlert, ElButton, ElDialog, ElMessage, ElMessageBox } from 'element-plus';

import {
  listBuiltInActivityBindingsApi,
  rebindBuiltInActivityBusNoApi,
} from '#/api';
import ServiceCatalogSelect from '#/components/select-service-catalog.vue';
import { BUILT_IN_ACTIVITY_ROLES } from '#/constants/domain/built-in-activity-definition';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

defineOptions({
  name: 'BuiltInBusNoRebindDialog',
});

interface Props {
  /** 是否显示弹窗 */
  modelValue?: boolean;
}

const props = withDefaults(defineProps<Props>(), {
  modelValue: false,
});

const emit = defineEmits<{
  'update:modelValue': [value: boolean];
  /** 任一角色换绑成功后通知列表刷新 */
  success: [];
}>();

/** 弹窗可见性 */
const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value),
});

/** 服务端当前绑定 */
const bindings = ref<BuiltInActivityBindingItem[]>([]);
/** 各角色当前选中的目标项目 id（string，防 Long 精度丢失） */
const selectedIdByRole = ref<Record<string, null | string>>({});
/** 各角色选中项展示名（仅 id 回填时用） */
const selectedLabelByRole = ref<Record<string, string>>({});
const loading = ref(false);
const submitting = ref(false);

/** 打开时拉取当前绑定 */
watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      void loadBindings();
    }
  },
);

/**
 * 用前端业务文案覆盖接口说明（避免后端旧文案/开发话术直接上屏）。
 */
function mergeBindingsWithLocalCopy(
  rows: BuiltInActivityBindingItem[],
): BuiltInActivityBindingItem[] {
  const byRole = new Map<string, BuiltInActivityBindingItem>();
  // 接口行按角色索引，只取当前绑定事实
  for (const row of rows) {
    const role = String(row.roleCode ?? '').trim();
    if (role) {
      byRole.set(role, row);
    }
  }
  // 展示顺序与文案以本地常量为准
  return BUILT_IN_ACTIVITY_ROLES.map((meta) => {
    const fromApi = byRole.get(meta.roleCode);
    return {
      roleCode: meta.roleCode,
      roleLabel: meta.roleLabel,
      rolePurpose: meta.rolePurpose,
      reservedBusNo: meta.reservedBusNo,
      activityDefinitionId: fromApi?.activityDefinitionId,
      activityName: fromApi?.activityName,
      activityBusNo: fromApi?.activityBusNo,
      statusEnum: fromApi?.statusEnum,
    };
  });
}

/**
 * 加载三个内置角色的当前绑定并回填选择器。
 */
async function loadBindings() {
  loading.value = true;
  try {
    const res = await listBuiltInActivityBindingsApi();
    const rows = Array.isArray(res?.data) ? res.data : [];
    bindings.value = mergeBindingsWithLocalCopy(rows);
    const nextIds: Record<string, null | string> = {};
    const nextLabels: Record<string, string> = {};
    // 按角色回填当前持有者，便于对照后再改绑
    for (const row of bindings.value) {
      const role = String(row.roleCode ?? '').trim();
      if (!role) {
        continue;
      }
      const id = row.activityDefinitionId != null ? String(row.activityDefinitionId) : null;
      nextIds[role] = id;
      nextLabels[role] = String(row.activityName ?? '').trim();
    }
    selectedIdByRole.value = nextIds;
    selectedLabelByRole.value = nextLabels;
  } catch (error) {
    console.error('加载内置编码绑定失败:', error);
    ElMessage.error('加载内置编码绑定失败');
    bindings.value = mergeBindingsWithLocalCopy([]);
  } finally {
    loading.value = false;
  }
}

/**
 * 选择器 v-model：仅更新目标 id（展示名由 change 事件补）。
 */
function handleTargetIdUpdate(roleCode: string, value: null | string | string[]) {
  let nextId: null | string = null;
  if (typeof value === 'string' && value.trim()) {
    nextId = value.trim();
  }
  selectedIdByRole.value = { ...selectedIdByRole.value, [roleCode]: nextId };
  if (!nextId) {
    selectedLabelByRole.value = { ...selectedLabelByRole.value, [roleCode]: '' };
  }
}

/**
 * 选择器变更：记下目标 id 与展示名。
 */
function handleSelectChange(roleCode: string, items: ServiceCatalogItem[]) {
  const first = items?.[0];
  if (!first?.id) {
    selectedIdByRole.value = { ...selectedIdByRole.value, [roleCode]: null };
    selectedLabelByRole.value = { ...selectedLabelByRole.value, [roleCode]: '' };
    return;
  }
  selectedIdByRole.value = {
    ...selectedIdByRole.value,
    [roleCode]: String(first.id),
  };
  selectedLabelByRole.value = {
    ...selectedLabelByRole.value,
    [roleCode]: String(first.name ?? '').trim(),
  };
}

/**
 * 当前选择相对服务端是否有变更。
 */
function collectChangedRoles(): Array<{
  roleCode: string;
  roleLabel: string;
  reservedBusNo: string;
  targetId: string;
  targetName: string;
  currentName: string;
}> {
  const changes: Array<{
    roleCode: string;
    roleLabel: string;
    reservedBusNo: string;
    targetId: string;
    targetName: string;
    currentName: string;
  }> = [];
  // 逐角色对比：目标与现持有者不同才提交
  for (const row of bindings.value) {
    const roleCode = String(row.roleCode ?? '').trim();
    if (!roleCode) {
      continue;
    }
    const targetId = selectedIdByRole.value[roleCode];
    if (!targetId) {
      continue;
    }
    const currentId =
      row.activityDefinitionId != null ? String(row.activityDefinitionId) : '';
    if (currentId === targetId) {
      continue;
    }
    changes.push({
      roleCode,
      roleLabel: String(row.roleLabel ?? roleCode),
      reservedBusNo: String(row.reservedBusNo ?? ''),
      targetId,
      targetName: selectedLabelByRole.value[roleCode] || targetId,
      currentName: String(row.activityName ?? '（未绑定）'),
    });
  }
  return changes;
}

/**
 * 确认换编码：逐角色提交（类比换床确认后直写）。
 */
async function handleConfirm() {
  const changes = collectChangedRoles();
  if (changes.length === 0) {
    ElMessage.warning('未变更任何绑定');
    return;
  }
  const lines = changes.map(
    (item) => `「${item.roleLabel}」：${item.currentName} → ${item.targetName}`,
  );
  try {
    await ElMessageBox.confirm(
      `确认更换对应项目？\n${lines.join('\n')}\n\n已经开过的单子不变；之后新发生的皮试/代煎/采血费会按新选的项目计费。`,
      '确认换编码',
      {
        type: 'warning',
        confirmButtonText: '确认更换',
        cancelButtonText: '取消',
      },
    );
  } catch {
    return;
  }

  submitting.value = true;
  try {
    // 逐角色换绑；交叉对调时顺序无关，领域侧对调编号
    for (const item of changes) {
      const targetActivityDefinitionId = preserveApiIdForRequest(item.targetId);
      if (!targetActivityDefinitionId) {
        throw new Error(`角色 ${item.roleCode} 目标主键无效`);
      }
      await rebindBuiltInActivityBusNoApi({
        roleCode: item.roleCode,
        targetActivityDefinitionId,
      });
    }
    ElMessage.success('换编码成功');
    emit('success');
    visible.value = false;
  } catch (error) {
    console.error('换编码失败:', error);
    ElMessage.error('换编码失败，请稍后重试');
    await loadBindings();
  } finally {
    submitting.value = false;
  }
}

/**
 * 关闭弹窗。
 */
function handleClose() {
  visible.value = false;
}
</script>

<template>
  <ElDialog
    v-model="visible"
    title="换编码"
    width="720px"
    destroy-on-close
    :close-on-click-modal="false"
  >
    <ElAlert
      type="info"
      :closable="false"
      show-icon
      class="mb-4"
      title="皮试、代煎、采血费是系统固定功能，需要各自对应本院目录里的一个收费项目。在下面为每项选择对应项目即可（跟换床一样：换绑到哪个项目，以后就按哪个项目走）。"
    />

    <div v-loading="loading" class="flex flex-col gap-4">
      <div
        v-for="row in bindings"
        :key="String(row.roleCode)"
        class="rounded border border-[var(--el-border-color)] px-4 py-3"
      >
        <div class="mb-1 text-[var(--el-text-color-primary)] font-medium">
          {{ row.roleLabel }}
          <span class="ml-2 text-sm text-[var(--el-text-color-regular)] font-normal">
            系统编号 {{ row.reservedBusNo }}
          </span>
        </div>
        <div class="mb-2 text-sm text-[var(--el-text-color-regular)]">
          {{ row.rolePurpose }}
        </div>
        <div class="mb-2 text-sm text-[var(--el-text-color-regular)]">
          当前对应项目：
          <span class="text-[var(--el-text-color-primary)]">
            {{ row.activityName || '尚未选择' }}
          </span>
        </div>
        <div class="mb-1 text-sm text-[var(--el-text-color-regular)]">更换为：</div>
        <ServiceCatalogSelect
          :model-value="selectedIdByRole[String(row.roleCode)] ?? null"
          :selected-label="selectedLabelByRole[String(row.roleCode)]"
          placeholder="请选择本院诊疗目录中的项目"
          class="w-full"
          @update:model-value="(val) => handleTargetIdUpdate(String(row.roleCode), val)"
          @change="(items) => handleSelectChange(String(row.roleCode), items)"
        />
      </div>
    </div>

    <template #footer>
      <ElButton @click="handleClose">取消</ElButton>
      <ElButton type="primary" :loading="submitting" @click="handleConfirm">
        确认更换
      </ElButton>
    </template>
  </ElDialog>
</template>
