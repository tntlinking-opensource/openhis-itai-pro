<script setup lang="ts">
/**
 * 折扣套餐整包弹窗：一套餐名/方案下多选药诊材大类（吸收旧页勾选），可选加单项。
 * 编辑保存=停用同名 ACTIVE 后整包重建。
 */
import type {
  ChargeDiscountPackageDetail,
  ChargeDiscountPackageScopeParams,
  ChargeDiscountSchemeCode,
  DiscountCatalogOption,
} from '#/api/basic/charge-discount-config';
import type { ApiOptionItem } from '#/types/api-response';

import { computed, nextTick, reactive, ref, watch } from 'vue';

import { useVbenModal } from '@zxplat/common-ui';

import {
  ElCheckbox,
  ElCheckboxGroup,
  ElForm,
  ElFormItem,
  ElInput,
  ElInputNumber,
  ElMessage,
  ElOption,
  ElSelect,
  ElTabPane,
  ElTabs,
} from 'element-plus';

import {
  CHARGE_DISCOUNT_SCHEME,
  DISCOUNT_CATALOG_SEARCH_MODE,
  discountRateToZhe,
  getChargeDiscountPackageApi,
  isFixedAmountScheme,
  isFixedRateScheme,
  isFreeScheme,
  saveChargeDiscountPackageApi,
  searchDiscountCatalogOptionsApi,
  zheToDiscountRate,
} from '#/api/basic/charge-discount-config';
import SelectTable from '#/components/select-table.vue';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

defineOptions({ name: 'BasicChargeDiscountConfigEditDialog' });

const PRODUCT_TABLE_MEDICATION = 'med_medication_definition';
const PRODUCT_TABLE_ACTIVITY = 'wkf_activity_definition';
const PRODUCT_TABLE_DEVICE = 'adm_device_definition';

interface Props {
  visible?: boolean;
  /** 编辑时传套餐编号；新增为空 */
  busNo?: null | string;
  productTableOptions?: ApiOptionItem[];
  schemeOptions?: ApiOptionItem[];
}

const props = withDefaults(defineProps<Props>(), {
  visible: false,
  busNo: null,
  productTableOptions: () => [],
  schemeOptions: () => [],
});

const emit = defineEmits<{
  success: [];
  'update:visible': [value: boolean];
}>();

interface FormModel {
  /** 编辑时沿用，新建为空由后端发号 */
  busNo: string;
  packageName: string;
  schemeEnum: string;
  discountZhe: null | number;
  discountAmount: null | number;
  remark: string;
}

interface CatalogPanel {
  key: string;
  productTable: string;
  title: string;
  /** 大类选项 */
  categories: DiscountCatalogOption[];
  /** 已勾选大类 code */
  selectedCodes: string[];
  loading: boolean;
}

interface ProductPickRow {
  productTable: string;
  productId: string;
  label: string;
}

const formRef = ref<InstanceType<typeof ElForm>>();
const formModel = reactive<FormModel>({
  busNo: '',
  packageName: '',
  schemeEnum: CHARGE_DISCOUNT_SCHEME.FREE_RATE,
  discountZhe: null,
  discountAmount: null,
  remark: '',
});

const panels = reactive<CatalogPanel[]>([
  {
    key: 'medication',
    productTable: PRODUCT_TABLE_MEDICATION,
    title: '药品',
    categories: [],
    selectedCodes: [],
    loading: false,
  },
  {
    key: 'activity',
    productTable: PRODUCT_TABLE_ACTIVITY,
    title: '诊疗',
    categories: [],
    selectedCodes: [],
    loading: false,
  },
  {
    key: 'device',
    productTable: PRODUCT_TABLE_DEVICE,
    title: '耗材',
    categories: [],
    selectedCodes: [],
    loading: false,
  },
]);

const activeTab = ref('activity');
const productPicks = ref<ProductPickRow[]>([]);
const productTableForPick = ref(PRODUCT_TABLE_ACTIVITY);
/** 单项表格选品当前值；加入列表后清空，便于连续多选 */
const productPickValue = ref<string>('');
const detailLoading = ref(false);

/** 单项选品表列：对齐开立/医保目录表格下拉（编码/名称/规格/包装价） */
const productPickColumns = [
  { prop: 'busNo', label: '编码', width: 120 },
  { prop: 'name', label: '名称', minWidth: 180 },
  { prop: 'specText', label: '规格', minWidth: 160 },
  { prop: 'priceText', label: '包装价', width: 130 },
];

const isEditMode = computed(() => !!props.busNo?.trim());

