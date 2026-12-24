import type {
  BldLineDto,
  CaseRecordDetailDto,
  CaseRecordListItemDto,
  DiagnosisLineDto,
  HomepageDto,
  IcuLineDto,
  ProcedureLineDto,
  RefreshSectionCode,
  SaveHomepageParams,
} from '#/api/mrms/types';

import type { HomepageFormModel } from './homepage-form.types';
import type { HomepageListRow } from './homepage-list.types';

import dayjs from 'dayjs';
import rawRegionData from 'province-city-china/dist/level.json';

import {
  normalizeAboCode,
  normalizeConerRltsCode,
  normalizeDieAutpCode,
  normalizeDrugDicmCode,
  normalizeMrgStasCode,
  normalizePayWayCode,
  normalizeRhCode,
} from '#/chs/constants/demographics-dict';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { calcInpatientStayDays } from '#/utils/inpatient/calc-inpatient-stay-days';

import { HOMEPAGE_FEE_AMOUNT_KEYS } from './homepage-form.types';
import { HOMEPAGE_EMPTY_DISPLAY } from './homepage.constants';

/** province-city-china level 节点 */
interface RegionLevelItem {
  code: string;
  name: string;
  children?: RegionLevelItem[];
}
/**
 * 空表单骨架（新建/回填基底）。
 *
 * <p>护理四天默认 {@code 0}（BR-MRMS-HP-INP-001：0 合法、空拒；与自动取值同口径）。</p>
 *
 * @param caseRecordId 病案主键；可空
 * @param encounterId 就诊主键；可空
 * @returns 空首页表单
 */
export function createEmptyHomepageForm(
  caseRecordId?: string,
  encounterId?: string,
): HomepageFormModel {
  return {
    caseRecordId: caseRecordId || '',
    encounterId: encounterId || '',
    medcasno: '',
    patientId: undefined,
    organizationId: '',
    payWayCode: '',
    healthCardNo: '',
    visitTimes: 1,
    psnName: '',
    gendCode: '',
    brdy: '',
    ageYear: undefined,
    ageMonth: undefined,
    certno: '',
    ntlyCode: '156',
    natyCode: '01',
    prfsCode: '',
    mrgStasCode: '',
    birplcCodes: [],
    birplcName: '',
    naplCodes: [],
    naplName: '',
    currAddrCodes: [],
    currAddrDetail: '',
    currAddrPoscode: '',
    resdAddrCodes: [],
    resdAddrDetail: '',
    resdAddrPoscode: '',
    emprAddr: '',
    emprTel: '',
    emprPoscode: '',
    psnTel: '',
    conerName: '',
    conerRltsCode: '',
    conerTel: '',
    conerAddr: '',
    clinicalPathCode: undefined,
    tcmPrepCode: undefined,
    tcmDeviceCode: undefined,
    tcmTechCode: undefined,
    syndromeNurseCode: undefined,
    iptNo: '',
    admWayCode: '',
    trtTypeCode: '',
    admCatyCode: '',
    admCatyName: '',
    admWard: '',
    admBed: '',
    admTime: '',
    dscgCatyCode: '',
    dscgCatyName: '',
    dscgWard: '',
    dscgBed: '',
    dscgTime: '',
    iptDays: undefined,
    transferDeptSummary: '',
    // 护理四天：0 合法；空会拦保存，新建默认 0
    spgaNurscareDays: 0,
    lv1NurscareDays: 0,
    scdNurscareDays: 0,
    lv3NurscareDays: 0,
    otpWmDise: '',
    wmDiseCode: '',
    otpTcmDise: '',
    tcmDiseCode: '',
    brnDamgBfadmComaDura: '',
    brnDamgAfadmComaDura: '',
    ventUsedDura: '',
    drugAllergyCode: '1',
    allergyDrugName: '',
    pathologyNo: '',
    mainDiagCureCode: '',
    rescueCount: undefined,
    rescueSuccessCount: undefined,
    clinicPathManageCode: '',
    diagMatchOpDscg: '',
    diagMatchAdmDscg: '',
    diagMatchPrePost: '',
    diagMatchClinicPath: '',
    diagMatchRadioPath: '',
    autopsyCode: '',
    aboCode: '',
    rhCode: '',
    dscgWayCode: '',
    deptDirectorName: '',
    chfdrName: '',
    atddrName: '',
    iptDrName: '',
    respNursName: '',
    trainDrName: '',
    intnDrName: '',
    codrName: '',
    medcasQltCode: '',
    qltctrlDate: '',
    qltctrlDrName: '',
    qltctrlNursName: '',
    acpMedinsName: '',
    acpCommunityName: '',
    rinp31Flag: '1',
    rinp31Purpose: '',
    diagnoses: [],
    procedures: [],
    icus: [],
    blds: [],
  };
}

/** 由出生日期与入院日估算整岁年龄 */
export function calcAgeYear(brdy?: string, admTime?: string): number | undefined {
  if (!brdy) {
    return undefined;
  }
  const birth = dayjs(brdy);
  const base = admTime ? dayjs(admTime) : dayjs();
  if (!birth.isValid() || !base.isValid()) {
    return undefined;
  }
  return Math.max(0, base.diff(birth, 'year'));
}

