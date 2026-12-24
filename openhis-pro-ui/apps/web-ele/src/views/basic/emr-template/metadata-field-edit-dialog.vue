<script setup lang="ts">
import type {
  MetadataFieldChsKeyItem,
  MetadataFieldDto,
  MetadataFieldOptionItem,
} from '#/api/emr/metadata-field';

import { computed, reactive, ref, watch } from 'vue';

import {
  ElButton,
  ElDialog,
  ElForm,
  ElFormItem,
  ElInput,
  ElInputNumber,
  ElMessage,
  ElOption,
  ElSelect,
  ElSwitch,
  ElTooltip,
} from 'element-plus';

import {
  createMetadataFieldApi,
  updateMetadataFieldApi,
} from '#/api/emr/metadata-field';

import {
  findMetadataSourcePathOption,
  getMetadataSourcePathOptions,
  getMetadataValueSourceHelp,
  METADATA_CONTROL_TYPE_OPTIONS,
  METADATA_DATA_TYPE_OPTIONS,
  METADATA_FIELD_FORM_FIELD_HINTS,
  METADATA_MASK_RULE_OPTIONS,
  METADATA_VALUE_SOURCE_OPTIONS,
} from './metadata-field.constants';

/** 外挂样式：对齐 style-baseline，避免 scoped 在院点包丢失 */
import './metadata-field-edit-dialog.css';

defineOptions({ name: 'MetadataFieldEditDialog' });

const emit = defineEmits<{
  success: [];
}>();

/** 可视化选项行（保存时再转成 code/label JSON） */
interface OptionRow {
  code: string;
  label: string;
}

/** 医保键值行：手输目标键 + 选取 code/label */
interface ChsKeyRow {
  key: string;
  from: 'code' | 'label';
}

const CHS_FROM_OPTIONS = [
  { value: 'label' as const, label: '取名称' },
  { value: 'code' as const, label: '取编码' },
];

const visible = ref(false);
const dialogTitle = ref('新增元数据字段');
const saving = ref(false);
const mode = ref<'create' | 'edit'>('create');
const editingId = ref<null | string>(null);
const fieldKeyLocked = ref(false);
const optionRows = ref<OptionRow[]>([]);
const chsKeyRows = ref<ChsKeyRow[]>([]);

const form = reactive({
  fieldKey: '',
  label: '',
  dataType: 'string',
  editableDefault: true,
  isRequired: false,
  allowDelete: true,
  controlType: 'text',
  valueSource: 'PATIENT',
  sourcePath: '',
  sourceConfigJson: '',
  defaultValue: '',
  maskRule: 'NONE',
  formatPattern: '',
  sortOrder: 0,
  isEnabled: true,
  remark: '',
});

const needsOptions = computed(
  () => form.controlType === 'select' || form.controlType === 'multi_select',
);

const needsSourcePath = computed(() => {
  const s = form.valueSource;
  return ![
    'CONST',
    'MANUAL',
    'REQUEST',
    'FIELD_REF',
    'EXPR',
    'DICT',
    'READ_MODEL',
    'HTTP_API',
    'SETTING',
  ].includes(s);
});

const needsSourceConfig = computed(() =>
  ['DICT', 'READ_MODEL', 'EXPR', 'HTTP_API', 'FIELD_REF', 'SETTING'].includes(form.valueSource),
);

const sourcePathOptions = computed(() => getMetadataSourcePathOptions(form.valueSource));

const valueSourceHelp = computed(() => getMetadataValueSourceHelp(form.valueSource));

const sourcePathSelectHint = computed(() => {
  if (sourcePathOptions.value.length === 0) {
    return '当前取值来源暂无预置路径，可手动输入；需后端上下文已贡献该键才能解析出值。';
  }
  const matched = findMetadataSourcePathOption(form.valueSource, form.sourcePath);
  if (matched) {
    return matched.label;
  }
  if (form.sourcePath.trim() && !matched) {
    return '自定义路径：请确认后端已实现该键，否则将回退默认值。';
  }
  return '从列表选择路径；也可输入自定义路径（需后端支持）。';
});

watch(
  () => form.valueSource,
  (valueSource) => {
    const path = form.sourcePath.trim();
    if (!path) {
      return;
    }
    const options = getMetadataSourcePathOptions(valueSource);
    if (options.length > 0 && !options.some((o) => o.value === path)) {
      form.sourcePath = '';
    }
  },
);