const dialogTitle = computed(() =>
  isEditMode.value ? '编辑折扣套餐（停用后以新编号重建）' : '新增折扣套餐配置',
);

const schemeSelectOptions = computed(() =>
  (props.schemeOptions ?? []).map((o) => ({
    label: o.label ?? String(o.value ?? ''),
    value: String(o.value ?? ''),
  })),
);

const productTableSelectOptions = computed(() =>
  (props.productTableOptions ?? []).map((o) => ({
    label: o.label ?? String(o.value ?? ''),
    value: String(o.value ?? ''),
  })),
);

const showRateInput = computed(() => isFixedRateScheme(formModel.schemeEnum));
const showAmountInput = computed(() => isFixedAmountScheme(formModel.schemeEnum));
const showFreeHint = computed(() => isFreeScheme(formModel.schemeEnum));

/** 按 init 下拉刷新面板中文标题 */
function applyPanelTitles() {
  for (const panel of panels) {
    const opt = productTableSelectOptions.value.find((o) => o.value === panel.productTable);
    if (opt?.label?.trim()) {
      panel.title = opt.label.trim();
    }
  }
}

/** 加载某一目录下本院有挂项的大类（旧页能力） */
async function loadPanelCategories(panel: CatalogPanel) {
  panel.loading = true;
  try {
    const res = await searchDiscountCatalogOptionsApi({
      productTable: panel.productTable,
      searchMode: DISCOUNT_CATALOG_SEARCH_MODE.CATEGORY,
      pageNo: 1,
      pageSize: 500,
    });
    const parsed = parsePagedRowsFromApiData<DiscountCatalogOption>(res);
    panel.categories = parsed.content.filter((opt) => String(opt.value ?? '').trim());
  } catch {
    panel.categories = [];
    ElMessage.error(`加载${panel.title}大类失败`);
  } finally {
    panel.loading = false;
  }
}

/** 并行加载三块大类 */
async function loadAllCategories() {
  await Promise.all(panels.map((panel) => loadPanelCategories(panel)));
}

/** 方案切换时清空不适用的值 */
function handleSchemeChange(scheme: string) {
  formModel.schemeEnum = scheme;
  if (!isFixedRateScheme(scheme)) {
    formModel.discountZhe = null;
  }
  if (!isFixedAmountScheme(scheme)) {
    formModel.discountAmount = null;
  }
}

/** 包装价列文案：¥xx.xx/单位 */
function formatPackagePriceText(item: DiscountCatalogOption): string {
  if (item.packageUnitPrice === null || item.packageUnitPrice === undefined || item.packageUnitPrice === '') {
    return item.packageUnitText?.trim() || '—';
  }
  const price = `¥${Number(item.packageUnitPrice).toFixed(2)}`;
  const unit = item.packageUnitText?.trim();
  if (unit) {
    return `${price}/${unit}`;
  }
  return price;
}

/** 单项表格选品远程检索（与开立 SelectTable 同构） */
async function queryProductForPick(params: {
  keyword?: string;
  pageNo: number;
  pageSize: number;
  productTable?: string;
}) {
  const productTable = String(params.productTable || productTableForPick.value || '').trim();
  if (!productTable) {
    return { content: [] as DiscountCatalogOption[], totalCount: 0 };
  }
  const res = await searchDiscountCatalogOptionsApi({
    productTable,
    searchMode: DISCOUNT_CATALOG_SEARCH_MODE.ITEM,
    keyword: params.keyword?.trim() || undefined,
    pageNo: params.pageNo,
    pageSize: params.pageSize,
  });
  const parsed = parsePagedRowsFromApiData<DiscountCatalogOption>(res);
  const content = parsed.content.map((item) => {
    const id = preserveApiIdForRequest(item.id) ?? preserveApiIdForRequest(item.value) ?? '';
    const name = item.name?.trim() || item.label?.trim() || id;
    return {
      ...item,
      id,
      value: id,
      name,
      busNo: item.busNo?.trim() || '',
      specText: item.specText?.trim() || '—',
      priceText: formatPackagePriceText(item),
      label: name,
    };
  });
  return { content, totalCount: parsed.totalCount };
}

/** 点选表格行：累积加入单项覆盖，并清空选中以便继续选 */
async function handleProductBeforeClose(item: DiscountCatalogOption) {
  const id = preserveApiIdForRequest(item.value) ?? preserveApiIdForRequest(item.id);
  if (!id) {
    return false;
  }
  if (productPicks.value.some((p) => p.productId === id && p.productTable === productTableForPick.value)) {
    ElMessage.warning('该单项已添加');
    return false;
  }
  const name = item.name?.trim() || item.label?.trim() || id;
  const spec = item.specText && item.specText !== '—' ? item.specText : '';
  const label = spec ? `${name}（${spec}）` : name;
  productPicks.value.push({
    productTable: productTableForPick.value,
    productId: id,
    label,
  });
  return true;
}

