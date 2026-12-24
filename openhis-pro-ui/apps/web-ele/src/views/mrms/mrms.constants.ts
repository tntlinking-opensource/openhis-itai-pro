import type { FormItemOption } from '@zxplat-core/table-layout-ui';

import type { CaseRecordStatusCode } from '#/api/mrms/types';

/** 人口学/医保字典全局真源（入院登记、患者、病案共用，禁止本文件再抄一份） */
export {
  ABO_OPTIONS,
  ADM_WAY_OPTIONS,
  CONER_RLTS_OPTIONS,
  DSCG_WAY_OPTIONS,
  GENDER_OPTIONS,
  MRG_STAS_OPTIONS,
  NATY_OPTIONS,
  NTLY_OPTIONS,
  PAY_WAY_OPTIONS,
  PRFS_OPTIONS,
  RH_OPTIONS,
  normalizeAboCode,
  normalizeConerRltsCode,
  normalizeDieAutpCode,
  normalizeDrugDicmCode,
  normalizeMrgStasCode,
  normalizePayWayCode,
  normalizePrfsCode,
  normalizeRhCode,
} from '#/chs/constants/demographics-dict';

/** 病案状态展示（仅归档三态；质控另开） */
export const CASE_RECORD_STATUS_OPTIONS: FormItemOption[] = [
  { label: '草稿', value: 'DRAFT' },
  { label: '待归档审批', value: 'PENDING_ARCHIVE' },
  { label: '已归档', value: 'ARCHIVED' },
];

export const CASE_RECORD_STATUS_LABEL: Record<string, string> = {
  DRAFT: '草稿',
  PENDING_ARCHIVE: '待归档审批',
  ARCHIVED: '已归档',
};

export const CASE_RECORD_STATUS_TAG: Record<string, 'danger' | 'info' | 'success' | 'warning'> = {
  DRAFT: 'info',
  PENDING_ARCHIVE: 'warning',
  ARCHIVED: 'success',
};

/** 首页诊断行类型 */
export const HOMEPAGE_DIAG_TYPES = [
  { code: 'discharge_main', label: '出院主诊断' },
  { code: 'discharge_other', label: '出院其他诊断' },
  { code: 'admission_main', label: '入院主诊断' },
  { code: 'admission_other', label: '入院其他诊断' },
  { code: 'pathology', label: '病理诊断' },
  { code: 'injury_poison', label: '损伤中毒外部原因' },
] as const;

export type HomepageDiagTypeCode = (typeof HOMEPAGE_DIAG_TYPES)[number]['code'];

/** 诊断子表分组（对齐老 EMR 入院/出院/底栏结构） */
export type HomepageDiagGroup = 'admission' | 'discharge' | 'special';

export const HOMEPAGE_DIAG_GROUP_TYPES: Record<HomepageDiagGroup, HomepageDiagTypeCode[]> = {
  admission: ['admission_main', 'admission_other'],
  discharge: ['discharge_main', 'discharge_other'],
  special: ['pathology', 'injury_poison'],
};

/** 是否上传医保（对齐老 needYbUp：1是 0否） */
export const NEED_YB_UP_OPTIONS: FormItemOption[] = [
  { label: '是', value: '1' },
  { label: '否', value: '0' },
];

/** 主手术标志（4401 main_oprn：1是 0否；界面是/否，上报原样出站） */
export const MAIN_OPRN_FLAG_OPTIONS: FormItemOption[] = [
  { label: '是', value: '1' },
  { label: '否', value: '0' },
];

/** 主要诊断治愈好转（国标附页常用；非医保命名字典） */
export const MAIN_DIAG_CURE_OPTIONS: FormItemOption[] = [
  { label: '1.治愈', value: '1' },
  { label: '2.好转', value: '2' },
  { label: '3.未愈', value: '3' },
];

/** 临床路径管理（国标中医附页；异于「实施临床路径」） */
export const CLINIC_PATH_MANAGE_OPTIONS: FormItemOption[] = [
  { label: '1.完成', value: '1' },
  { label: '2.变异', value: '2' },
  { label: '3.退出', value: '3' },
  { label: '4.未入', value: '4' },
];

/**
 * 诊断符合情况（医保 ipt_dise_inscp_code / V1.6.8）。
 * 用于首页「门诊与出院 / 入院与出院 …」等对照结论。
 */
