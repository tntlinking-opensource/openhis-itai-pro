/** 三大目录编辑业务码，对齐后端 CatalogEditabilityConstants
 *
 * 编辑（药/材）：先 LOCK_CLINICAL（开过）再 LOCK_INVENTORY（入库）。
 * LOCK_INVENTORY：名称/分类/业务单位/拆零/价格等不可改；临床段仍可改。
 * LOCK_CLINICAL：在入库锁基础上另锁药品性质/剂型/剂量单位（不含剂量→拆零倍数、规格）。
 * 规格 totalVolume、拆分属性、医保等级、病案结算类型、药品 doseUnitRatio、追溯码单位/倍数、
 * 诊疗业务类型 typeEnum、目录分类 categoryCode、财务 itemTypeCode、医保 ybType、
 * 耗材种类 typeCode（取药路由中间维，便于现场纠错）
 * 两种锁定态均可改（含已开立/已发药；便于现场纠错误挂类目）。
 * 医保等级/病案结算：前端 ElSelect 在 options/schema 刷新后须二次 setFieldValue 回写，
 * 否则有值无文案易被误判「入库后保存不上」；库存明细快照等级不随目录主档改写。
 * 追溯码贴码单位与倍数游离于五类业务单位，与发布/业务引用锁定无关。
 * 删除：任一锁定码均整单禁删（与编辑优先级无关）。
 */
export const CATALOG_EDITABILITY_OK = 'OK';
export const CATALOG_EDITABILITY_LOCK_CLINICAL = 'LOCK_CLINICAL';
export const CATALOG_EDITABILITY_LOCK_INVENTORY = 'LOCK_INVENTORY';

export type CatalogEditabilityCode =
  | typeof CATALOG_EDITABILITY_OK
  | typeof CATALOG_EDITABILITY_LOCK_CLINICAL
  | typeof CATALOG_EDITABILITY_LOCK_INVENTORY;

export interface CatalogEditabilityDto {
  editabilityCode?: string;
  editabilityMessage?: string;
  /** 目录售价策略下后端下发：为 true 时放开 retailPrice（与结构锁解耦） */
  salePriceEditable?: boolean;
}

/** 仅医生开立（LOCK_CLINICAL）后锁定的临床字段（doseUnitRatio / totalVolume 始终可改，不入本集合） */
const MEDICATION_CLINICAL_LOCKED_FIELDS = new Set([
  'pharmacologyCategoryCode',
  'doseFormCode',
  'doseUnitCode',
]);

/** 入库或开立后均锁定的结构/价格字段（不含临床段；规格不入本集合） */
const MEDICATION_STRUCTURE_LOCKED_FIELDS = new Set([
  'name',
  'merchandiseName',
  'busNo',
  'categoryCode',
  'typeCode',
  'ybType',
  'purchaseUnitCode',
  'splitUnitCode',
  'packageUnitCode',
  'stockUnitCode',
  'purchaseUnitRatio',
  'stockUnitRatio',
  'packageUnitRatio',
  'purchasePrice',
  'retailPrice',
  'maximumRetailPrice',
]);

/** 耗材结构/价格锁定字段（规格 totalVolume、耗材种类 typeCode 始终可改，不入本集合） */
const DEVICE_STRUCTURE_LOCKED_FIELDS = new Set([
  'name',
  'merchandiseName',
  'busNo',
  'categoryCode',
  'itemTypeCode',
  'ybType',
  'doseUnitCode',
  'doseUnitRatio',
  'purchaseUnitCode',
  'splitUnitCode',
  'packageUnitCode',
  'stockUnitCode',
  'purchaseUnitRatio',
  'stockUnitRatio',
  'packageUnitRatio',
  'purchasePrice',
  'retailPrice',
  'maximumRetailPrice',
]);

/** 开立后仍锁名称/单位/售价；目录分类/财务/医保与业务类型一样可纠错（现场误挂手术→检查）。 */
const SERVICE_STRUCTURE_LOCKED_FIELDS = new Set([
  'name',
  'busNo',
  'packageUnitCode',
  'retailPrice',
  'maximumRetailPrice',
]);

export const MEDICATION_CATALOG_LOCKABLE_FORM_FIELDS = [
  ...MEDICATION_STRUCTURE_LOCKED_FIELDS,
  ...MEDICATION_CLINICAL_LOCKED_FIELDS,
];

export const DEVICE_CATALOG_LOCKABLE_FORM_FIELDS = [...DEVICE_STRUCTURE_LOCKED_FIELDS];

export const SERVICE_CATALOG_LOCKABLE_FORM_FIELDS = [...SERVICE_STRUCTURE_LOCKED_FIELDS];