/**
 * 计算病案首页住院天数（即进不计出；须同时具备入出院时间）。
 * 委托全站 calcInpatientStayDays，与后端计算器同口径。
 */
export function calcIptDays(admTime?: string, dscgTime?: string): number | undefined {
  if (!admTime || !dscgTime) {
    return undefined;
  }
  return calcInpatientStayDays(admTime, dscgTime);
}

/** 将现住址详址写入 currAddr 全文列（与详址字段保持一致） */
export function syncCurrAddrText(form: HomepageFormModel) {
  const detail = form.currAddrDetail?.trim() ?? '';
  if (detail) {
    form.currAddr = detail;
  }
}

/**
 * 按省市区 code 路径拼连续中文地名（无逗号；卫统 CSD/GG、HQMS A22）。
 *
 * @param codes 级联 code
 * @returns 如「吉林省长春市南关区」；无法解析则空串
 */
export function joinRegionPlaceName(codes: string[] | undefined): string {
  if (!codes?.length) {
    return '';
  }
  const names: string[] = [];
  // 沿 codes 逐级下钻 province-city-china
  let nodes = rawRegionData as RegionLevelItem[];
  for (const code of codes) {
    const hit = nodes.find((n) => n.code === code);
    if (!hit) {
      break;
    }
    names.push(hit.name);
    nodes = hit.children ?? [];
  }
  return names.join('');
}

/**
 * 出生地/籍贯选区后写入中文地名列（与 codes 同步）。
 *
 * @param form 首页表单
 */
export function syncBirthNativePlaceNames(form: HomepageFormModel) {
  form.birplcName = joinRegionPlaceName(form.birplcCodes);
  form.naplName = joinRegionPlaceName(form.naplCodes);
}

/** HIS AdministrativeGender → 首页性别码（1男 2女） */
function normalizeHomepageGenderCode(code?: string | null): string | undefined {
  const raw = String(code ?? '').trim();
  if (!raw) {
    return undefined;
  }
  if (raw === 'MALE') {
    return '1';
  }
  if (raw === 'FEMALE') {
    return '2';
  }
  return raw;
}

/**
 * 空白码值视为未填（中医信息无系统默认值）。
 *
 * @param v 码或空
 * @return trim 后非空串；否则 undefined
 */
function emptyToUndef(v: string | undefined): string | undefined {
  if (v === undefined || v === null) {
    return undefined;
  }
  const t = String(v).trim();
  if (!t) {
    return undefined;
  }
  return t;
}

/** 金额类快照值转 number */
function moneyNum(v: unknown): number | undefined {
  if (v === null || v === undefined || v === '') {
    return undefined;
  }
  const n = Number(v);
  if (!Number.isFinite(n)) {
    return undefined;
  }
  return n;
}

/**
 * 解析省市区 codes：接口多为 string[]；列存为「码/码/码」。
 *
 * @param raw 接口值
 * @returns 级联选择器用的 code 数组
 */
function parseRegionCodes(raw: unknown): string[] {
  if (Array.isArray(raw)) {
    return raw.map((x) => String(x)).filter((x) => x.length > 0);
  }
  if (typeof raw !== 'string' || !raw.trim()) {
    return [];
  }
  return raw
    .trim()
    .split('/')
    .map((x) => x.trim())
    .filter((x) => x.length > 0);
}

/**
 * 从 HomepageDto 正式列取升列字段。
 *
 * @param homepage 首页 DTO
 * @returns 表单偏字段
 */
function pickPromotedScalarFields(homepage: HomepageDto): Partial<HomepageFormModel> {
  return {
    payWayCode: normalizePayWayCode(homepage.payWayCode),
    healthCardNo: homepage.healthCardNo,
    ageYear: homepage.ageYear,
    ageMonth: homepage.ageMonth,
    birplcCodes: parseRegionCodes(homepage.birplcCodes),
    birplcName: homepage.birplcName ?? '',
    naplCodes: parseRegionCodes(homepage.naplCodes),
    naplName: homepage.naplName ?? '',
    currAddrCodes: parseRegionCodes(homepage.currAddrCodes),
    currAddrDetail: homepage.currAddrDetail,
    currAddrPoscode: homepage.currAddrPoscode,
    resdAddrCodes: parseRegionCodes(homepage.resdAddrCodes),
    resdAddrDetail: homepage.resdAddrDetail,
    resdAddrPoscode: homepage.resdAddrPoscode,
    emprAddr: homepage.emprAddr,
    emprTel: homepage.emprTel,
    emprPoscode: homepage.emprPoscode,
    admWard: homepage.admWard,
    admBed: homepage.admBed,
    dscgWard: homepage.dscgWard,
    dscgBed: homepage.dscgBed,
    drugAllergyCode: normalizeDrugDicmCode(homepage.drugAllergyCode),
    allergyDrugName: homepage.allergyDrugName,
    pathologyNo: homepage.pathologyNo,
    mainDiagCureCode: homepage.mainDiagCureCode,
    rescueCount: homepage.rescueCount,
    rescueSuccessCount: homepage.rescueSuccessCount,
    clinicPathManageCode: homepage.clinicPathManageCode,
    diagMatchOpDscg: sanitizeDiagMatchCode(homepage.diagMatchOpDscg),
    diagMatchAdmDscg: sanitizeDiagMatchCode(homepage.diagMatchAdmDscg),
    diagMatchPrePost: sanitizeDiagMatchCode(homepage.diagMatchPrePost),
    diagMatchClinicPath: sanitizeDiagMatchCode(homepage.diagMatchClinicPath),
    diagMatchRadioPath: sanitizeDiagMatchCode(homepage.diagMatchRadioPath),
    autopsyCode: normalizeDieAutpCode(homepage.autopsyCode),
    aboCode: normalizeAboCode(homepage.aboCode),
    rhCode: normalizeRhCode(homepage.rhCode),
    trainDrName: homepage.trainDrName,
    intnDrName: homepage.intnDrName,
    // 编码员：空位默认由院点后端按参与者主键回填姓名，前端不写死中文
    codrName: homepage.codrName,
    medcasQltCode: homepage.medcasQltCode,
    qltctrlDate: homepage.qltctrlDate,
    qltctrlDrName: homepage.qltctrlDrName,
    qltctrlNursName: homepage.qltctrlNursName,
    acpMedinsName: homepage.acpMedinsName,
    acpCommunityName: homepage.acpCommunityName,
    rinp31Flag: homepage.rinp31Flag,
    rinp31Purpose: homepage.rinp31Purpose,
  };
}