export const DIAG_MATCH_OPTIONS: FormItemOption[] = [
  { label: '符合', value: '1' },
  { label: '不符合', value: '2' },
  { label: '诊断符合情况扩充内容', value: '3' },
  { label: '无对照', value: '9' },
];

/** 左侧锚点 / 主分块（与首页 Tab 一致） */
export const HOMEPAGE_ANCHOR_SECTIONS = [
  { id: 'sec-inpatient', label: '住院信息', section: 'basic' as const },
  { id: 'sec-diagnosis', label: '诊断记录', section: 'diagnosis' as const },
  { id: 'sec-fee', label: '费用结算', section: 'fee' as const },
  { id: 'sec-procedure', label: '手术/操作记录', section: 'procedure' as const },
  { id: 'sec-appendix', label: '病案附页', section: 'staff' as const },
];

/** 病案费用大类（对齐老 EMR_SETTLE_ITEM.SETTLE_ITEM_TYPE） */
export type HomepageFeeCategory =
  | '综合医疗服务类'
  | '诊断类'
  | '治疗类'
  | '康复类'
  | '中医类'
  | '西药类'
  | '中药类'
  | '血液和血液制品类'
  | '耗材类'
  | '其他类';

/** 病案结算类型 → 费用分项（带大类，供费用结算表按类合并展示） */
export const HOMEPAGE_FEE_ITEM_OPTIONS: {
  key: string;
  label: string;
  category: HomepageFeeCategory;
}[] = [
  { key: 'ordn_med_servfee', label: '一般医疗服务费', category: '综合医疗服务类' },
  { key: 'ordn_trt_oprt_fee', label: '一般治疗操作费', category: '综合医疗服务类' },
  { key: 'nurs_fee', label: '护理费', category: '综合医疗服务类' },
  { key: 'com_med_serv_oth_fee', label: '综合医疗服务类其他费用', category: '综合医疗服务类' },
  { key: 'palg_diag_fee', label: '病理诊断费', category: '诊断类' },
  { key: 'lab_diag_fee', label: '实验室诊断费', category: '诊断类' },
  { key: 'rdhy_diag_fee', label: '影像学诊断费', category: '诊断类' },
  { key: 'clnc_dise_fee', label: '临床诊断项目费', category: '诊断类' },
  { key: 'nsrgtrt_item_fee', label: '非手术治疗项目费', category: '治疗类' },
  { key: 'clnc_phys_trt_fee', label: '临床物理治疗费', category: '治疗类' },
  { key: 'rgtrt_trt_fee', label: '手术治疗费', category: '治疗类' },
  { key: 'anst_fee', label: '麻醉费', category: '治疗类' },
  { key: 'rgtrt_fee', label: '手术费', category: '治疗类' },
  { key: 'rhab_fee', label: '康复费', category: '康复类' },
  { key: 'tcm_trt_fee', label: '中医治疗费', category: '中医类' },
  { key: 'wm_fee', label: '西药费', category: '西药类' },
  { key: 'abtl_medn_fee', label: '抗菌药物费用', category: '西药类' },
  { key: 'tcmpat_fee', label: '中成药费', category: '中药类' },
  { key: 'tcmherb_fee', label: '中药饮片费', category: '中药类' },
  { key: 'blo_fee', label: '血费', category: '血液和血液制品类' },
  { key: 'albu_fee', label: '白蛋白类制品费', category: '血液和血液制品类' },
  { key: 'glon_fee', label: '球蛋白类制品费', category: '血液和血液制品类' },
  { key: 'clotfac_fee', label: '凝血因子类制品费', category: '血液和血液制品类' },
  { key: 'cyki_fee', label: '细胞因子类制品费', category: '血液和血液制品类' },
  { key: 'exam_dspo_matl_fee', label: '检查用一次性医用材料费', category: '耗材类' },
  { key: 'trt_dspo_matl_fee', label: '治疗用一次性医用材料费', category: '耗材类' },
  { key: 'oprn_dspo_matl_fee', label: '手术用一次性医用材料费', category: '耗材类' },
  { key: 'oth_fee', label: '其他费', category: '其他类' },
];

/** 入院病情（4401 adm_cond：1有 2临床未确定 3情况不明 4无） */
export const ADM_COND_OPTIONS: FormItemOption[] = [
  { label: '有', value: '1' },
  { label: '临床未确定', value: '2' },
  { label: '情况不明', value: '3' },
  { label: '无', value: '4' },
];

