/**
 * 人口学 / 病案 / 入院登记 共用字典。
 *
 * <p>病案首页纸表枚举为 UI/落库口径（如婚姻 1/2/3/4/9）；医保出站（4401 mrg_stas 等）
 * 在上报 mapper 再映射。入院登记与病案首页同码，禁止业务页另抄一份。</p>
 */

export type ChsDictOption = { label: string; value: string };

/**
 * 医疗付费方式（病案首页国标纸表 1～9）。
 * 医保 medfee_paymtd（含 90/99）仅出站映射，不进下拉。
 */
export const PAY_WAY_OPTIONS: ChsDictOption[] = [
  { label: '城镇职工基本医疗保险', value: '1' },
  { label: '城镇居民基本医疗保险', value: '2' },
  { label: '新型农村合作医疗', value: '3' },
  { label: '贫困救助', value: '4' },
  { label: '商业医疗保险', value: '5' },
  { label: '全公费', value: '6' },
  { label: '全自费', value: '7' },
  { label: '其他社会保险', value: '8' },
  { label: '其他', value: '9' },
];

/** 入院途径 adm_way */
export const ADM_WAY_OPTIONS: ChsDictOption[] = [
  { label: '急诊', value: '1' },
  { label: '门诊', value: '2' },
  { label: '其他医疗机构转入', value: '3' },
  { label: '其他', value: '9' },
];

/** 离院方式 dscg_way */
export const DSCG_WAY_OPTIONS: ChsDictOption[] = [
  { label: '医嘱离院', value: '1' },
  { label: '医嘱转院', value: '2' },
  { label: '医嘱转社区卫生服务机构/乡镇卫生院', value: '3' },
  { label: '非医嘱离院', value: '4' },
  { label: '死亡', value: '5' },
  { label: '其他', value: '9' },
];

/** 性别（病案首页纸表：1 男 / 2 女；MALE/FEMALE 仅 normalize 兼容） */
export const GENDER_OPTIONS: ChsDictOption[] = [
  { label: '男', value: '1' },
  { label: '女', value: '2' },
];

/** 国籍（常用） */
export const NTLY_OPTIONS: ChsDictOption[] = [
  { label: '中国', value: '156' },
  { label: '其他', value: '999' },
];

/** 民族 naty（01～56） */
export const NATY_OPTIONS: ChsDictOption[] = [
  { label: '汉族', value: '01' },
  { label: '蒙古族', value: '02' },
  { label: '回族', value: '03' },
  { label: '藏族', value: '04' },
  { label: '维吾尔族', value: '05' },
  { label: '苗族', value: '06' },
  { label: '彝族', value: '07' },
  { label: '壮族', value: '08' },
  { label: '布依族', value: '09' },
  { label: '朝鲜族', value: '10' },
  { label: '满族', value: '11' },
  { label: '侗族', value: '12' },
  { label: '瑶族', value: '13' },
  { label: '白族', value: '14' },
  { label: '土家族', value: '15' },
  { label: '哈尼族', value: '16' },
  { label: '哈萨克族', value: '17' },
  { label: '傣族', value: '18' },
  { label: '黎族', value: '19' },
  { label: '傈僳族', value: '20' },
  { label: '佤族', value: '21' },
  { label: '畲族', value: '22' },
  { label: '高山族', value: '23' },
  { label: '拉祜族', value: '24' },
  { label: '水族', value: '25' },
  { label: '东乡族', value: '26' },
  { label: '纳西族', value: '27' },
  { label: '景颇族', value: '28' },
  { label: '柯尔克孜族', value: '29' },
  { label: '土族', value: '30' },
  { label: '达斡尔族', value: '31' },
  { label: '仫佬族', value: '32' },
  { label: '羌族', value: '33' },
  { label: '布朗族', value: '34' },
  { label: '撒拉族', value: '35' },
  { label: '毛南族', value: '36' },
  { label: '仡佬族', value: '37' },
  { label: '锡伯族', value: '38' },
  { label: '阿昌族', value: '39' },
  { label: '普米族', value: '40' },
  { label: '塔吉克族', value: '41' },
  { label: '怒族', value: '42' },
  { label: '乌孜别克族', value: '43' },
  { label: '俄罗斯族', value: '44' },
  { label: '鄂温克族', value: '45' },
  { label: '德昂族', value: '46' },
  { label: '保安族', value: '47' },
  { label: '裕固族', value: '48' },
  { label: '京族', value: '49' },
  { label: '塔塔尔族', value: '50' },
  { label: '独龙族', value: '51' },
  { label: '鄂伦春族', value: '52' },
  { label: '赫哲族', value: '53' },
  { label: '门巴族', value: '54' },
  { label: '珞巴族', value: '55' },
  { label: '基诺族', value: '56' },
];