/**
 * 费用快照 Map → 表单金额字段。
 *
 * @param fees 后端 fees 快照结果
 * @returns 费用偏字段
 */
function pickLiveFeeFields(fees?: Record<string, number>): Partial<HomepageFormModel> {
  if (!fees) {
    return {};
  }
  const out: Partial<HomepageFormModel> = {};
  for (const key of HOMEPAGE_FEE_AMOUNT_KEYS) {
    const raw = fees[key as string];
    if (raw === undefined || raw === null) {
      continue;
    }
    (out as Record<string, unknown>)[key as string] = moneyNum(raw);
  }
  return out;
}

/**
 * 深拷贝诊断行：Long 主键保持 string；出院 needYbUp 空值默认「是」。
 *
 * @param rows 源诊断行
 * @return 新数组（永不为 null）
 */
function cloneDiagnoses(rows?: DiagnosisLineDto[]): DiagnosisLineDto[] {
  if (!rows?.length) {
    return [];
  }
  // 诊断医生主键必须保持 string，禁止被 Number 抹平；出院上传默认「是」
  return rows.map((r) => {
    const diagType = String(r.diagTypeCode ?? '');
    const isDischarge = diagType.startsWith('discharge');
    const needYb = String(r.needYbUp ?? '').trim();
    return {
      ...r,
      id: r.id != null && r.id !== '' ? String(r.id) : r.id,
      confirmDrId:
        r.confirmDrId != null && r.confirmDrId !== '' ? String(r.confirmDrId) : r.confirmDrId,
      needYbUp: isDischarge ? needYb || '1' : needYb,
      outIllStatusCode: sanitizeDscgTrtRsltCode(r.outIllStatusCode),
    };
  });
}

function cloneProcedures(rows?: ProcedureLineDto[]): ProcedureLineDto[] {
  if (!rows?.length) {
    return [];
  }
  return rows.map((r) => ({ ...r }));
}

/** 深拷贝重症监护行（避免编辑态污染源数据） */
function cloneIcus(rows?: IcuLineDto[]): IcuLineDto[] {
  if (!rows?.length) {
    return [];
  }
  return rows.map((r) => ({ ...r }));
}

/** 深拷贝输血行（避免编辑态污染源数据） */
function cloneBlds(rows?: BldLineDto[]): BldLineDto[] {
  if (!rows?.length) {
    return [];
  }
  return rows.map((r) => ({ ...r }));
}

/**
 * 回填入院途径：仅保留 4401 合法码 1/2/3/9；
 * 丢弃误写入的入院类型码（如登记默认 6=常规）。
 */
function sanitizeAdmWayCode(code?: string): string {
  const v = (code ?? '').trim();
  if (!v) {
    return '';
  }
  if (v === '1' || v === '2' || v === '3' || v === '9') {
    return v;
  }
  return '';
}

/**
 * 诊断符合：遗留 0未做 → 医保 9无对照；3不确定保持 3（扩充内容）。
 */
function sanitizeDiagMatchCode(code?: string): string {
  const v = (code ?? '').trim();
  if (!v) {
    return '';
  }
  if (v === '0') {
    return '9';
  }
  return v;
}

/**
 * 出院治疗结果码：遗留 outIll 4死亡 → 医保 dscg_trt_rslt 5。
 * （旧下拉无「无效」，故存量 4 一律按死亡迁 5。）
 */
function sanitizeDscgTrtRsltCode(code?: string): string {
  const v = (code ?? '').trim();
  if (!v) {
    return '';
  }
  if (v === '4') {
    return '5';
  }
  return v;
}