watch(
  () => form.controlType,
  (controlType) => {
    if (
      (controlType === 'select' || controlType === 'multi_select') &&
      optionRows.value.length === 0
    ) {
      optionRows.value = [createEmptyOptionRow()];
    }
  },
);

function createEmptyOptionRow(): OptionRow {
  return { code: '', label: '' };
}

function createEmptyChsKeyRow(): ChsKeyRow {
  return { key: '', from: 'label' };
}

function setOptionRowsFromApi(options?: MetadataFieldOptionItem[] | null) {
  if (Array.isArray(options) && options.length > 0) {
    optionRows.value = options.map((item) => ({
      code: String(item.code ?? ''),
      label: String(item.label ?? ''),
    }));
    return;
  }
  optionRows.value = [];
}

/** API chsKeys → 手输行 */
function setChsFromApi(chsKeys?: MetadataFieldChsKeyItem[] | null) {
  if (!Array.isArray(chsKeys) || chsKeys.length === 0) {
    chsKeyRows.value = [];
    return;
  }
  chsKeyRows.value = chsKeys
    .map((item) => {
      const key = String(item.key ?? '').trim();
      if (!key) {
        return null;
      }
      return {
        key,
        from: item.from === 'code' ? ('code' as const) : ('label' as const),
      };
    })
    .filter((row): row is ChsKeyRow => row !== null);
}

function addOptionRow() {
  optionRows.value.push(createEmptyOptionRow());
}

function removeOptionRow(index: number) {
  optionRows.value.splice(index, 1);
  if (needsOptions.value && optionRows.value.length === 0) {
    optionRows.value = [createEmptyOptionRow()];
  }
}

function addChsKeyRow() {
  chsKeyRows.value.push(createEmptyChsKeyRow());
}

function removeChsKeyRow(index: number) {
  chsKeyRows.value.splice(index, 1);
}

function resetForm() {
  form.fieldKey = '';
  form.label = '';
  form.dataType = 'string';
  form.editableDefault = true;
  form.isRequired = false;
  form.allowDelete = true;
  form.controlType = 'text';
  form.valueSource = 'PATIENT';
  form.sourcePath = '';
  form.sourceConfigJson = '';
  form.defaultValue = '';
  form.maskRule = 'NONE';
  form.formatPattern = '';
  form.sortOrder = 0;
  form.isEnabled = true;
  form.remark = '';
  optionRows.value = [];
  chsKeyRows.value = [];
}

function parseSourceConfig(): Record<string, unknown> | undefined {
  const raw = form.sourceConfigJson.trim();
  if (!raw) return undefined;
  try {
    return JSON.parse(raw) as Record<string, unknown>;
  } catch {
    throw new Error('source_config 不是合法 JSON');
  }
}

/** 可视化行 → 存库用的 code/label 数组 */
function buildOptionsFromRows(): MetadataFieldOptionItem[] | undefined {
  if (!needsOptions.value) return undefined;
  const result: MetadataFieldOptionItem[] = [];
  for (const row of optionRows.value) {
    const code = row.code.trim();
    const label = row.label.trim();
    if (!code && !label) {
      continue;
    }
    if (!code || !label) {
      throw new Error('预设选项的编码与显示名需成对填写');
    }
    result.push({ code, label });
  }
  return result;
}

/** 手输行 → chsKeys；空表示不参与上报 */
function buildChsKeysFromForm(): MetadataFieldChsKeyItem[] {
  const result: MetadataFieldChsKeyItem[] = [];
  const seen = new Set<string>();
  for (const row of chsKeyRows.value) {
    const key = row.key.trim();
    if (!key) {
      continue;
    }
    if (seen.has(key)) {
      throw new Error(`医保键值重复：${key}`);
    }
    seen.add(key);
    result.push({
      key,
      from: row.from === 'code' ? 'code' : 'label',
    });
  }
  return result;
}

function openCreate() {
  mode.value = 'create';
  editingId.value = null;
  fieldKeyLocked.value = false;
  dialogTitle.value = '新增元数据字段';
  resetForm();
  visible.value = true;
}

