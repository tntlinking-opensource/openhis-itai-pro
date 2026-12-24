/**
 * 病案首页必填预检（与后端 CaseRecordHomepage 对齐）。
 *
 * <p>分章保存：诊断章只校诊断、手术章只校手术、住院信息/附页/重症/输血不校诊断手术。
 * 顶栏「保存」=诊断+手术。提交归档：另加 Wave1 身份/入出院/离院/医师等全量必填。
 * 入院/出院已填行须确诊时间（病理/损伤不校；对齐 BR-MRMS-HP-FILL-005）。
 * 出院时间/离院方式：仅出院医嘱已校对进入待出院轨后保存才拦；开立未校对不拦（BR-MRMS-HP-INP-001）。</p>
 */
import type { DiagnosisLineDto, ProcedureLineDto } from '#/api/mrms/types';

import type { HomepageFormModel } from './homepage-form.types';

/** 待出院/已出院轨就诊态：保存即须出院主诊断（与 MrmsConstants.ENCOUNTER_STATUSES_REQUIRE_DISCHARGE_DIAG 同码） */
const ENCOUNTER_STATUSES_REQUIRE_DISCHARGE_DIAG = new Set([
  'ON_HOLD',
  'PENDING',
  'COMPLETED',
  'DISCHARGED',
]);

const DIAG_ADMISSION_MAIN = 'admission_main';
const DIAG_ADMISSION_OTHER = 'admission_other';
const DIAG_DISCHARGE_MAIN = 'discharge_main';
const DIAG_DISCHARGE_OTHER = 'discharge_other';
const DIAG_PATHOLOGY = 'pathology';
const DIAG_INJURY = 'injury_poison';

/** 保存章：与后端 SaveHomepageRequest.saveSection 同码 */
export type HomepageSaveSection =
  | 'all'
  | 'appendix'
  | 'bld'
  | 'diagnosis'
  | 'icu'
  | 'inpatient'
  | 'procedure'
  | 'staff';

/**
 * 空白归一：trim 后空串视为未填。
 *
 * @param value 任意字符串
 */
function trimToNull(value?: null | string): null | string {
  const raw = String(value ?? '').trim();
  if (!raw) {
    return null;
  }
  return raw;
}

/**
 * 诊断行是否已填编码或名称。
 *
 * @param row 诊断行
 */
function isFilledDiagnosis(row: DiagnosisLineDto | null | undefined): boolean {
  if (!row) {
    return false;
  }
  return trimToNull(row.diagCode) !== null || trimToNull(row.diagName) !== null;
}

/**
 * 手术行是否已填术式。
 *
 * @param row 手术行
 */
function isFilledProcedure(row: ProcedureLineDto | null | undefined): boolean {
  if (!row) {
    return false;
  }
  return trimToNull(row.oprnOprtCode) !== null || trimToNull(row.oprnOprtName) !== null;
}

/**
 * 追加诊断业务必填错误（门急诊/成对/病情/病理损伤/出院主诊）。
 *
 * <p>有出院其他诊断却无主诊时，全量保存与诊断章保存均提示（不依赖就诊态）。
 * 西医院（{@code tcmInfoEnabled=false}）：强制门急诊西医；中医院：西医/中医至少一项。</p>
 *
 * @param form 表单
 * @param errors 错误收集
 * @param requireDischargeMain 是否强制出院主诊（待出院/已出院轨或提交归档）
 * @param tcmInfoEnabled 医院是否中医信息段（与 loadPage.tcmInfoEnabled 同口径）
 */
