import type { RegisterPatientRecord } from './register.types';

import type {
  SocialCard1101Credential,
  YbEcVoucherReadResult,
  YbSocialCardReadResult,
} from '#/chs/utils/yb-plugin';

import {
  resolveEcVoucher1101Credential,
  resolveSocialCard1101Credential,
} from '#/chs/utils/yb-plugin';
import { calcAgeFromBirthDate, parseChineseIdCard18 } from '#/utils/format/id-card-cn';

/** 患者身份读取媒介（身份证 / 医保卡 / 医保码 / 扫脸） */
export type PatientIdentitySource = 'id' | 'yb-card' | 'yb-ec' | 'yb-face';

export const PATIENT_IDENTITY_SOURCE_LABEL: Record<PatientIdentitySource, string> = {
  id: '身份证',
  'yb-card': '医保卡',
  'yb-ec': '医保码',
  'yb-face': '扫脸',
};

/** 读卡/扫码后的统一身份快照（匹配患者、回填表单、拉医保待遇共用） */
export interface PatientIdentitySnapshot {
  source: PatientIdentitySource;
  sourceLabel: string;
  /** 18 位身份证号（若有） */
  certno: string;
  patientName: string;
  /** 身份证读卡户籍地址全文（有则预结算上送，写入/回写患者主档） */
  address?: string;
  /** 用于患者档案检索（证件号或卡号） */
  patientMatchKeyword: string;
  /** 参保地/发卡地，供费用性质推荐与 1101 路由 */
  insuplcAdmdvs: string;
  /** 有值时可走 1101 待遇拉取 */
  insuranceCredential?: SocialCard1101Credential;
}

export interface InsuranceReadRefs {
  lastYbCardInfo: { value: string };
  lastYbCardSn: { value: string };
  lastYbCertno: { value: string };
  lastYbPsnName: { value: string };
  lastYbIssuingAreaCode: { value: string };
  lastYbMediumType: { value: string };
}

/**
 * 中文姓名后是否挂着 5 位及以上数字（读卡后外设/扫码枪楔入痕迹）。
 *
 * @param name 表单或主档姓名
 */
export function hasTrailingDeviceDigitSuffix(name: string): boolean {
  return /[\u4e00-\u9fff·•]+\d{5,}$/u.test(String(name ?? '').trim());
}

/**
 * 剥掉中文姓名后被外设楔入的尾部长数字（电话/卡号），干净姓名原样返回。
 *
 * @param raw 原始姓名
 */
export function sanitizePatientDisplayName(raw: string): string {
  const name = String(raw ?? '').trim();
  if (!name) {
    return '';
  }
  return name.replace(/([\u4e00-\u9fff·•]+)\d{5,}$/u, '$1').trim();
}

export function buildFormRecordFromCertno(
  certno: string,
  patientName = '',
  address = '',
): RegisterPatientRecord {
  const parsed = parseChineseIdCard18(certno);
  const addressText = address.trim();
  return {
    patientAge: parsed ? calcAgeFromBirthDate(parsed.birthDate) : '',
    ...(addressText ? { patientAddress: addressText } : {}),
    patientBirthday: parsed?.birthDate ?? '',
    patientGender: parsed?.genderCode ?? '',
    patientIdCard: certno,
    patientName: sanitizePatientDisplayName(patientName),
    patientPhone: '',
  };
}

export function buildFormRecordFromSnapshot(
  snapshot: PatientIdentitySnapshot,
): RegisterPatientRecord {
  const addressText = String(snapshot.address ?? '').trim();
  if (snapshot.certno) {
    return buildFormRecordFromCertno(snapshot.certno, snapshot.patientName, addressText);
  }
  return {
    patientAge: '',
    ...(addressText ? { patientAddress: addressText } : {}),
    patientBirthday: '',
    patientGender: '',
    patientIdCard: '',
    patientName: sanitizePatientDisplayName(snapshot.patientName),
    patientPhone: '',
  };
}

/**
 * 身份证读卡 → 统一快照。
 * <p>{@code mdtrt_cert_type=02}；有 Win {@code SignBuff}（ReadSFZ 第二缓冲）时以其作为
 * {@code mdtrt_cert_no}（市医保 2201 FMI 要求；联调已验证），否则回落明文身份证号。
 * {@code certno} 始终为明文证件号，供患者匹配。</p>
 */