/** 治疗类别：遗留笼统「2中医」→ 医保 2.1。 */
function sanitizeTrtTypeCode(code?: string): string {
  const v = (code ?? '').trim();
  if (!v) {
    return '';
  }
  if (v === '2') {
    return '2.1';
  }
  return v;
}

/**
 * HomepageDto → 表单模型（loadPage / 回填）。
 *
 * <p>护理四天库空时默认 {@code 0}，有汇总天数照带（BR-MRMS-HP-INP-001）。</p>
 *
 * @param homepage 首页 DTO
 * @param encounterId 就诊主键；可空
 * @returns 可编辑表单模型
 */
export function homepageToFormModel(
  homepage: HomepageDto,
  encounterId?: string,
): HomepageFormModel {
  const base = createEmptyHomepageForm(String(homepage.caseRecordId ?? ''), encounterId);
  const form: HomepageFormModel = {
    ...base,
    caseRecordId: String(homepage.caseRecordId ?? ''),
    // 主档病案号：saveHomepage 发号后回传；load 场景常再由 mergeCaseRecord 补全
    medcasno: homepage.medcasno || base.medcasno,
    encounterId: encounterId || base.encounterId,
    psnName: homepage.psnName,
    gendCode: normalizeHomepageGenderCode(homepage.gendCode),
    brdy: homepage.brdy,
    certno: homepage.certno,
    ntlyCode: homepage.ntlyCode ?? base.ntlyCode,
    natyCode: homepage.natyCode ?? base.natyCode,
    prfsCode: homepage.prfsCode,
    mrgStasCode: normalizeMrgStasCode(homepage.mrgStasCode),
    currAddr: homepage.currAddr,
    psnTel: homepage.psnTel,
    conerName: homepage.conerName,
    conerTel: homepage.conerTel,
    // 医保 patn_rlts：01/02；兼容英文枚举 / 单位数码
    conerRltsCode: normalizeConerRltsCode(homepage.conerRltsCode),
    conerAddr: homepage.conerAddr,
    trtTypeCode: sanitizeTrtTypeCode(homepage.trtTypeCode),
    // 中医信息：只认正式列
    clinicalPathCode: emptyToUndef(homepage.clinicalPathCode),
    tcmPrepCode: emptyToUndef(homepage.tcmPrepCode),
    tcmDeviceCode: emptyToUndef(homepage.tcmDeviceCode),
    tcmTechCode: emptyToUndef(homepage.tcmTechCode),
    syndromeNurseCode: emptyToUndef(homepage.syndromeNurseCode),
    // 有汇总天数照带；库空/未填默认 0（避免占位「-」过不了保存）
    spgaNurscareDays: homepage.spgaNurscareDays ?? 0,
    lv1NurscareDays: homepage.lv1NurscareDays ?? 0,
    scdNurscareDays: homepage.scdNurscareDays ?? 0,
    lv3NurscareDays: homepage.lv3NurscareDays ?? 0,
    otpWmDise: homepage.otpWmDise,
    wmDiseCode: homepage.wmDiseCode,
    otpTcmDise: homepage.otpTcmDise,
    tcmDiseCode: homepage.tcmDiseCode,
    brnDamgBfadmComaDura: homepage.brnDamgBfadmComaDura,
    brnDamgAfadmComaDura: homepage.brnDamgAfadmComaDura,
    ventUsedDura: homepage.ventUsedDura,
    iptNo: homepage.iptNo,
    admWayCode: sanitizeAdmWayCode(homepage.admWayCode),
    admCatyCode: homepage.admCatyCode,
    admCatyName: homepage.admCatyName,
    dscgCatyCode: homepage.dscgCatyCode,
    dscgCatyName: homepage.dscgCatyName,
    admTime: homepage.admTime,
    dscgTime: homepage.dscgTime,
    iptDays: homepage.iptDays,
    dscgWayCode: homepage.dscgWayCode,
    transferDeptSummary: homepage.transferDeptSummary,
    deptDirectorName: homepage.deptDirectorName,
    chfdrName: homepage.chfdrName,
    atddrName: homepage.atddrName,
    iptDrName: homepage.iptDrName,
    respNursName: homepage.respNursName,
    diagnoses: cloneDiagnoses(homepage.diagnoses),
    procedures: cloneProcedures(homepage.procedures),
    icus: cloneIcus(homepage.icus),
    blds: cloneBlds(homepage.blds),
    ...pickPromotedScalarFields(homepage),
    ...pickLiveFeeFields(homepage.fees),
  };
  if (!form.currAddrDetail && form.currAddr) {
    form.currAddrDetail = form.currAddr;
  }
  // 年龄优先用正式列；空则按出生/入院推算展示
  if (form.ageYear == null) {
    form.ageYear = calcAgeYear(form.brdy, form.admTime);
  }
  // 门急诊西医空时默认带入入院主诊断（进页即展示；已有值不覆盖）
  seedOtpWmFromAdmissionMain(form);
  return form;
}