function appendDiagnosisFillErrors(
  form: HomepageFormModel,
  errors: string[],
  requireDischargeMain: boolean,
  tcmInfoEnabled = true,
): void {
  const hasWm =
    trimToNull(form.otpWmDise) !== null || trimToNull(form.wmDiseCode) !== null;
  const hasTcm =
    trimToNull(form.otpTcmDise) !== null || trimToNull(form.tcmDiseCode) !== null;
  // 西医院：中医信息段关闭，门急诊须填西医
  if (!tcmInfoEnabled) {
    if (!hasWm) {
      errors.push('门（急）诊诊断（西医）不能为空');
    }
  } else if (!hasWm && !hasTcm) {
    // 中医院：西医/中医至少一项
    errors.push('门（急）诊诊断西医、中医至少填写一项');
  }

  const diagnoses = form.diagnoses ?? [];
  let admissionIndex = 0;
  let dischargeIndex = 0;
  let pathologyIndex = 0;
  let hasDischargeMainCode = false;
  let hasDischargeOtherFilled = false;
  let mainDischargeFlagCount = 0;

  for (const row of diagnoses) {
    if (!isFilledDiagnosis(row)) {
      continue;
    }
    const type = trimToNull(row.diagTypeCode);
    const isAdmission = type === DIAG_ADMISSION_MAIN || type === DIAG_ADMISSION_OTHER;
    const isDischarge = type === DIAG_DISCHARGE_MAIN || type === DIAG_DISCHARGE_OTHER;

    // 入院/出院：编码与名称成对；有内容则确诊时间必填（UI 有确诊列）
    if (isAdmission || isDischarge) {
      let label: string;
      if (isAdmission) {
        admissionIndex += 1;
        label = `入院诊断第${admissionIndex}行`;
      } else {
        dischargeIndex += 1;
        label = `出院诊断第${dischargeIndex}行`;
      }
      if (trimToNull(row.diagCode) === null) {
        errors.push(`${label}诊断编码不能为空`);
      }
      if (trimToNull(row.diagName) === null) {
        errors.push(`${label}诊断名称不能为空`);
      }
      if (trimToNull(row.confirmTime) === null) {
        errors.push(`${label}确诊时间不能为空`);
      }
    }

    // 出院行：入院病情 + 病情(转归)
    if (isDischarge) {
      if (trimToNull(row.admCondCode) === null) {
        errors.push(`出院诊断第${dischargeIndex}行入院病情不能为空`);
      }
      if (trimToNull(row.outIllStatusCode) === null) {
        errors.push(`出院诊断第${dischargeIndex}行病情不能为空`);
      }
      if (type === DIAG_DISCHARGE_MAIN && trimToNull(row.diagCode) !== null) {
        hasDischargeMainCode = true;
      }
      if (type === DIAG_DISCHARGE_OTHER) {
        hasDischargeOtherFilled = true;
      }
      if (type === DIAG_DISCHARGE_MAIN && String(row.maindiagFlag ?? '') === '1') {
        mainDischargeFlagCount += 1;
      }
    }

    // 病理：编码非必填（自由文本可无码）；仅有编码时名称必填
    if (type === DIAG_PATHOLOGY) {
      pathologyIndex += 1;
      if (trimToNull(row.diagCode) !== null && trimToNull(row.diagName) === null) {
        errors.push(`病理诊断第${pathologyIndex}行名称不能为空`);
      }
    }

    // 损伤：有行内容则编码+名称成对（按 diagTypeCode=injury_poison 触发）
    if (type === DIAG_INJURY) {
      if (trimToNull(row.diagCode) === null) {
        errors.push('损伤中毒外部原因编码不能为空');
      }
      if (trimToNull(row.diagName) === null) {
        errors.push('损伤中毒外部原因名称不能为空');
      }
    }
  }

  // 有其他出院诊断却无主诊：全量/诊断章保存均提示；待出院轨或提交归档亦强制主诊
  if (!hasDischargeMainCode) {
    if (hasDischargeOtherFilled) {
      errors.push('请填写出院主诊断，不可仅选择其他诊断');
    } else if (requireDischargeMain) {
      errors.push('出院主诊断编码不能为空');
    }
  }
  if ((requireDischargeMain || hasDischargeOtherFilled) && mainDischargeFlagCount > 1) {
    errors.push('出院主诊断只能有一条');
  }
}