/** 是否存在业务引用导致的结构/价格锁定 */
export function isCatalogStructureLocked(editabilityCode?: string | null): boolean {
  const code = String(editabilityCode ?? CATALOG_EDITABILITY_OK)
    .trim()
    .toUpperCase();
  return code !== CATALOG_EDITABILITY_OK && code !== '';
}

/** 从详情 DTO 解析可编辑性状态 */
export function applyCatalogEditabilityFromDetail(
  detail: CatalogEditabilityDto | null | undefined,
): { code: string; message: string } {
  const raw = String(detail?.editabilityCode ?? CATALOG_EDITABILITY_OK).trim();
  const upper = raw.toUpperCase();
  let code = CATALOG_EDITABILITY_OK;
  if (upper === CATALOG_EDITABILITY_LOCK_CLINICAL) {
    code = CATALOG_EDITABILITY_LOCK_CLINICAL;
  } else if (upper === CATALOG_EDITABILITY_LOCK_INVENTORY) {
    code = CATALOG_EDITABILITY_LOCK_INVENTORY;
  }
  return {
    code,
    message: String(detail?.editabilityMessage ?? '').trim(),
  };
}

/** 是否医生开立锁定（临床段：性质/剂型/剂量单位） */
export function isCatalogClinicalLocked(editabilityCode?: string | null): boolean {
  const code = String(editabilityCode ?? CATALOG_EDITABILITY_OK)
    .trim()
    .toUpperCase();
  return code === CATALOG_EDITABILITY_LOCK_CLINICAL;
}

/** 药品目录字段是否应禁用；salePriceEditable 为 true 时不锁零售价 */
export function isMedicationCatalogFieldLocked(
  editabilityCode: string | undefined,
  fieldName: string,
  salePriceEditable?: boolean,
): boolean {
  // 目录售价策略：售价与结构锁解耦
  if (fieldName === 'retailPrice' && salePriceEditable === true) {
    return false;
  }
  if (!isCatalogStructureLocked(editabilityCode)) {
    return false;
  }
  if (MEDICATION_CLINICAL_LOCKED_FIELDS.has(fieldName)) {
    return isCatalogClinicalLocked(editabilityCode);
  }
  return MEDICATION_STRUCTURE_LOCKED_FIELDS.has(fieldName);
}

/** 器材目录字段是否应禁用；salePriceEditable 为 true 时不锁零售价 */
export function isDeviceCatalogFieldLocked(
  editabilityCode: string | undefined,
  fieldName: string,
  salePriceEditable?: boolean,
): boolean {
  // 目录售价策略：售价与结构锁解耦
  if (fieldName === 'retailPrice' && salePriceEditable === true) {
    return false;
  }
  if (!isCatalogStructureLocked(editabilityCode)) {
    return false;
  }
  return DEVICE_STRUCTURE_LOCKED_FIELDS.has(fieldName);
}

/** 诊疗目录字段是否应禁用 */
export function isServiceCatalogFieldLocked(
  editabilityCode: string | undefined,
  fieldName: string,
): boolean {
  if (!isCatalogStructureLocked(editabilityCode)) {
    return false;
  }
  return SERVICE_STRUCTURE_LOCKED_FIELDS.has(fieldName);
}

/** 合并 componentProps.disabled，用于表单 schema */
export function mergeCatalogFieldDisabled<T extends Record<string, unknown>>(
  fieldName: string,
  componentProps: T,
  isFieldLocked: (field: string) => boolean,
): T {
  if (!isFieldLocked(fieldName)) {
    return componentProps;
  }
  return { ...componentProps, disabled: true };
}

/** 批量生成 formApi.updateSchema 补丁（仅 disabled，不覆盖其它 props） */
export function buildCatalogEditabilitySchemaPatches(
  catalog: 'device' | 'medication' | 'service',
  editabilityCode: string,
  salePriceEditable?: boolean,
): Array<{ componentProps: { disabled: boolean }; fieldName: string }> {
  const fields =
    catalog === 'medication'
      ? MEDICATION_CATALOG_LOCKABLE_FORM_FIELDS
      : catalog === 'device'
        ? DEVICE_CATALOG_LOCKABLE_FORM_FIELDS
        : SERVICE_CATALOG_LOCKABLE_FORM_FIELDS;
  const isLocked =
    catalog === 'medication'
      ? (field: string) =>
          isMedicationCatalogFieldLocked(editabilityCode, field, salePriceEditable)
      : catalog === 'device'
        ? (field: string) =>
            isDeviceCatalogFieldLocked(editabilityCode, field, salePriceEditable)
        : (field: string) => isServiceCatalogFieldLocked(editabilityCode, field);
  return fields.map((fieldName) => ({
    fieldName,
    componentProps: { disabled: isLocked(fieldName) },
  }));
}