/**
 * 门（急）诊诊断（西医）为空时，用入院主诊断名称/编码默认带入。
 *
 * <p>与后端 {@code resolveOutpatientEmergencyDiagnosis} 同口径：门急诊取自入院诊断池；
 * 前端仅补空（后端未带入或旧数据），不覆盖已落库或人工已选值。</p>
 *
 * @param form 首页表单
 */
export function seedOtpWmFromAdmissionMain(form: HomepageFormModel): void {
  const hasOtp =
    String(form.otpWmDise ?? '').trim() !== '' ||
    String(form.wmDiseCode ?? '').trim() !== '';
  // 已有门急诊西医：不覆盖
  if (hasOtp) {
    return;
  }
  const main = (form.diagnoses ?? []).find((row) => row.diagTypeCode === 'admission_main');
  if (!main) {
    return;
  }
  const name = String(main.diagName ?? '').trim();
  const code = String(main.diagCode ?? '').trim();
  // 入院主诊无名无码：无可带入
  if (!name && !code) {
    return;
  }
  form.otpWmDise = name;
  form.wmDiseCode = code;
}

/**
 * 新建诊断行默认值（出院上传缺省「是」）。
 *
 * @param diagTypeCode HomepageDiagType code
 * @param sortNo 排序号
 */
export function newDiagnosisRow(diagTypeCode: string, sortNo: number): DiagnosisLineDto {
  return {
    diagTypeCode,
    sortNo,
    diagCode: '',
    diagName: '',
    admCondCode: '',
    outIllStatusCode: '',
    confirmTime: '',
    diagRemark: '',
    confirmDrId: '',
    confirmDrName: '',
    needYbUp: diagTypeCode.startsWith('discharge') ? '1' : '',
  };
}

/**
 * 新建一条空手术行（默认非主手术；愈合等终改字段留空）。
 *
 * @param sortNo 排序号
 */
export function newProcedureRow(sortNo: number): ProcedureLineDto {
  return {
    sortNo,
    oprnOprtCode: '',
    oprnOprtName: '',
    mainOprnFlag: '0',
    oprnLevelCode: '',
    oprnIncisionCode: '',
    healGradeCode: '',
    anstWayCode: '',
    operDrName: '',
    asit1Name: '',
    asit2Name: '',
    nurseName: '',
    anstDrName: '',
    specimen: '',
    note: '',
  };
}

/** 新建重症监护行（默认 CCU + 时长 01/00/00，对齐老页） */
export function newIcuRow(sortNo: number): IcuLineDto {
  return {
    sortNo,
    scsCutdWardType: '1',
    scsCutdSumDura: '01/00/00',
  };
}

/** 新建输血行 */
export function newBldRow(sortNo: number): BldLineDto {
  return {
    sortNo,
    bldCat: '',
    bldAmt: '',
    bldUnt: 'ml',
  };
}

export function sectionToRefreshCode(section: string): RefreshSectionCode {
  const codes = sectionsToRefreshCodes(section);
  return codes[0] ?? 'basic';
}

/**
 * 章节导入 → 后端 refresh 分区列表。
 * 住院信息 UI 合并了人口学+入出院，须同时刷 basic + inpatient。
 */
export function sectionsToRefreshCodes(section: string): RefreshSectionCode[] {
  if (section === 'basic' || section === 'inpatient') {
    return ['basic', 'inpatient'];
  }
  if (
    section === 'diagnosis' ||
    section === 'procedure' ||
    section === 'staff' ||
    section === 'fee' ||
    section === 'all'
  ) {
    return [section];
  }
  return ['basic', 'inpatient'];
}

/** 主档冗余补全 */
export function mergeCaseRecordIntoFormModel(
  form: HomepageFormModel,
  detail: CaseRecordDetailDto | null | undefined,
): HomepageFormModel {
  if (!detail) {
    return form;
  }
  // 入院科室：优先保留已有（列表带入），否则用 loadPage 回填
  const organizationId =
    preserveApiIdForRequest(form.organizationId) ||
    preserveApiIdForRequest(detail.organizationId) ||
    '';
  // 就诊主键：按 caseRecordId 打开时路由常无 encounterId，须从主档回填，供麻醉室医师下拉
  const encounterId =
    preserveApiIdForRequest(form.encounterId) ||
    preserveApiIdForRequest(detail.encounterId) ||
    '';
  return {
    ...form,
    caseRecordId: form.caseRecordId || String(detail.caseRecordId ?? ''),
    medcasno: form.medcasno || detail.medcasno,
    visitTimes: form.visitTimes ?? detail.patnIptCnt,
    patientId: form.patientId || (detail.patientId ? String(detail.patientId) : undefined),
    organizationId,
    encounterId,
    // 就诊态：待出院轨预检出院主诊 + 出院时间/离院方式（开立未校对不拦）
    encounterStatusCode: form.encounterStatusCode || detail.encounterStatusCode || '',
  };
}

/**
 * 未填值展示占位（与 {@link HOMEPAGE_EMPTY_DISPLAY} 一致）。
 *
 * @param value 原始展示值
 * @returns 非空 trim 后原文，否则 `-`
 */
export function displayHomepageEmpty(value?: null | number | string): string {
  if (value == null) {
    return HOMEPAGE_EMPTY_DISPLAY;
  }
  const text = String(value).trim();
  if (!text) {
    return HOMEPAGE_EMPTY_DISPLAY;
  }
  return text;
}