/**
 * 出院治疗结果（医保 dscg_trt_rslt_code）：
 * 1治愈 2好转 3未愈 4无效 5死亡 9其他。
 * 落库字段 outIllStatusCode；页面列名若仍写「病情」仅为遗留叫法。
 */
export const OUT_ILL_STATUS_OPTIONS: FormItemOption[] = [
  { label: '治愈', value: '1' },
  { label: '好转', value: '2' },
  { label: '未愈', value: '3' },
  { label: '无效', value: '4' },
  { label: '死亡', value: '5' },
  { label: '其他', value: '9' },
];

/**
 * 是否类（国标中医附页等：1是 2否）。
 * 医保 0/1 标志勿用本表，见 {@link YES_NO_01_OPTIONS}。
 */
export const YES_NO_12_OPTIONS: FormItemOption[] = [
  { label: '是', value: '1' },
  { label: '否', value: '2' },
];

/**
 * 是否类（医保通用 0否 1是；首页过敏/尸检勿用，见纸表 {@link DRUG_DICM_OPTIONS}/{@link DIE_AUTP_OPTIONS}）。
 */
export const YES_NO_01_OPTIONS: FormItemOption[] = [
  { label: '否', value: '0' },
  { label: '是', value: '1' },
];

/**
 * 实施临床路径（国标中医病案首页：1中医 2西医 3否；老 inpath）。
 */
export const CLINICAL_PATH_OPTIONS: FormItemOption[] = [
  { label: '中医', value: '1' },
  { label: '西医', value: '2' },
  { label: '否', value: '3' },
];

/**
 * 有无类（医保 days_rinp_flag_31 等：1无 2有）。
 */
export const NONE_HAS_OPTIONS: FormItemOption[] = [
  { label: '无', value: '1' },
  { label: '有', value: '2' },
];

/**
 * 药物过敏（病案首页纸表：1 无 / 2 有）。
 * 医保 drug_dicm 0/1 仅出站映射。
 */
export const DRUG_DICM_OPTIONS: FormItemOption[] = [
  { label: '无', value: '1' },
  { label: '有', value: '2' },
];

/**
 * 死亡患者尸检（病案首页纸表：1 是 / 2 否）。
 * 医保 die_autp 0/1 仅出站映射。
 */
export const DIE_AUTP_OPTIONS: FormItemOption[] = [
  { label: '是', value: '1' },
  { label: '否', value: '2' },
];

/** 治疗类别（医保 trt_type / V1.6.8） */
export const TRT_TYPE_OPTIONS: FormItemOption[] = [
  { label: '西医', value: '1' },
  { label: '中医', value: '2.1' },
  { label: '民族医', value: '2.2' },
  { label: '中西医', value: '3' },
];

export const MEDCAS_QLT_OPTIONS: FormItemOption[] = [
  { label: '甲', value: '1' },
  { label: '乙', value: '2' },
  { label: '丙', value: '3' },
];

/**
 * 手术切口愈合等级（医保 sinc_heal_lv_code）→ 病案纸表文案（I/甲…）。
 * 组合码单值，禁止再按「切口码/愈合码」二次拼接。
 */
export const SINC_HEAL_LV_PAPER_LABEL: Record<string, string> = {
  '0': '0类切口',
  '1': 'I/甲',
  '2': 'I/乙',
  '3': 'I/丙',
  '10': 'I/其他',
  '4': 'II/甲',
  '5': 'II/乙',
  '6': 'II/丙',
  '11': 'II/其他',
  '7': 'III/甲',
  '8': 'III/乙',
  '9': 'III/丙',
  '12': 'III/其他',
  '99': '其他',
};

/** 手术级别代码（oprn_oprt_lv_code；编辑/打印/预览均展示中文，如四级手术） */
export const OPRN_LEVEL_OPTIONS: FormItemOption[] = [
  { label: '一级手术', value: '1' },
  { label: '二级手术', value: '2' },
  { label: '三级手术', value: '3' },
  { label: '四级手术', value: '4' },
  { label: '其他等级', value: '5' },
];