export function buildSnapshotFromIdCard(
  idCardNo: string,
  patientName = '',
  signBuff = '',
  address = '',
): null | PatientIdentitySnapshot {
  const certno = idCardNo.trim().toUpperCase();
  if (!certno) {
    return null;
  }
  const cardCipher = signBuff.trim();
  const addressText = address.trim();
  return {
    source: 'id',
    sourceLabel: PATIENT_IDENTITY_SOURCE_LABEL.id,
    certno,
    patientName: sanitizePatientDisplayName(patientName),
    ...(addressText ? { address: addressText } : {}),
    patientMatchKeyword: certno,
    insuplcAdmdvs: '',
    insuranceCredential: {
      mdtrtCertType: '02',
      // 市医保 2201：优先 SignBuff 卡密；无则明文（可能撞 FMI 解密卡串）
      mdtrtCertNo: cardCipher || certno,
      certno,
      psnCertType: '01',
    },
  };
}

/** 社保卡读卡 → 统一快照 */
export function buildSnapshotFromSocialCard(
  card: YbSocialCardReadResult,
): null | PatientIdentitySnapshot {
  const credential = resolveSocialCard1101Credential(card);
  const certno = (credential.certno ?? card.certno ?? '').trim().toUpperCase();
  const keyword = certno || (card.mdtrtCertNo ?? '').trim();
  if (!keyword) {
    return null;
  }
  return {
    source: 'yb-card',
    sourceLabel: PATIENT_IDENTITY_SOURCE_LABEL['yb-card'],
    certno,
    patientName: sanitizePatientDisplayName(card.psnName ?? ''),
    patientMatchKeyword: keyword,
    insuplcAdmdvs: (card.issuingAreaCode ?? '').trim(),
    insuranceCredential: credential,
  };
}

/** 医保电子凭证 → 统一快照 */
export function buildSnapshotFromEcVoucher(
  ec: YbEcVoucherReadResult,
  source: Extract<PatientIdentitySource, 'yb-ec' | 'yb-face'> = 'yb-ec',
): null | PatientIdentitySnapshot {
  const credential = resolveEcVoucher1101Credential(ec);
  if (!credential) {
    return null;
  }
  const certno = (credential.certno ?? ec.idNo ?? '').trim().toUpperCase();
  const keyword = certno || credential.mdtrtCertNo.trim();
  if (!keyword) {
    return null;
  }
  return {
    source,
    sourceLabel: PATIENT_IDENTITY_SOURCE_LABEL[source],
    certno,
    patientName: sanitizePatientDisplayName(ec.userName ?? ''),
    patientMatchKeyword: keyword,
    insuplcAdmdvs: (ec.insuOrg ?? '').trim(),
    insuranceCredential: credential,
  };
}

/** 电子凭证 01 / 身份证 02 须有姓名；社保卡 03 须有 card_sn（1101/2201 同校验） */
export function validateSnapshotForInsurance1101(snapshot: PatientIdentitySnapshot): null | string {
  const cred = snapshot.insuranceCredential;
  if (cred?.mdtrtCertType === '01' && (!snapshot.certno || !snapshot.patientName)) {
    return snapshot.source === 'yb-face'
      ? '扫脸未返回身份证号或姓名，无法调用医保'
      : '医保码未返回身份证号或姓名，无法调用医保';
  }
  // 无 BusiCardInfo 回落 02 时，内蒙古一站式结算要求 psn_name
  if (cred?.mdtrtCertType === '02' && !snapshot.patientName.trim()) {
    return '读卡未返回人员姓名，无法按身份证凭证查询医保，请重新读卡或手工填写姓名后再试';
  }
  if (cred?.mdtrtCertType === '03' && !(cred.cardSn ?? '').trim()) {
    return '社保卡读卡缺少卡识别码，请重新读卡';
  }
  return null;
}

/** 将统一快照写入待遇模块的医保读卡缓存 */
export function applyInsuranceSnapshotToRefs(
  snapshot: PatientIdentitySnapshot,
  refs: InsuranceReadRefs,
): void {
  const credential = snapshot.insuranceCredential;
  if (!credential) {
    return;
  }
  refs.lastYbCardInfo.value = credential.mdtrtCertNo;
  refs.lastYbCardSn.value = credential.cardSn ?? '';
  refs.lastYbCertno.value = (credential.certno ?? snapshot.certno).trim().toUpperCase();
  refs.lastYbPsnName.value = snapshot.patientName;
  refs.lastYbIssuingAreaCode.value = snapshot.insuplcAdmdvs;
  refs.lastYbMediumType.value = credential.mdtrtCertType;
}

export function snapshotHasInsuranceCredential(snapshot: PatientIdentitySnapshot): boolean {
  return Boolean(snapshot.insuranceCredential?.mdtrtCertNo);
}