/** 深拷贝表单 */
export function cloneHomepageForm(form: HomepageFormModel): HomepageFormModel {
  return {
    ...form,
    birplcCodes: [...(form.birplcCodes ?? [])],
    naplCodes: [...(form.naplCodes ?? [])],
    currAddrCodes: [...(form.currAddrCodes ?? [])],
    resdAddrCodes: [...(form.resdAddrCodes ?? [])],
    diagnoses: cloneDiagnoses(form.diagnoses),
    procedures: cloneProcedures(form.procedures),
    icus: cloneIcus(form.icus),
    blds: cloneBlds(form.blds),
  };
}

/**
 * 可清空字符串：Select 叉掉后常为 undefined/null，须落空串才能让后端清空列。
 * （null/缺省键会被后端跳过，出现「页面已空、库里仍是旧值」。）
 */
function clearableStr(value?: null | string): string {
  const text = value == null ? '' : String(value).trim();
  return text;
}

/**
 * 回写主档的人口学字段（与 HomepagePatientDemographicsSyncSupport 对齐）。
 * 未相对 baseline 变更的字段传 undefined（后端跳过），避免空壳保存挤掉款台已填。
 */
const DEMOGRAPHICS_DIRTY_KEYS = [
  'psnName',
  'gendCode',
  'brdy',
  'certno',
  'ntlyCode',
  'natyCode',
  'prfsCode',
  'mrgStasCode',
  'currAddr',
  'currAddrCodes',
  'currAddrDetail',
  'currAddrPoscode',
  'psnTel',
  'conerName',
  'conerTel',
  'conerRltsCode',
  'conerAddr',
  'birplcCodes',
  'birplcName',
  'naplCodes',
  'resdAddrCodes',
  'resdAddrDetail',
  'resdAddrPoscode',
  'emprAddr',
] as const;

/**
 * 比较标量是否相对基线变更（数组按 JSON 序列化）。
 *
 * @param current 当前值
 * @param baseline 基线值
 * @returns true 表示脏
 */
function isScalarDirty(current: unknown, baseline: unknown): boolean {
  const norm = (v: unknown): string => {
    if (v == null) {
      return '';
    }
    if (Array.isArray(v)) {
      return JSON.stringify(v);
    }
    return String(v).trim();
  };
  return norm(current) !== norm(baseline);
}

/**
 * 人口学字段：有基线且未变更 → undefined（跳过）；否则 clearableStr / 原值并记脏。
 *
 * @param form 表单
 * @param baseline 打开页基线；空则全量 clearable（旧行为）并 dirtyFields 不传
 * @param key 字段名
 * @param dirtyFields 脏字段收集
 * @returns 提交值；undefined=不传/后端跳过
 */
function demographicsFieldValue(
  form: HomepageFormModel,
  baseline: HomepageFormModel | null | undefined,
  key: (typeof DEMOGRAPHICS_DIRTY_KEYS)[number],
  dirtyFields: string[],
): string | string[] | undefined {
  const current = (form as Record<string, unknown>)[key];
  // 无基线：兼容旧调用，仍提交可清空串
  if (!baseline) {
    if (key === 'birplcCodes' || key === 'naplCodes' || key === 'currAddrCodes' || key === 'resdAddrCodes') {
      return current as string[] | undefined;
    }
    if (key === 'brdy') {
      return current as string | undefined;
    }
    return clearableStr(current as string | null | undefined);
  }
  const baseVal = (baseline as Record<string, unknown>)[key];
  // 未变更：不提交，避免空串清空库列/回写主档
  if (!isScalarDirty(current, baseVal)) {
    return undefined;
  }
  dirtyFields.push(key);
  if (key === 'birplcCodes' || key === 'naplCodes' || key === 'currAddrCodes' || key === 'resdAddrCodes') {
    return (current as string[] | undefined) ?? [];
  }
  if (key === 'brdy') {
    return (current as string | undefined) ?? undefined;
  }
  return clearableStr(current as string | null | undefined);
}

/**
 * 组装保存请求体（正式列标量直传；费用不提交）。
 *
 * <p>分章：诊断/手术等章人口学未改仍省略（不碰主档回写）。
 * 住院信息章/顶栏 all：人口学一律传当前表单回显值，避免省略后后端必填探针误报空。</p>
 *
 * @param form 表单
 * @param saveSection 保存章；默认 all（顶栏保存）
 * @param baseline 打开页后的表单快照；有则只把变更人口学记入 dirtyFields
 */