/**
 * 追加手术业务必填错误（主手术 + 级别/愈合/麻醉）。
 *
 * @param form 表单
 * @param errors 错误收集
 */
function appendProcedureFillErrors(form: HomepageFormModel, errors: string[]): void {
  const procedures = form.procedures ?? [];
  let procIndex = 0;
  let mainProcCount = 0;
  for (const row of procedures) {
    if (!isFilledProcedure(row)) {
      continue;
    }
    procIndex += 1;
    if (String(row.mainOprnFlag ?? '') === '1') {
      mainProcCount += 1;
    }
    if (trimToNull(row.oprnLevelCode) === null) {
      errors.push(`手术第${procIndex}行手术级别不能为空`);
    }
    // 切口愈合等级：愈合列优先，兼容历史仅写切口列
    const heal = trimToNull(row.healGradeCode) ?? trimToNull(row.oprnIncisionCode);
    if (heal === null) {
      errors.push(`手术第${procIndex}行切口愈合等级不能为空`);
    }
    if (trimToNull(row.anstWayCode) === null) {
      errors.push(`手术第${procIndex}行麻醉方式不能为空`);
    }
  }
  // 有术式：必须且仅一条主手术
  if (procIndex > 0 && mainProcCount === 0) {
    errors.push('有手术时必须指定一条主手术');
  }
  if (mainProcCount > 1) {
    errors.push('主手术只能有一条');
  }
}

/**
 * 质控日期不得早于出院日期（两侧皆填才校；对齐 BR-MRMS-HP-QLT-001）。
 *
 * @param form 表单
 * @returns 错误列表
 */
export function collectHomepageQltctrlDateErrors(form: HomepageFormModel): string[] {
  const errors: string[] = [];
  const qltctrlDate = trimToNull(form.qltctrlDate);
  const dscgTime = trimToNull(form.dscgTime);
  // 未填质控日或出院时间：不强制
  if (!qltctrlDate || !dscgTime) {
    return errors;
  }
  // 质控日 YYYY-MM-DD；出院取日历日比较
  const qltDay = qltctrlDate.slice(0, 10);
  const dscgDay = dscgTime.slice(0, 10);
  if (qltDay < dscgDay) {
    errors.push('质控日期不能早于出院日期');
  }
  return errors;
}

/**
 * 该章是否校诊断。
 *
 * @param section 保存章
 */
export function isHomepageSaveCheckDiagnosis(section?: HomepageSaveSection | string): boolean {
  const code = String(section ?? 'all').trim() || 'all';
  return code === 'all' || code === 'diagnosis';
}

/**
 * 该章是否校手术。
 *
 * @param section 保存章
 */
export function isHomepageSaveCheckProcedure(section?: HomepageSaveSection | string): boolean {
  const code = String(section ?? 'all').trim() || 'all';
  return code === 'all' || code === 'procedure';
}

/**
 * 该章是否校住院信息（Wave1+4101A 首页同源；对齐 BR-MRMS-HP-INP-001）。
 *
 * @param section 保存章
 */
export function isHomepageSaveCheckInpatient(section?: HomepageSaveSection | string): boolean {
  const code = String(section ?? 'all').trim() || 'all';
  return code === 'all' || code === 'inpatient';
}

/**
 * 就诊是否已进入出院轨（出院医嘱校对后待出院及其后）。
 *
 * <p>与后端「已校对出院嘱才拦出院时间/离院方式」对齐：开立未校对仍为在院态，本方法为 false。</p>
 *
 * @param form 表单（含 loadPage 回填的 encounterStatusCode）
 */
function isRequireDischargeProcessFields(form: HomepageFormModel): boolean {
  const encounterStatus = trimToNull(form.encounterStatusCode);
  return Boolean(
    encounterStatus && ENCOUNTER_STATUSES_REQUIRE_DISCHARGE_DIAG.has(encounterStatus),
  );
}

