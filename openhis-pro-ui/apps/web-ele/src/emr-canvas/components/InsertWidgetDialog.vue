<script setup lang="ts">
import { computed, ref, watch } from 'vue';

import { Delete, Plus } from '@element-plus/icons-vue';
import {
  ElButton,
  ElDialog,
  ElForm,
  ElFormItem,
  ElIcon,
  ElInput,
  ElMessage,
} from 'element-plus';

import { WIDGET_OPTION_PRESETS } from '#/emr-canvas/constants/widget-options';

defineOptions({ name: 'InsertWidgetDialog' });

export type InsertWidgetKind = 'text' | 'number' | 'select' | 'radio' | 'date' | 'checkbox';

export interface InsertWidgetResult {
  kind: InsertWidgetKind;
  label: string;
  placeholder: string;
  options: { code: string; label: string }[];
}

const props = withDefaults(
  defineProps<{
    modelValue: boolean;
    kind: InsertWidgetKind;
  }>(),
  {
    modelValue: false,
    kind: 'text',
  },
);

const emit = defineEmits<{
  'update:modelValue': [boolean];
  confirm: [InsertWidgetResult];
}>();

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value),
});

const label = ref('');
const placeholder = ref('');
const options = ref<{ code: string; label: string }[]>([
  { code: '', label: '' },
  { code: '', label: '' },
]);

const dialogTitle = computed(() => {
  if (props.kind === 'text') return '插入自由文本';
  if (props.kind === 'number') return '插入数字';
  if (props.kind === 'select') return '插入下拉选择';
  if (props.kind === 'radio') return '插入单选';
  if (props.kind === 'date') return '插入日期';
  return '插入复选框';
});

/** 下拉 / 单选 / 复选都走选项表；复选允许只填 1 项 */
const needOptions = computed(
  () => props.kind === 'select' || props.kind === 'radio' || props.kind === 'checkbox',
);
/** 文本/数字/下拉/日期需要占位提示；复选纸面只画选项，不占槽 */
const needPlaceholder = computed(
  () => props.kind === 'text' || props.kind === 'number' || props.kind === 'select' || props.kind === 'date',
);
/** 显示名称输入框占位：复选可空，纸面只画选项 */
const namePlaceholder = computed(() => {
  if (props.kind === 'text') return '如：主诉、现病史';
  if (props.kind === 'checkbox') return '如：既往史（可空，纸面只显示选项）';
  return '如：是否、性别、就诊日期';
});
/** 选项表下方说明：复选可勾多项，勿用手输逗号拼选项 */
const optionsHint = computed(() => {
  if (props.kind === 'checkbox') {
    return '插入后为「□ 选项」横排，可勾选多项；只填一项就是单个复选框。文书存「存储值」，纸面显示「显示名」。';
  }
  return '文书存「存储值」，纸面显示「显示名」。不要用手输逗号拼选项。';
});

/** 按控件类型回填弹窗默认值；复选与下拉一样给两行空选项 */
function resetForm() {
  if (props.kind === 'text') {
    label.value = '填写';
    placeholder.value = '请在这里填写';
    options.value = [];
    return;
  }
  if (props.kind === 'number') {
    label.value = '数字';
    placeholder.value = '请在这里填写数字';
    options.value = [];
    return;
  }
  if (props.kind === 'select') {
    label.value = '';
    placeholder.value = '请选择';
    options.value = [
      { code: '', label: '' },
      { code: '', label: '' },
    ];
    return;
  }
  if (props.kind === 'radio') {
    label.value = '';
    placeholder.value = '';
    options.value = [
      { code: '', label: '' },
      { code: '', label: '' },
    ];
    return;
  }
  if (props.kind === 'date') {
    label.value = '日期';
    placeholder.value = '请选择日期';
    options.value = [];
    return;
  }
  // 复选：默认两行空选项，可删到 1 行或继续添加
  label.value = '';
  placeholder.value = '';
  options.value = [
    { code: '', label: '' },
    { code: '', label: '' },
  ];
}

watch(
  () => [props.modelValue, props.kind] as const,
  ([open]) => {
    if (open) resetForm();
  },
);

/** 把是否/有无等预设写进选项表，空名称时带上预设名 */
function applyPreset(key: string) {
  const preset = WIDGET_OPTION_PRESETS.find((item) => item.key === key);
  if (!preset) return;
  options.value = preset.items.map((item) => ({ code: item.code, label: item.label }));
  if (!label.value.trim()) label.value = preset.name;
  if (props.kind === 'select' && (!placeholder.value.trim() || placeholder.value === '请选择')) {
    placeholder.value = `请选择${preset.name}`;
  }
}