export function toSaveHomepageParams(
  form: HomepageFormModel,
  saveSection: string = 'all',
  baseline?: HomepageFormModel | null,
): SaveHomepageParams {
  syncCurrAddrText(form);
  syncBirthNativePlaceNames(form);
  const dirtyFields: string[] = [];
  const section = String(saveSection || 'all').trim() || 'all';
  // 住院信息章/顶栏：人口学须带当前表单值，否则 dirty 省略后后端探针误报「姓名不能为空」
  const inpatientSync = section === 'all' || section === 'inpatient';
  const demographicsValue = (key: (typeof DEMOGRAPHICS_DIRTY_KEYS)[number]) => {
    const omitted = demographicsFieldValue(form, baseline, key, dirtyFields);
    if (!inpatientSync) {
      return omitted;
    }
    // 仍走 demographicsFieldValue 记脏；值本身一律取当前表单（与页面所见一致）
    if (
      key === 'birplcCodes' ||
      key === 'naplCodes' ||
      key === 'currAddrCodes' ||
      key === 'resdAddrCodes'
    ) {
      return (form as Record<string, unknown>)[key] as string[] | undefined;
    }
    if (key === 'brdy') {
      return form.brdy || undefined;
    }
    return clearableStr((form as Record<string, unknown>)[key] as string | null | undefined);
  };
  const params: SaveHomepageParams = {
    caseRecordId: form.caseRecordId || undefined,
    encounterId: form.encounterId || undefined,
    saveSection: saveSection || 'all',
    psnName: demographicsValue('psnName') as string | undefined,
    gendCode: demographicsValue('gendCode') as string | undefined,
    brdy: demographicsValue('brdy') as string | undefined,
    certno: demographicsValue('certno') as string | undefined,
    ntlyCode: demographicsValue('ntlyCode') as string | undefined,
    natyCode: demographicsValue('natyCode') as string | undefined,
    prfsCode: demographicsValue('prfsCode') as string | undefined,
    mrgStasCode: demographicsValue('mrgStasCode') as string | undefined,
    currAddr: demographicsValue('currAddr') as string | undefined,
    psnTel: demographicsValue('psnTel') as string | undefined,
    conerName: demographicsValue('conerName') as string | undefined,
    conerTel: demographicsValue('conerTel') as string | undefined,
    conerRltsCode: demographicsValue('conerRltsCode') as string | undefined,
    conerAddr: demographicsValue('conerAddr') as string | undefined,
    trtTypeCode: clearableStr(form.trtTypeCode),
    clinicalPathCode: clearableStr(form.clinicalPathCode),
    tcmPrepCode: clearableStr(form.tcmPrepCode),
    tcmDeviceCode: clearableStr(form.tcmDeviceCode),
    tcmTechCode: clearableStr(form.tcmTechCode),
    syndromeNurseCode: clearableStr(form.syndromeNurseCode),
    spgaNurscareDays: form.spgaNurscareDays,
    lv1NurscareDays: form.lv1NurscareDays,
    scdNurscareDays: form.scdNurscareDays,
    lv3NurscareDays: form.lv3NurscareDays,
    otpWmDise: clearableStr(form.otpWmDise),
    wmDiseCode: clearableStr(form.wmDiseCode),
    otpTcmDise: clearableStr(form.otpTcmDise),
    tcmDiseCode: clearableStr(form.tcmDiseCode),
    brnDamgBfadmComaDura: clearableStr(form.brnDamgBfadmComaDura),
    brnDamgAfadmComaDura: clearableStr(form.brnDamgAfadmComaDura),
    ventUsedDura: clearableStr(form.ventUsedDura),
    iptNo: clearableStr(form.iptNo),
    admWayCode: clearableStr(form.admWayCode),
    admCatyCode: clearableStr(form.admCatyCode),
    admCatyName: clearableStr(form.admCatyName),
    admTime: form.admTime,
    dscgCatyCode: clearableStr(form.dscgCatyCode),
    dscgCatyName: clearableStr(form.dscgCatyName),
    dscgTime: form.dscgTime,
    iptDays: form.iptDays,
    transferDeptSummary: clearableStr(form.transferDeptSummary),
    dscgWayCode: clearableStr(form.dscgWayCode),
    deptDirectorName: clearableStr(form.deptDirectorName),
    chfdrName: clearableStr(form.chfdrName),
    atddrName: clearableStr(form.atddrName),
    iptDrName: clearableStr(form.iptDrName),
    respNursName: clearableStr(form.respNursName),
    payWayCode: clearableStr(form.payWayCode),
    healthCardNo: clearableStr(form.healthCardNo),
    ageYear: form.ageYear,
    ageMonth: form.ageMonth,
    birplcCodes: demographicsValue('birplcCodes') as string[] | undefined,
    birplcName: demographicsValue('birplcName') as string | undefined,
    naplCodes: demographicsValue('naplCodes') as string[] | undefined,
    naplName: clearableStr(form.naplName),
    currAddrCodes: demographicsValue('currAddrCodes') as string[] | undefined,
    currAddrDetail: demographicsValue('currAddrDetail') as string | undefined,
    currAddrPoscode: demographicsValue('currAddrPoscode') as string | undefined,
    resdAddrCodes: demographicsValue('resdAddrCodes') as string[] | undefined,
    resdAddrDetail: demographicsValue('resdAddrDetail') as string | undefined,
    resdAddrPoscode: demographicsValue('resdAddrPoscode') as string | undefined,
    emprAddr: demographicsValue('emprAddr') as string | undefined,
    emprTel: clearableStr(form.emprTel),
    emprPoscode: clearableStr(form.emprPoscode),
    admWard: clearableStr(form.admWard),
    admBed: clearableStr(form.admBed),
    dscgWard: clearableStr(form.dscgWard),
    dscgBed: clearableStr(form.dscgBed),
    drugAllergyCode: clearableStr(form.drugAllergyCode),
    allergyDrugName: clearableStr(form.allergyDrugName),
    pathologyNo: clearableStr(form.pathologyNo),
    mainDiagCureCode: clearableStr(form.mainDiagCureCode),
    rescueCount: form.rescueCount,
    rescueSuccessCount: form.rescueSuccessCount,
    clinicPathManageCode: clearableStr(form.clinicPathManageCode),
    diagMatchOpDscg: clearableStr(form.diagMatchOpDscg),
    diagMatchAdmDscg: clearableStr(form.diagMatchAdmDscg),
    diagMatchPrePost: clearableStr(form.diagMatchPrePost),
    diagMatchClinicPath: clearableStr(form.diagMatchClinicPath),
    diagMatchRadioPath: clearableStr(form.diagMatchRadioPath),
    autopsyCode: clearableStr(form.autopsyCode),
    aboCode: clearableStr(form.aboCode),
    rhCode: clearableStr(form.rhCode),
    trainDrName: clearableStr(form.trainDrName),
    intnDrName: clearableStr(form.intnDrName),
    codrName: clearableStr(form.codrName),
    medcasQltCode: clearableStr(form.medcasQltCode),
    qltctrlDate: form.qltctrlDate,
    qltctrlDrName: clearableStr(form.qltctrlDrName),
    qltctrlNursName: clearableStr(form.qltctrlNursName),
    acpMedinsName: clearableStr(form.acpMedinsName),
    acpCommunityName: clearableStr(form.acpCommunityName),
    rinp31Flag: clearableStr(form.rinp31Flag),
    rinp31Purpose: clearableStr(form.rinp31Purpose),
    diagnoses: form.diagnoses,
    procedures: form.procedures,
    icus: form.icus,
    blds: form.blds,
  };
  // 仅住院信息章/顶栏 all 才带 dirtyFields 回写主档；其它章不碰人口学同步
  if (baseline && inpatientSync) {
    params.dirtyFields = dirtyFields;
  }
  return params;
}