/** 职业 prfs */
export const PRFS_OPTIONS: ChsDictOption[] = [
  { label: '国家公务员', value: '11' },
  { label: '专业技术人员', value: '13' },
  { label: '职员', value: '17' },
  { label: '企业管理人员', value: '21' },
  { label: '工人', value: '24' },
  { label: '农民', value: '27' },
  { label: '学生', value: '31' },
  { label: '现役军人', value: '37' },
  { label: '自由职业者', value: '51' },
  { label: '个体经营者', value: '54' },
  { label: '无业人员', value: '70' },
  { label: '退（离）休人员', value: '80' },
  { label: '其他', value: '90' },
];

/**
 * 婚姻状况（病案首页国标纸表：1 未婚 / 2 已婚 / 3 丧偶 / 4 离婚 / 9 其他）。
 * 医保 mrg_stas（10/20/…）仅出站映射，不进下拉。
 */
export const MRG_STAS_OPTIONS: ChsDictOption[] = [
  { label: '未婚', value: '1' },
  { label: '已婚', value: '2' },
  { label: '丧偶', value: '3' },
  { label: '离婚', value: '4' },
  { label: '其他', value: '9' },
];

/** 与患者关系 patn_rlts / coner_rlts_code */
export const CONER_RLTS_OPTIONS: ChsDictOption[] = [
  { label: '本人', value: '01' },
  { label: '户主', value: '02' },
  { label: '配偶', value: '10' },
  { label: '夫', value: '11' },
  { label: '妻', value: '12' },
  { label: '子', value: '20' },
  { label: '独生子', value: '21' },
  { label: '长子', value: '22' },
  { label: '次子', value: '23' },
  { label: '三子', value: '24' },
  { label: '四子', value: '25' },
  { label: '五子', value: '26' },
  { label: '养子或继子', value: '27' },
  { label: '女婿', value: '28' },
  { label: '其他儿子', value: '29' },
  { label: '女', value: '30' },
  { label: '独生女', value: '31' },
  { label: '长女', value: '32' },
  { label: '次女', value: '33' },
  { label: '三女', value: '34' },
  { label: '四女', value: '35' },
  { label: '五女', value: '36' },
  { label: '养女或继女', value: '37' },
  { label: '儿媳', value: '38' },
  { label: '其他女儿', value: '39' },
  { label: '孙子、孙女、外孙子、外孙女', value: '40' },
  { label: '孙子', value: '41' },
  { label: '孙女', value: '42' },
  { label: '外孙子', value: '43' },
  { label: '外孙女', value: '44' },
  { label: '孙媳妇或外孙媳妇', value: '45' },
  { label: '孙女婿或外孙女婿', value: '46' },
  { label: '曾孙子或外曾孙子', value: '47' },
  { label: '曾孙女或外曾孙女', value: '48' },
  { label: '其他孙子、孙女、外孙子、外孙女', value: '49' },
  { label: '父母', value: '50' },
  { label: '父亲', value: '51' },
  { label: '母亲', value: '52' },
  { label: '公公', value: '53' },
  { label: '婆婆', value: '54' },
  { label: '岳父', value: '55' },
  { label: '岳母', value: '56' },
  { label: '继父或养父', value: '57' },
  { label: '继母或养母', value: '58' },
  { label: '其他父母关系', value: '59' },
  { label: '祖父母、外祖父母', value: '60' },
  { label: '祖父', value: '61' },
  { label: '祖母', value: '62' },
  { label: '外祖父', value: '63' },
  { label: '外祖母', value: '64' },
  { label: '配偶的祖父母、外祖父母', value: '65' },
  { label: '曾祖父', value: '66' },
  { label: '曾祖母', value: '67' },
  { label: '配偶的曾祖父母、外曾祖父母', value: '68' },
  { label: '其他祖父母和外祖父母关系', value: '69' },
  { label: '兄、弟、姐、妹', value: '70' },
  { label: '兄', value: '71' },
  { label: '嫂', value: '72' },
  { label: '弟', value: '73' },
  { label: '弟媳', value: '74' },
  { label: '姐姐', value: '75' },
  { label: '姐夫', value: '76' },
  { label: '妹妹', value: '77' },
  { label: '妹夫', value: '78' },
  { label: '其他兄弟姐妹', value: '79' },
  { label: '其他', value: '80' },
  { label: '伯父', value: '81' },
  { label: '伯母', value: '82' },
  { label: '叔父', value: '83' },
  { label: '婶母', value: '84' },
  { label: '舅父', value: '85' },
  { label: '舅母', value: '86' },
  { label: '姨父', value: '87' },
  { label: '姨母', value: '88' },
  { label: '姑父', value: '89' },
  { label: '姑母', value: '90' },
  { label: '堂兄弟、堂姐妹', value: '91' },
  { label: '表兄弟、表姐妹', value: '92' },
  { label: '侄子', value: '93' },
  { label: '侄女', value: '94' },
  { label: '外甥', value: '95' },
  { label: '外甥女', value: '96' },
  { label: '其他亲属', value: '97' },
  { label: '非亲属', value: '99' },
];