/**
 * 住院信息章必填（Wave1 身份/入出院/离院/医师 + 4101A 国籍/职业/婚姻/护理/联系人条件）。
 *
 * <p>婚姻：住院登记可空；本章保存与顶栏总保存必填（对齐卫统 N041）。
 * 出院时间/离院方式：默认仅待出院轨才必填；提交归档传 {@code forceDischargeProcessFields}。</p>
 *
 * @param form 表单
 * @param options.forceDischargeProcessFields 提交归档等场景强制出院过程字段
 * @returns 错误列表
 */
export function collectHomepageInpatientFillErrors(
  form: HomepageFormModel,
  options?: { forceDischargeProcessFields?: boolean },
): string[] {
  const errors: string[] = [];
  // 提交归档强制；普通保存仅校对完出院医嘱（进待出院轨）才拦
  const requireDischargeProcess =
    Boolean(options?.forceDischargeProcessFields) || isRequireDischargeProcessFields(form);
  // Wave1 身份
  if (trimToNull(form.psnName) === null) {
    errors.push('姓名不能为空');
  }
  if (trimToNull(form.gendCode) === null) {
    errors.push('性别不能为空');
  }
  if (trimToNull(form.brdy) === null) {
    errors.push('出生日期不能为空');
  }
  if (trimToNull(form.certno) === null) {
    errors.push('证件号不能为空');
  }
  // Wave1 住院过程（含入院途径——4101A adm_way 同源）
  if (trimToNull(form.iptNo) === null) {
    errors.push('住院号不能为空');
  }
  if (trimToNull(form.admWayCode) === null) {
    errors.push('入院途径不能为空');
  }
  if (trimToNull(form.admCatyCode) === null && trimToNull(form.admCatyName) === null) {
    errors.push('入院科别不能为空');
  }
  if (trimToNull(form.admTime) === null) {
    errors.push('入院时间不能为空');
  }
  if (trimToNull(form.dscgCatyCode) === null && trimToNull(form.dscgCatyName) === null) {
    errors.push('出院科别不能为空');
  }
  // 出院过程：校对完出院医嘱（或提交归档强制）才必填；开立未校对不拦
  if (requireDischargeProcess) {
    if (trimToNull(form.dscgTime) === null) {
      errors.push('出院时间不能为空');
    }
    if (trimToNull(form.dscgWayCode) === null) {
      errors.push('离院方式不能为空');
    }
  }
  if (form.iptDays === null || form.iptDays === undefined) {
    errors.push('住院天数不能为空');
  }
  // Wave1 医护
  if (trimToNull(form.chfdrName) === null) {
    errors.push('主任/副主任医师不能为空');
  }
  if (trimToNull(form.atddrName) === null) {
    errors.push('主治医师不能为空');
  }
  if (trimToNull(form.iptDrName) === null) {
    errors.push('住院医师不能为空');
  }
  const adm = trimToNull(form.admTime);
  const dscg = trimToNull(form.dscgTime);
  // 两侧皆填才校先后；在院未填出院时间不触发
  if (adm && dscg && dscg < adm) {
    errors.push('出院时间不能早于入院时间');
  }
  // 4101A / 卫统同源：国籍/职业/婚姻（登记可空，首页保存拦）
  if (trimToNull(form.ntlyCode) === null) {
    errors.push('国籍不能为空');
  }
  if (trimToNull(form.prfsCode) === null) {
    errors.push('职业不能为空');
  }
  if (trimToNull(form.mrgStasCode) === null) {
    errors.push('婚姻不能为空');
  }
  // 4101A：护理四天（0 合法；空不合法）
  if (
    form.spgaNurscareDays === null ||
    form.spgaNurscareDays === undefined ||
    form.lv1NurscareDays === null ||
    form.lv1NurscareDays === undefined ||
    form.scdNurscareDays === null ||
    form.scdNurscareDays === undefined ||
    form.lv3NurscareDays === null ||
    form.lv3NurscareDays === undefined
  ) {
    errors.push('护理天数未填写完全（特级/一级/二级/三级）');
  }
  // 4101A：有联系人姓名则关系/地址/电话必填
  if (trimToNull(form.conerName) !== null) {
    if (trimToNull(form.conerRltsCode) === null) {
      errors.push('联系人关系不能为空');
    }
    if (trimToNull(form.conerAddr) === null) {
      errors.push('联系人地址不能为空');
    }
    if (trimToNull(form.conerTel) === null) {
      errors.push('联系人电话不能为空');
    }
  }
  // 质控日相对出院日
  errors.push(...collectHomepageQltctrlDateErrors(form));
  return errors;
}