function openEdit(row: MetadataFieldDto) {
  const id = row.id;
  if (id === undefined || id === null) {
    ElMessage.error('缺少元数据字段 ID');
    return;
  }
  mode.value = 'edit';
  editingId.value = String(id);
  fieldKeyLocked.value = true;
  dialogTitle.value = '编辑元数据字段';
  form.fieldKey = row.fieldKey ?? '';
  form.label = row.label ?? '';
  form.dataType = row.dataType ?? 'string';
  form.editableDefault = row.editableDefault !== false;
  form.isRequired = row.isRequired === true;
  form.allowDelete = row.allowDelete !== false;
  form.controlType = row.controlType ?? 'text';
  setOptionRowsFromApi(row.options);
  setChsFromApi(row.chsKeys);
  if (
    (form.controlType === 'select' || form.controlType === 'multi_select') &&
    optionRows.value.length === 0
  ) {
    optionRows.value = [createEmptyOptionRow()];
  }
  form.valueSource = row.valueSource ?? 'PATIENT';
  form.sourcePath = row.sourcePath ?? '';
  form.sourceConfigJson =
    row.sourceConfig && Object.keys(row.sourceConfig).length > 0
      ? JSON.stringify(row.sourceConfig, null, 2)
      : '';
  form.defaultValue = row.defaultValue ?? '';
  form.maskRule = row.maskRule ?? 'NONE';
  form.formatPattern = row.formatPattern ?? '';
  form.sortOrder = row.sortOrder ?? 0;
  form.isEnabled = row.isEnabled !== false;
  form.remark = row.remark ?? '';
  visible.value = true;
}

async function handleSave() {
  const fieldKey = form.fieldKey.trim();
  const label = form.label.trim();
  if (!fieldKey) {
    ElMessage.warning('请填写 fieldKey');
    return;
  }
  if (!label) {
    ElMessage.warning('请填写显示名');
    return;
  }
  if (!form.valueSource) {
    ElMessage.warning('请选择取值来源');
    return;
  }

  let sourceConfig: Record<string, unknown> | undefined;
  let options: MetadataFieldOptionItem[] | undefined;
  let chsKeys: MetadataFieldChsKeyItem[];
  try {
    sourceConfig = needsSourceConfig.value ? parseSourceConfig() : undefined;
    options = buildOptionsFromRows();
    chsKeys = buildChsKeysFromForm();
  } catch (e) {
    ElMessage.warning(e instanceof Error ? e.message : '配置无效');
    return;
  }

  saving.value = true;
  try {
    if (mode.value === 'create') {
      await createMetadataFieldApi({
        fieldKey,
        label,
        dataType: form.dataType,
        editableDefault: form.editableDefault,
        isRequired: form.isRequired,
        allowDelete: form.allowDelete,
        controlType: form.controlType,
        options,
        chsKeys,
        valueSource: form.valueSource,
        sourcePath: form.sourcePath.trim() || undefined,
        sourceConfig,
        defaultValue: form.defaultValue.trim() || undefined,
        maskRule: form.maskRule,
        formatPattern: form.formatPattern.trim() || undefined,
        sortOrder: form.sortOrder,
        isEnabled: form.isEnabled,
        remark: form.remark.trim() || undefined,
      });
      ElMessage.success('新增成功');
    } else if (editingId.value) {
      await updateMetadataFieldApi({
        id: editingId.value,
        label,
        dataType: form.dataType,
        editableDefault: form.editableDefault,
        isRequired: form.isRequired,
        allowDelete: form.allowDelete,
        controlType: form.controlType,
        options: options ?? [],
        chsKeys,
        valueSource: form.valueSource,
        sourcePath: form.sourcePath.trim() || undefined,
        sourceConfig,
        defaultValue: form.defaultValue.trim() || undefined,
        maskRule: form.maskRule,
        formatPattern: form.formatPattern.trim() || undefined,
        sortOrder: form.sortOrder,
        isEnabled: form.isEnabled,
        remark: form.remark.trim() || undefined,
      });
      ElMessage.success('保存成功');
    }
    visible.value = false;
    emit('success');
  } catch (error) {
    console.error(error);
  } finally {
    saving.value = false;
  }
}

function closeDialog() {
  visible.value = false;
}

defineExpose({
  openCreate,
  openEdit,
});
</script>