/**
 * ABO 血型（病案首页纸表：1A 2B 3O 4AB 5不详 6未查）。
 * 医保 blotype_abo 未查=9，出站再映。
 */
export const ABO_OPTIONS: ChsDictOption[] = [
  { label: 'A型', value: '1' },
  { label: 'B型', value: '2' },
  { label: 'O型', value: '3' },
  { label: 'AB型', value: '4' },
  { label: '不详', value: '5' },
  { label: '未查', value: '6' },
];

/** Rh 血型 blotype_rh */
export const RH_OPTIONS: ChsDictOption[] = [
  { label: 'Rh阴性', value: '1' },
  { label: 'Rh阳性', value: '2' },
  { label: '不详', value: '3' },
  { label: '未查', value: '4' },
];

/** 医保 mrg_stas / 英文枚举 → 病案首页纸表一位码 */
const LEGACY_MRG_STAS: Record<string, string> = {
  UNMARRIED: '1',
  MARRIED: '2',
  WIDOWED: '3',
  DIVORCED: '4',
  UNSPECIFIED: '9',
  '10': '1',
  '20': '2',
  '30': '3',
  '40': '4',
  '90': '9',
};

/** 遗留英文职业码 → 医保 prfs */
const LEGACY_PRFS: Record<string, string> = {
  STATE_CIVIL_SERVANT: '11',
  PROFESSIONAL: '13',
  CLERK: '17',
  BUSINESS_MANAGER: '21',
  WORKER: '24',
  FARMER: '27',
  STUDENT: '31',
  ACTIVE_MILITARY: '37',
  FREELANCER: '51',
  SELF_EMPLOYED: '54',
  UNEMPLOYED: '70',
  RETIREE: '80',
  OTHER: '90',
};

/** 遗留英文联系人关系 → 医保 patn_rlts */
const LEGACY_CONER_RLTS: Record<string, string> = {
  SELF: '01',
  HOUSEHOLDER: '02',
  SPOUSE: '10',
  HUSBAND: '11',
  WIFE: '12',
  SON: '20',
  DAUGHTER: '30',
  PARENTS: '50',
  FATHER: '51',
  MOTHER: '52',
  SIBLINGS: '70',
  OTHER_RELATIVES: '80',
  NON_RELATIVE: '99',
};

/** 遗留 ABO / 医保未查9 → 纸表码 */
const LEGACY_ABO: Record<string, string> = {
  A: '1',
  B: '2',
  O: '3',
  AB: '4',
  UNKNOWN: '5',
  UNTESTED: '6',
  '9': '6',
};

/** 医保付费码 → 纸表 1～9 */
const LEGACY_PAY_WAY: Record<string, string> = {
  '01': '1',
  '02': '2',
  '03': '3',
  '04': '4',
  '05': '5',
  '06': '6',
  '07': '7',
  '90': '2',
  '99': '9',
};