/** 选中后清空输入，保持「可多选累积」 */
function handleProductPickChange() {
  void nextTick(() => {
    productPickValue.value = '';
  });
}

/** 移除已选单项 */
function removeProductPick(index: number) {
  productPicks.value.splice(index, 1);
}

/** 编辑回填：按编号拉整包 ACTIVE 行 */
async function loadPackageForEdit(busNo: string) {
  detailLoading.value = true;
  try {
    const detail = (await getChargeDiscountPackageApi({
      busNo,
      statusEnum: 'ACTIVE',
    })) as ChargeDiscountPackageDetail | undefined;
    if (!detail) {
      ElMessage.error('套餐不存在或已全部停用');
      return;
    }
    formModel.busNo = detail.busNo?.trim() || busNo;
    formModel.packageName = detail.packageName?.trim() || '';
    formModel.schemeEnum = detail.schemeEnum?.trim() || CHARGE_DISCOUNT_SCHEME.FREE_RATE;
    formModel.discountZhe = discountRateToZhe(detail.discountRate);
    formModel.discountAmount =
      detail.discountAmount === null ||
      detail.discountAmount === undefined ||
      detail.discountAmount === ''
        ? null
        : Number(detail.discountAmount);
    formModel.remark = detail.remark?.trim() || '';

    // 清空勾选后按明细回填
    for (const panel of panels) {
      panel.selectedCodes = [];
    }
    productPicks.value = [];
    for (const line of detail.lines ?? []) {
      const table = line.productTable?.trim() || '';
      const categoryCode = line.categoryCode?.trim();
      const productId = preserveApiIdForRequest(line.productId);
      if (categoryCode) {
        const panel = panels.find((p) => p.productTable === table);
        if (panel && !panel.selectedCodes.includes(categoryCode)) {
          panel.selectedCodes.push(categoryCode);
        }
        continue;
      }
      if (productId) {
        productPicks.value.push({
          productTable: table,
          productId,
          label: line.productName || productId,
        });
      }
    }
  } catch (error: unknown) {
    const err = error as { message?: string; msg?: string };
    ElMessage.error(err.msg || err.message || '加载套餐失败');
  } finally {
    detailLoading.value = false;
  }
}

/** 打开弹窗：重置或回填 */
async function resetForm() {
  applyPanelTitles();
  await loadAllCategories();
  for (const panel of panels) {
    panel.selectedCodes = [];
  }
  productPicks.value = [];
  productPickValue.value = '';
  productTableForPick.value = PRODUCT_TABLE_ACTIVITY;
  activeTab.value = 'activity';

  if (props.busNo?.trim()) {
    await loadPackageForEdit(props.busNo.trim());
  } else {
    formModel.busNo = '';
    formModel.packageName = '';
    formModel.schemeEnum = CHARGE_DISCOUNT_SCHEME.FREE_RATE;
    formModel.discountZhe = null;
    formModel.discountAmount = null;
    formModel.remark = '';
  }
  formRef.value?.clearValidate();
}

/** 组装 scopes：已勾大类 + 已选单项 */
function buildScopes(): ChargeDiscountPackageScopeParams[] {
  const scopes: ChargeDiscountPackageScopeParams[] = [];
  for (const panel of panels) {
    for (const code of panel.selectedCodes) {
      const trimmed = code?.trim();
      if (!trimmed) {
        continue;
      }
      scopes.push({
        productTable: panel.productTable,
        categoryCode: trimmed,
        productId: null,
      });
    }
  }
  for (const pick of productPicks.value) {
    scopes.push({
      productTable: pick.productTable,
      categoryCode: null,
      productId: pick.productId,
    });
  }
  return scopes;
}