/** 后端 chs_upload_status_code → 列表展示 code（空=none；其余对齐 ChsUploadStatus） */
function mapHomepageUploadStatus(chs?: string | null): string {
  if (!chs) {
    return 'none';
  }
  if (chs === 'success' || chs === 'failed' || chs === 'pending' || chs === 'skipped') {
    return chs;
  }
  return 'none';
}

/**
 * 后端 settle_upload_status_code（0/1/2）→ 列表展示 code。
 * 空或「0」归一为 none，便于 Tag/文案统一。
 */
function mapSettleUploadStatus(raw?: string | null): string {
  if (!raw || raw === '0') {
    return 'none';
  }
  if (raw === '1' || raw === '2' || raw === 'failed') {
    return raw;
  }
  return 'none';
}

/** CaseRecordListItemDto → 列表行视图 */
export function mapListItemToRow(item: CaseRecordListItemDto): HomepageListRow {
  const encounterId = String(item.encounterId ?? '');
  const caseRecordId = item.caseRecordId ? String(item.caseRecordId) : undefined;
  const discharged = item.dscgTime ? '1' : '0';
  return {
    id: caseRecordId || encounterId,
    encounterId,
    caseRecordId,
    patientId: preserveApiIdForRequest(item.patientId),
    patientName: item.psnName ?? '',
    genderEnum: item.gendCode?.trim() || undefined,
    ageText: item.ageText?.trim() || undefined,
    bedName: item.bedName?.trim() || undefined,
    wardName: item.wardName?.trim() || undefined,
    wardId: preserveApiIdForRequest(item.wardId),
    iptNo: item.iptNo ?? '',
    medcasno: item.medcasno ?? '',
    certno: item.certno,
    psnNo: item.psnNo?.trim() || undefined,
    setlId: item.setlId?.trim() || undefined,
    contractBusNo: item.contractBusNo?.trim() || undefined,
    setlYm: item.setlYm?.trim() || undefined,
    admDeptName: item.admCatyName || item.dscgCatyName,
    organizationId: preserveApiIdForRequest(item.organizationId),
    insuranceTypeText: item.insuranceTypeText?.trim() || undefined,
    admTime: item.admTime,
    dscgTime: item.dscgTime,
    // 入院/出院诊断分列：与入出院明细报表同口径，禁止互抄
    admissionDiagnosisText: item.admissionDiagName,
    dischargeDiagnosisText: item.mainDiagName,
    dischargedCode: discharged,
    settledCode: item.settledCode === '1' ? '1' : '0',
    homepageUploadStatusCode: mapHomepageUploadStatus(item.chsUploadStatusCode),
    settleUploadStatusCode: mapSettleUploadStatus(item.settleUploadStatusCode),
    orderUploadStatusCode: item.orderUploadStatusCode || 'none',
    statusCode: item.statusCode,
    clinicalArchived: item.clinicalArchived === true,
  };
}