/** 麻醉方法代码（anst_mtd_code）常用项，供打印/结算清单回显 */
export const ANST_MTD_OPTIONS: FormItemOption[] = [
  { label: '全身麻醉', value: '1' },
  { label: '椎管内麻醉', value: '2' },
  { label: '局部麻醉', value: '3' },
  { label: '复合麻醉', value: '4' },
  { label: '其他麻醉方法', value: '9' },
  { label: '吸入麻醉', value: '11' },
  { label: '静脉麻醉', value: '12' },
  { label: '基础麻醉', value: '13' },
  { label: '蛛网膜下腔阻滞麻醉', value: '21' },
  { label: '硬脊膜外腔阻滞麻醉', value: '22' },
  { label: '神经丛阻滞麻醉', value: '31' },
  { label: '神经节阻滞麻醉', value: '32' },
  { label: '神经阻滞麻醉', value: '33' },
  { label: '区域阻滞麻醉', value: '34' },
  { label: '局部浸润麻醉', value: '35' },
  { label: '表面麻醉', value: '36' },
  { label: '静吸复合全麻', value: '41' },
  { label: '针药复合麻醉', value: '42' },
  { label: '神经丛与硬膜外阻滞复合麻醉', value: '43' },
  { label: '全麻复合全身降温', value: '44' },
  { label: '全麻复合控制性降压', value: '45' },
];

/**
 * 解析切口愈合等级展示文案（组合码 → I/甲；同码双写取一值）。
 *
 * @param oprnIncisionCode 切口列（可与愈合同为组合码）
 * @param healGradeCode 愈合列（4401 sinc_heal_lv_code 真源）
 */
export function resolveIncisionHealDisplay(
  oprnIncisionCode?: null | string,
  healGradeCode?: null | string,
): string {
  const incision = String(oprnIncisionCode ?? '').trim();
  const heal = String(healGradeCode ?? '').trim();
  // 愈合优先；双写同码只取一次，禁止拼成 11/11
  let code = heal || incision;
  if (incision && heal && incision !== heal) {
    // 历史真分列且两侧均能映到纸表时，优先愈合侧组合码
    if (SINC_HEAL_LV_PAPER_LABEL[heal]) {
      code = heal;
    } else if (SINC_HEAL_LV_PAPER_LABEL[incision]) {
      code = incision;
    } else {
      return `${incision}/${heal}`;
    }
  }
  if (!code) {
    return '';
  }
  return SINC_HEAL_LV_PAPER_LABEL[code] ?? code;
}

/**
 * 字典 code → 展示名；未命中回落 code。
 *
 * @param options 选项
 * @param code 码
 */
export function resolveOptionLabel(
  options: FormItemOption[],
  code?: null | number | string,
): string {
  const raw = String(code ?? '').trim();
  if (!raw) {
    return '';
  }
  const hit = options.find((item) => String(item.value) === raw);
  if (hit?.label) {
    return hit.label;
  }
  return raw;
}

/** 医生可编辑状态（仅草稿；已归档修改须重新提交归档） */
export const DOCTOR_EDITABLE_STATUS: CaseRecordStatusCode[] = ['DRAFT'];

/** 归档审批页签：门诊病历、住院病历、病案首页分开审 */
export const ARCHIVE_APPROVAL_BIZ_CATEGORY_OPTIONS: FormItemOption[] = [
  { label: '门诊病历', value: 'op_document' },
  { label: '住院病历', value: 'ip_document' },
  { label: '病案首页', value: 'case_homepage' },
];

export const ARCHIVE_APPROVAL_BIZ_CATEGORY_LABEL: Record<string, string> = {
  op_document: '门诊病历',
  ip_document: '住院病历',
  case_homepage: '病案首页',
};

/** @deprecated 收案流已拆出；保留空数组避免旧引用编译失败 */
export const RECORD_ROOM_RECEIVE_STATUS: CaseRecordStatusCode[] = [];
/** @deprecated 退回流已拆出 */
export const RECORD_ROOM_RETURN_STATUS: CaseRecordStatusCode[] = [];

/**
 * 拼病案相关页签标题（前缀-姓名-住院号，缺省段省略）。
 *
 * @param prefix 业务前缀，如「结算清单」「病案详情」
 * @param patientName 患者姓名
 * @param iptNo 住院号
 */
export function buildMrmsPatientTabTitle(
  prefix: string,
  patientName?: string,
  iptNo?: string,
): string {
  const name = (patientName ?? '').trim();
  const ipt = (iptNo ?? '').trim();
  if (name && ipt) {
    return `${prefix}-${name}-${ipt}`;
  }
  if (name) {
    return `${prefix}-${name}`;
  }
  if (ipt) {
    return `${prefix}-${ipt}`;
  }
  return prefix;
}