/** 选项表末尾加一行空的存储值/显示名 */
function addOptionRow() {
  options.value.push({ code: '', label: '' });
}

/** 删掉指定选项行；只剩一行时清空内容而不是删光 */
function removeOptionRow(index: number) {
  if (options.value.length <= 1) {
    options.value[0] = { code: '', label: '' };
    return;
  }
  options.value.splice(index, 1);
}

/** 校验选项后插入；复选至少 1 项，下拉/单选至少 2 项 */
function onConfirm() {
  const name =
    label.value.trim() ||
    (props.kind === 'date' ? '日期' : props.kind === 'checkbox' ? '复选' : '填写');
  let tip = placeholder.value.trim();
  if (!tip) {
    if (props.kind === 'date') tip = '请选择日期';
    else if (props.kind === 'select') tip = '请选择';
    else if (props.kind === 'checkbox') tip = '';
    else tip = `请在这里填写${name}`;
  }

  if (needOptions.value) {
    // 存储值空则用显示名，显示名空则用存储值；两项都空的行丢掉
    const cleaned = options.value
      .map((item) => ({
        code: item.code.trim() || item.label.trim(),
        label: item.label.trim() || item.code.trim(),
      }))
      .filter((item) => item.code && item.label);
    const minCount = props.kind === 'checkbox' ? 1 : 2;
    if (cleaned.length < minCount) {
      ElMessage.warning(
        props.kind === 'checkbox' ? '请至少填写 1 个选项' : '请至少填写 2 个选项',
      );
      return;
    }
    emit('confirm', {
      kind: props.kind,
      label: name,
      placeholder: tip,
      options: cleaned,
    });
    visible.value = false;
    return;
  }

  emit('confirm', { kind: props.kind, label: name, placeholder: tip, options: [] });
  visible.value = false;
}
</script>

<template>
  <el-dialog
    v-model="visible"
    :title="dialogTitle"
    width="520px"
    destroy-on-close
    append-to-body
  >
    <el-form label-width="96px" @submit.prevent>
      <el-form-item
        :label="kind === 'text' || kind === 'number' ? '提示名称' : '显示名称'"
        :required="kind !== 'checkbox'"
      >
        <el-input
          v-model="label"
          maxlength="64"
          :placeholder="namePlaceholder"
          clearable
        />
      </el-form-item>
      <el-form-item v-if="needPlaceholder" label="占位提示">
        <el-input
          v-model="placeholder"
          maxlength="64"
          :placeholder="kind === 'text' ? '空槽灰色提示，如：请在这里填写主诉' : '未选择时的灰色提示'"
          clearable
        />
      </el-form-item>
      <template v-if="needOptions">
        <el-form-item label="快捷预设">
          <div class="presets">
            <el-button
              v-for="item in WIDGET_OPTION_PRESETS"
              :key="item.key"
              @click="applyPreset(item.key)"
            >
              {{ item.name }}
            </el-button>
          </div>
        </el-form-item>
        <el-form-item label="数据源" required>
          <div class="opt-head">
            <span>存储值</span>
            <span>显示名</span>
            <span />
          </div>
          <div v-for="(row, index) in options" :key="index" class="opt-row">
            <el-input v-model="row.code" placeholder="如 Y / M" maxlength="64" />
            <el-input v-model="row.label" placeholder="如 是 / 男" maxlength="64" />
            <el-button type="danger" link :icon="Delete" @click="removeOptionRow(index)" />
          </div>
          <el-button type="primary" link @click="addOptionRow">
            <el-icon><Plus /></el-icon>
            添加选项
          </el-button>
          <p class="hint">{{ optionsHint }}</p>
        </el-form-item>
      </template>
      <el-form-item v-else-if="kind === 'date'" label="说明">
        <p class="hint hint--solo">插入后为行内日期选择，值以 YYYY-MM-DD 写入。</p>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" @click="onConfirm">插入</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.presets {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.opt-head,
.opt-row {
  display: grid;
  grid-template-columns: 1fr 1fr 36px;
  gap: 8px;
  align-items: center;
  margin-bottom: 8px;
}

.opt-head {
  margin-bottom: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.hint {
  margin: 8px 0 0;
  width: 100%;
  font-size: 12px;
  line-height: 1.5;
  color: var(--el-text-color-secondary);
}

.hint--solo {
  margin: 0;
}
</style>
