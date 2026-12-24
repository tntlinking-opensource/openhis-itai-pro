/**
 * 药典民族药类型（主档字段；UI 由院点 `medication-catalog-page.config` 控制）。
 *
 * <p>code 对齐国家医保药品编码子类：ZI01=藏药 / ZI02=蒙药 / ZI03=维药。
 * 医保目录带入时按医保码前缀快捷回填；落库以
 * {@code med_medication_definition.ethnic_medicine_type_code} 为准。</p>
 */

/** 民族药类型 code */
export const ETHNIC_MEDICINE_TYPE = {
  /** 藏药 */
  ZANG: 'ZI01',
  /** 蒙药 */
  MENG: 'ZI02',
  /** 维药 */
  WEI: 'ZI03',
} as const;

export type EthnicMedicineTypeCode =
  (typeof ETHNIC_MEDICINE_TYPE)[keyof typeof ETHNIC_MEDICINE_TYPE];

/** code → 展示文案（仅展示，不做逻辑判断） */
export const ETHNIC_MEDICINE_TYPE_LABEL: Record<EthnicMedicineTypeCode, string> = {
  ZI01: '藏药',
  ZI02: '蒙药',
  ZI03: '维药',
};

/** 下拉选项（value=code） */
export const ETHNIC_MEDICINE_TYPE_OPTIONS: Array<{
  label: string;
  value: EthnicMedicineTypeCode;
}> = [
  { label: ETHNIC_MEDICINE_TYPE_LABEL.ZI01, value: ETHNIC_MEDICINE_TYPE.ZANG },
  { label: ETHNIC_MEDICINE_TYPE_LABEL.ZI02, value: ETHNIC_MEDICINE_TYPE.MENG },
  { label: ETHNIC_MEDICINE_TYPE_LABEL.ZI03, value: ETHNIC_MEDICINE_TYPE.WEI },
];

/**
 * 按医保码前缀解析民族药类型（前端快捷；可手改）。
 *
 * @param ybNo 医保目录编码 / hilistCode
 * @returns ZI01/ZI02/ZI03；无法判定时 undefined
 */
export function resolveEthnicMedicineTypeFromYbNo(
  ybNo: string | undefined | null,
): EthnicMedicineTypeCode | undefined {
  const code = String(ybNo ?? '')
    .trim()
    .toUpperCase();
  if (!code) {
    return undefined;
  }
  // 子类前缀优先于大类 ZI
  if (code.startsWith(ETHNIC_MEDICINE_TYPE.ZANG)) {
    return ETHNIC_MEDICINE_TYPE.ZANG;
  }
  if (code.startsWith(ETHNIC_MEDICINE_TYPE.MENG)) {
    return ETHNIC_MEDICINE_TYPE.MENG;
  }
  if (code.startsWith(ETHNIC_MEDICINE_TYPE.WEI)) {
    return ETHNIC_MEDICINE_TYPE.WEI;
  }
  return undefined;
}

/** 列表/详情展示文案 */
export function formatEthnicMedicineTypeLabel(code: unknown): string {
  const raw = String(code ?? '').trim().toUpperCase();
  if (raw === ETHNIC_MEDICINE_TYPE.ZANG) {
    return ETHNIC_MEDICINE_TYPE_LABEL.ZI01;
  }
  if (raw === ETHNIC_MEDICINE_TYPE.MENG) {
    return ETHNIC_MEDICINE_TYPE_LABEL.ZI02;
  }
  if (raw === ETHNIC_MEDICINE_TYPE.WEI) {
    return ETHNIC_MEDICINE_TYPE_LABEL.ZI03;
  }
  return '';
}