/** 遗留 Rh 英文码 → 医保 blotype_rh */
const LEGACY_RH: Record<string, string> = {
  NEGATIVE: '1',
  POSITIVE: '2',
  UNKNOWN: '3',
  UNTESTED: '4',
};

/**
 * 婚姻码归一为病案首页纸表一位码（医保 10/20/…、英文枚举 → 1/2/3/4/9）。
 *
 * @param code 原始码
 * @returns 纸表码；空输入返回空串
 */
export function normalizeMrgStasCode(code?: null | number | string): string {
  const v = String(code ?? '').trim();
  if (!v) {
    return '';
  }
  return LEGACY_MRG_STAS[v] ?? LEGACY_MRG_STAS[v.toUpperCase()] ?? v;
}

/**
 * 职业码归一为医保 prfs（含英文枚举）。
 */
export function normalizePrfsCode(code?: null | number | string): string {
  const v = String(code ?? '').trim();
  if (!v) {
    return '';
  }
  return LEGACY_PRFS[v] ?? LEGACY_PRFS[v.toUpperCase()] ?? v;
}

/**
 * 联系人关系码归一为医保 patn_rlts。
 */
export function normalizeConerRltsCode(code?: null | number | string): string {
  const v = String(code ?? '').trim();
  if (!v) {
    return '';
  }
  if (/^\d$/.test(v)) {
    return v.padStart(2, '0');
  }
  return LEGACY_CONER_RLTS[v] ?? LEGACY_CONER_RLTS[v.toUpperCase()] ?? v;
}

/**
 * ABO 血型码归一为病案首页纸表（医保未查 9 → 6）。
 *
 * @param code 原始码
 * @returns 纸表码；空输入返回空串
 */
export function normalizeAboCode(code?: null | number | string): string {
  const v = String(code ?? '').trim();
  if (!v) {
    return '';
  }
  return LEGACY_ABO[v] ?? LEGACY_ABO[v.toUpperCase()] ?? v;
}

/**
 * Rh 血型码归一为纸表 / 医保同码 blotype_rh。
 *
 * @param code 原始码
 * @returns 纸表码；空输入返回空串
 */
export function normalizeRhCode(code?: null | number | string): string {
  const v = String(code ?? '').trim();
  if (!v) {
    return '';
  }
  return LEGACY_RH[v] ?? LEGACY_RH[v.toUpperCase()] ?? v;
}

/**
 * 付费方式归一为病案首页纸表 1～9（医保 90/99、01～07 → 纸表）。
 *
 * @param code 原始码
 * @returns 纸表 1～9；空输入返回空串
 */
export function normalizePayWayCode(code?: null | number | string): string {
  const v = String(code ?? '').trim();
  if (!v) {
    return '';
  }
  return LEGACY_PAY_WAY[v] ?? v;
}

/**
 * 药物过敏归一为纸表：1 无 / 2 有（医保 0否 → 1；文案「是/有」→ 2）。
 *
 * @param code 原始码
 * @returns 纸表码；空输入返回空串
 */
export function normalizeDrugDicmCode(code?: null | number | string): string {
  const v = String(code ?? '').trim();
  if (!v) {
    return '';
  }
  // 医保否 / 文案无 → 纸表无
  if (v === '0' || v === '否' || v === '无') {
    return '1';
  }
  // 文案是/有 → 纸表有（与医保「1是」同码冲突时不自动改 1）
  if (v === '是' || v === '有') {
    return '2';
  }
  // 医保「1=是」与纸表「1=无」同码：保持原值，打开后请核对
  return v;
}

/**
 * 死亡尸检归一为纸表：1 是 / 2 否（医保 0否 → 2）。
 *
 * @param code 原始码
 * @returns 纸表码；空输入返回空串
 */
export function normalizeDieAutpCode(code?: null | number | string): string {
  const v = String(code ?? '').trim();
  if (!v) {
    return '';
  }
  // 医保否 / 文案否 → 纸表否
  if (v === '0' || v === '否') {
    return '2';
  }
  // 文案是 → 纸表是（与纸表/医保「1」同义）
  if (v === '是') {
    return '1';
  }
  return v;
}