/** 提交整包保存 */
async function handleSubmit() {
  try {
    await formRef.value?.validate();
  } catch {
    return;
  }

  const packageName = formModel.packageName?.trim();
  if (!packageName) {
    ElMessage.error('请填写套餐名称');
    return;
  }
  // 编辑必须带旧编号：后端停用旧包后发新号重建
  if (isEditMode.value && !formModel.busNo?.trim()) {
    ElMessage.error('缺少原套餐编号，请关闭后重新打开编辑');
    return;
  }
  const schemeEnum = formModel.schemeEnum?.trim() as ChargeDiscountSchemeCode;
  if (!schemeEnum) {
    ElMessage.error('请选择套餐方案');
    return;
  }

  let discountRate: null | number = null;
  let discountAmount: null | number = null;
  if (isFixedRateScheme(schemeEnum)) {
    if (formModel.discountZhe === null || formModel.discountZhe === undefined) {
      ElMessage.error('固定折扣须填写折扣值');
      return;
    }
    discountRate = zheToDiscountRate(formModel.discountZhe);
    if (discountRate === null) {
      ElMessage.error('折扣值须属于 (0,10] 折');
      return;
    }
  }
  if (isFixedAmountScheme(schemeEnum)) {
    if (formModel.discountAmount === null || formModel.discountAmount === undefined) {
      ElMessage.error('固定金额须填写优惠金额');
      return;
    }
    if (!(formModel.discountAmount > 0)) {
      ElMessage.error('优惠金额必须大于 0');
      return;
    }
    discountAmount = formModel.discountAmount;
  }

  const scopes = buildScopes();
  if (!scopes.length) {
    ElMessage.error('请至少勾选一个大类或添加一个单项');
    return;
  }

  modalApi.lock(true);
  try {
    await saveChargeDiscountPackageApi({
      packageName,
      busNo: formModel.busNo?.trim() || null,
      schemeEnum,
      discountRate,
      discountAmount,
      remark: formModel.remark?.trim() || null,
      replaceExisting: isEditMode.value,
      scopes,
    });
    ElMessage.success(isEditMode.value ? '已停用原套餐并整包重建' : '套餐保存成功');
    emit('success');
    modalApi.close();
  } catch (error: unknown) {
    const err = error as { message?: string; msg?: string };
    ElMessage.error(err.msg || err.message || '保存失败，请稍后重试');
  } finally {
    modalApi.unlock();
  }
}

const [Modal, modalApi] = useVbenModal({
  onOpenChange: (isOpen: boolean) => {
    emit('update:visible', isOpen);
  },
  onOpened: async () => {
    await resetForm();
  },
  onConfirm: handleSubmit,
  showCancelButton: true,
  showConfirmButton: true,
  confirmText: '确定',
  cancelText: '取消',
});

watch(
  () => props.visible,
  (visible) => {
    if (visible) {
      modalApi.open();
    } else {
      modalApi.close();
    }
  },
  { immediate: true },
);
</script>