<template>
  <ElDialog
    v-model="visible"
    :title="dialogTitle"
    width="860px"
    class="metadata-field-edit-dialog"
    append-to-body
    destroy-on-close
    :close-on-click-modal="false"
    @closed="resetForm"
  >
    <ElForm
      class="metadata-field-edit-dialog__form"
      label-width="88px"
      label-position="right"
      @submit.prevent="handleSave"
    >
      <section class="metadata-field-edit-dialog__section">
        <h3 class="metadata-field-edit-dialog__section-title">基本信息</h3>
        <div class="metadata-field-edit-dialog__row">
          <ElFormItem required>
            <template #label>
              <span>
                字段键
                <ElTooltip :content="METADATA_FIELD_FORM_FIELD_HINTS.fieldKey" placement="top">
                  <span class="metadata-field-edit-dialog__help">?</span>
                </ElTooltip>
              </span>
            </template>
            <ElInput
              v-model="form.fieldKey"
              :disabled="fieldKeyLocked"
              placeholder="如 patientName"
              maxlength="64"
            />
          </ElFormItem>
          <ElFormItem label="显示名" required>
            <ElInput v-model="form.label" placeholder="如 患者姓名" maxlength="128" />
          </ElFormItem>
          <ElFormItem label="数据类型">
            <ElSelect v-model="form.dataType">
              <ElOption
                v-for="opt in METADATA_DATA_TYPE_OPTIONS"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </ElFormItem>
          <ElFormItem>
            <template #label>
              <span>
                控件类型
                <ElTooltip :content="METADATA_FIELD_FORM_FIELD_HINTS.controlType" placement="top">
                  <span class="metadata-field-edit-dialog__help">?</span>
                </ElTooltip>
              </span>
            </template>
            <ElSelect v-model="form.controlType">
              <ElOption
                v-for="opt in METADATA_CONTROL_TYPE_OPTIONS"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </ElFormItem>
        </div>
        <ElFormItem v-if="needsOptions">
          <template #label>
            <span>
              预设选项
              <ElTooltip :content="METADATA_FIELD_FORM_FIELD_HINTS.options" placement="top">
                <span class="metadata-field-edit-dialog__help">?</span>
              </ElTooltip>
            </span>
          </template>
          <div class="metadata-field-edit-dialog__stack">
            <div class="metadata-field-edit-dialog__options-scroll">
              <div
                v-for="(row, index) in optionRows"
                :key="index"
                class="metadata-field-edit-dialog__opt-row"
              >
                <ElInput v-model="row.code" placeholder="编码" maxlength="64" />
                <ElInput v-model="row.label" placeholder="显示名" maxlength="128" />
                <ElButton
                  class="metadata-field-edit-dialog__icon-btn"
                  link
                  type="danger"
                  aria-label="删除选项"
                  @click="removeOptionRow(index)"
                >
                  ×
                </ElButton>
              </div>
            </div>
            <ElButton
              class="metadata-field-edit-dialog__link-add"
              link
              type="primary"
              @click="addOptionRow"
            >
              添加选项
            </ElButton>
          </div>
        </ElFormItem>
        <ElFormItem>
          <template #label>
            <span>
              医保键值
              <ElTooltip :content="METADATA_FIELD_FORM_FIELD_HINTS.chsKeys" placement="top">
                <span class="metadata-field-edit-dialog__help">?</span>
              </ElTooltip>
            </span>
          </template>
          <div class="metadata-field-edit-dialog__stack">
            <div
              v-for="(row, index) in chsKeyRows"
              :key="index"
              class="metadata-field-edit-dialog__chs-row"
            >
              <ElInput
                v-model="row.key"
                placeholder="如 adminfo_gend"
                maxlength="128"
              />
              <ElSelect v-model="row.from">
                <ElOption
                  v-for="opt in CHS_FROM_OPTIONS"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </ElSelect>
              <ElButton
                class="metadata-field-edit-dialog__icon-btn"
                link
                type="danger"
                aria-label="删除医保键值"
                @click="removeChsKeyRow(index)"
              >
                ×
              </ElButton>
            </div>
            <ElButton
              class="metadata-field-edit-dialog__link-add"
              link
              type="primary"
              @click="addChsKeyRow"
            >
              添加医保键值
            </ElButton>
          </div>
        </ElFormItem>
      </section>

      <section class="metadata-field-edit-dialog__section">
        <h3 class="metadata-field-edit-dialog__section-title">取值与展示</h3>
        <div class="metadata-field-edit-dialog__row">
          <ElFormItem required>
            <template #label>
              <span>
                取值来源
                <ElTooltip :content="valueSourceHelp" placement="top">
                  <span class="metadata-field-edit-dialog__help">?</span>
                </ElTooltip>
              </span>
            </template>
            <ElSelect v-model="form.valueSource" filterable>
              <ElOption
                v-for="opt in METADATA_VALUE_SOURCE_OPTIONS"
                :key="opt.value"
                :label="`${opt.label}（${opt.value}）`"
                :value="opt.value"
              />
            </ElSelect>
          </ElFormItem>
          <ElFormItem v-if="needsSourcePath">
            <template #label>
              <span>
                取值路径
                <ElTooltip :content="sourcePathSelectHint" placement="top">
                  <span class="metadata-field-edit-dialog__help">?</span>
                </ElTooltip>
              </span>
            </template>
            <ElSelect
              v-model="form.sourcePath"
              filterable
              allow-create
              clearable
              default-first-option
              placeholder="如 patient.name"
            >
              <ElOption
                v-for="opt in sourcePathOptions"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </ElFormItem>
        </div>
        <ElFormItem v-if="needsSourceConfig">
          <template #label>
            <span>
              来源配置
              <ElTooltip :content="METADATA_FIELD_FORM_FIELD_HINTS.sourceConfig" placement="top">
                <span class="metadata-field-edit-dialog__help">?</span>
              </ElTooltip>
            </span>
          </template>
          <ElInput
            v-model="form.sourceConfigJson"
            type="textarea"
            :rows="2"
            placeholder='如 {"expr":"{patient.name}"}'
          />
        </ElFormItem>
        <div class="metadata-field-edit-dialog__row">
          <ElFormItem label="默认值">
            <ElInput v-model="form.defaultValue" placeholder="解析失败时使用" />
          </ElFormItem>
          <ElFormItem label="脱敏">
            <ElSelect v-model="form.maskRule">
              <ElOption
                v-for="opt in METADATA_MASK_RULE_OPTIONS"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </ElFormItem>
          <ElFormItem label="格式">
            <ElInput v-model="form.formatPattern" placeholder="yyyy-MM-dd" />
          </ElFormItem>
          <ElFormItem label="排序">
            <ElInputNumber v-model="form.sortOrder" :min="0" :max="9999" controls-position="right" />
          </ElFormItem>
        </div>
        <ElFormItem label="备注">
          <ElInput v-model="form.remark" placeholder="可选" />
        </ElFormItem>
        <ElFormItem label="开关">
          <div class="metadata-field-edit-dialog__switches">
            <label class="metadata-field-edit-dialog__switch">
              <ElSwitch v-model="form.editableDefault" />
              <ElTooltip :content="METADATA_FIELD_FORM_FIELD_HINTS.editableDefault" placement="top">
                <span>默认可编辑</span>
              </ElTooltip>
            </label>
            <label class="metadata-field-edit-dialog__switch">
              <ElSwitch v-model="form.isRequired" />
              <ElTooltip :content="METADATA_FIELD_FORM_FIELD_HINTS.isRequired" placement="top">
                <span>必填</span>
              </ElTooltip>
            </label>
            <label class="metadata-field-edit-dialog__switch">
              <ElSwitch v-model="form.allowDelete" />
              <ElTooltip :content="METADATA_FIELD_FORM_FIELD_HINTS.allowDelete" placement="top">
                <span>允许删除槽</span>
              </ElTooltip>
            </label>
            <label class="metadata-field-edit-dialog__switch">
              <ElSwitch v-model="form.isEnabled" />
              <ElTooltip :content="METADATA_FIELD_FORM_FIELD_HINTS.isEnabled" placement="top">
                <span>启用</span>
              </ElTooltip>
            </label>
          </div>
        </ElFormItem>
      </section>
    </ElForm>

    <template #footer>
      <div class="metadata-field-edit-dialog__footer">
        <ElButton @click="closeDialog">取消</ElButton>
        <ElButton type="primary" :loading="saving" @click="handleSave">保存</ElButton>
      </div>
    </template>
  </ElDialog>
</template>