/**
 * 保存期业务必填（可按章；默认诊断+手术）。
 *
 * @param form 表单模型
 * @param section 保存章；默认 all
 * @param tcmInfoEnabled 医院是否中医信息段；默认 true（兼容旧调用）
 * @returns 错误文案列表
 */
export function collectHomepageBusinessFillErrors(
  form: HomepageFormModel,
  section: HomepageSaveSection | string = 'all',
  tcmInfoEnabled = true,
): string[] {
  const errors: string[] = [];
  const checkDiagnosis = isHomepageSaveCheckDiagnosis(section);
  const checkProcedure = isHomepageSaveCheckProcedure(section);
  if (!checkDiagnosis && !checkProcedure) {
    return errors;
  }
  const encounterStatus = trimToNull(form.encounterStatusCode);
  const requireDischargeMain = Boolean(
    encounterStatus && ENCOUNTER_STATUSES_REQUIRE_DISCHARGE_DIAG.has(encounterStatus),
  );
  if (checkDiagnosis) {
    appendDiagnosisFillErrors(form, errors, requireDischargeMain, tcmInfoEnabled);
  }
  if (checkProcedure) {
    appendProcedureFillErrors(form, errors);
  }
  return errors;
}

/**
 * 提交归档全量必填（住院信息 INP-001 + 诊断手术）。
 *
 * @param form 表单模型
 * @param tcmInfoEnabled 医院是否中医信息段；默认 true
 * @returns 错误文案列表
 */
export function collectHomepageSubmitValidationErrors(
  form: HomepageFormModel,
  tcmInfoEnabled = true,
): string[] {
  const errors: string[] = [];
  // 提交归档强制出院时间/离院方式（不论是否已校对）
  errors.push(...collectHomepageInpatientFillErrors(form, { forceDischargeProcessFields: true }));
  // 提交归档一律要求出院主诊 + 诊断手术规则
  appendDiagnosisFillErrors(form, errors, true, tcmInfoEnabled);
  appendProcedureFillErrors(form, errors);
  return errors;
}

/**
 * 保存前预检：返回首条错误；通过则 null。
 *
 * @param form 表单模型
 * @param section 保存章
 * @param tcmInfoEnabled 医院是否中医信息段；默认 true
 */
export function validateHomepageBusinessFill(
  form: HomepageFormModel,
  section: HomepageSaveSection | string = 'all',
  tcmInfoEnabled = true,
): null | string {
  const errors = collectHomepageBusinessFillErrors(form, section, tcmInfoEnabled);
  if (errors.length === 0) {
    return null;
  }
  return errors[0] ?? null;
}

/**
 * 将错误列表格式化为可读提示（多条换行，便于弹窗展示）。
 *
 * @param errors 错误列表
 */
export function formatHomepageValidationMessage(errors: string[]): string {
  if (errors.length === 0) {
    return '';
  }
  if (errors.length === 1) {
    return errors[0] ?? '';
  }
  return errors.map((msg, index) => `${index + 1}. ${msg}`).join('\n');
}