<template>
  <Modal
    class="w-[980px]"
    :title="dialogTitle"
    :close-on-click-modal="false"
    :close-on-press-escape="false"
    :confirm-loading="detailLoading"
  >
    <ElForm
      ref="formRef"
      v-loading="detailLoading"
      :model="formModel"
      label-width="96px"
      class="charge-discount-edit-form"
    >
      <ElFormItem
        label="套餐名称"
        prop="packageName"
        :rules="[{ required: true, message: '请填写套餐名称', trigger: 'blur' }]"
      >
        <ElInput
          v-model="formModel.packageName"
          maxlength="64"
          show-word-limit
          placeholder="如：员工六折、检验折扣一百"
        />
        <div v-if="isEditMode && formModel.busNo" class="form-hint">
          原编号 {{ formModel.busNo }}（保存后停用原包并生成新编号）
        </div>
      </ElFormItem>

      <ElFormItem
        label="套餐方案"
        prop="schemeEnum"
        :rules="[{ required: true, message: '请选择套餐方案', trigger: 'change' }]"
      >
        <ElSelect
          v-model="formModel.schemeEnum"
          placeholder="固定折扣 / 自由折扣 / 固定金额 / 自由金额"
          style="width: 100%"
          @change="handleSchemeChange"
        >
          <ElOption
            v-for="item in schemeSelectOptions"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </ElSelect>
      </ElFormItem>

      <ElFormItem v-if="showRateInput" label="折扣值" required>
        <div class="zhe-field">
          <ElInputNumber
            v-model="formModel.discountZhe"
            :min="0.1"
            :max="10"
            :step="0.1"
            :precision="1"
            controls-position="right"
            placeholder="如 6 表示六折"
            style="width: 100%"
          />
          <span class="zhe-suffix">折</span>
        </div>
        <div class="form-hint">整包共用同一折率；例如 6 折 = 原价 × 0.6</div>
      </ElFormItem>

      <ElFormItem v-if="showAmountInput" label="优惠金额" required>
        <ElInputNumber
          v-model="formModel.discountAmount"
          :min="0.01"
          :step="1"
          :precision="2"
          controls-position="right"
          placeholder="写死优惠金额"
          style="width: 100%"
        />
      </ElFormItem>

      <div v-if="showFreeHint" class="form-hint free-hint">
        自由方案仅圈定可参与范围，折扣率或金额由款员收款时决定。
      </div>

      <ElFormItem label="参与范围" required>
        <div class="scope-block">
          <div class="form-hint scope-hint">
            可多选大类（药 / 诊 / 材），同一套餐名称下落多行；与旧配置页勾选能力一致。
          </div>
          <ElTabs v-model="activeTab" type="border-card" class="scope-tabs">
            <ElTabPane
              v-for="panel in panels"
              :key="panel.key"
              :label="`${panel.title}（${panel.selectedCodes.length}）`"
              :name="panel.key"
            >
              <div v-loading="panel.loading" class="category-check-grid">
                <ElCheckboxGroup v-model="panel.selectedCodes">
                  <ElCheckbox
                    v-for="opt in panel.categories"
                    :key="String(opt.value)"
                    :label="String(opt.value ?? '')"
                  >
                    {{ opt.label || opt.value }}
                    <span v-if="opt.itemCount" class="item-count">（{{ opt.itemCount }}）</span>
                  </ElCheckbox>
                </ElCheckboxGroup>
                <div v-if="!panel.loading && !panel.categories.length" class="empty-hint">
                  暂无可用大类
                </div>
              </div>
            </ElTabPane>
          </ElTabs>
        </div>
      </ElFormItem>

      <ElFormItem label="单项覆盖">
        <div class="product-pick-block">
          <div class="product-pick-row">
            <ElSelect v-model="productTableForPick" style="width: 110px">
              <ElOption
                v-for="item in productTableSelectOptions"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </ElSelect>
            <div class="product-pick-table">
              <SelectTable
                :key="productTableForPick"
                v-model="productPickValue"
                :columns="productPickColumns"
                :remote-method="queryProductForPick"
                :query="{ productTable: productTableForPick }"
                value-key="value"
                label-key="name"
                placeholder="检索并添加单项（可多选累积）"
                :panel-width="760"
                :page-size="20"
                :before-close="handleProductBeforeClose"
                @change="handleProductPickChange"
              />
            </div>
          </div>
          <div v-if="productPicks.length" class="product-pick-tags">
            <span
              v-for="(pick, idx) in productPicks"
              :key="`${pick.productTable}-${pick.productId}`"
              class="pick-tag"
            >
              {{ pick.label }}
              <button type="button" class="pick-remove" @click="removeProductPick(idx)">×</button>
            </span>
          </div>
          <div class="form-hint">单项优先于大类命中；可不选，仅用上方大类多选即可。</div>
        </div>
      </ElFormItem>

      <ElFormItem label="备注">
        <ElInput
          v-model="formModel.remark"
          type="textarea"
          :rows="2"
          maxlength="200"
          show-word-limit
          placeholder="可选"
        />
      </ElFormItem>
    </ElForm>
  </Modal>
</template>

<style scoped>
.charge-discount-edit-form {
  padding: 4px 12px 0;
  max-height: 78vh;
  overflow: auto;
}

.zhe-field {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
}

.zhe-suffix {
  flex-shrink: 0;
  color: var(--el-text-color-regular);
}

.form-hint {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.4;
  color: var(--el-text-color-secondary);
}

.free-hint {
  margin: 0 0 12px 96px;
}

.scope-block {
  width: 100%;
}

.scope-hint {
  margin-bottom: 8px;
}

.scope-tabs {
  width: 100%;
}

.category-check-grid {
  min-height: 140px;
  max-height: 260px;
  overflow: auto;
  padding: 4px 0;
}

.category-check-grid :deep(.el-checkbox) {
  display: flex;
  margin-right: 0;
  margin-bottom: 6px;
  width: 100%;
}

.item-count {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.empty-hint {
  color: var(--el-text-color-placeholder);
  font-size: 13px;
  padding: 12px 0;
}

.product-pick-block {
  width: 100%;
}

.product-pick-row {
  display: flex;
  gap: 8px;
  width: 100%;
  align-items: flex-start;
}

.product-pick-table {
  flex: 1;
  min-width: 0;
}

.product-pick-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 8px;
}

.pick-tag {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 8px;
  font-size: 12px;
  background: var(--el-fill-color-light);
  border-radius: 4px;
}

.pick-remove {
  border: none;
  background: transparent;
  cursor: pointer;
  color: var(--el-text-color-secondary);
  font-size: 14px;
  line-height: 1;
  padding: 0;
}

</style>
