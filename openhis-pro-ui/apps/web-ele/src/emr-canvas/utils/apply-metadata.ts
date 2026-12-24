import type { Command } from '@hufe921/canvas-editor';

import { headerHasHospitalTitleSlot, replaceHeaderHospitalTitle } from '#/emr-canvas/templates/canvas-kit';
import { isDocumentStampMetadataKey } from '#/utils/emr/patient-metadata';
import { resolvePrintHospitalName } from '#/utils/print/resolve-print-hospital-name';

/**
 * 会话落款域：live autoApply 不得覆盖正文已有值。
 * 含接诊医生、就诊日期、签字日期（与套模板/复用 bake 路径分离）。
 */
function shouldPreserveExistingControlValue(conceptId: string): boolean {
  return (
    conceptId === 'doctorName' ||
    conceptId === 'visitTime' ||
    isDocumentStampMetadataKey(conceptId)
  );
}

/** 院名：hospitalName / orgName 互填，空则用登录选院 */
export function withHospitalMetadata(values: Record<string, string>): Record<string, string> {
  const named = String(values.hospitalName ?? '').trim() || String(values.orgName ?? '').trim();
  const hospital = named || resolvePrintHospitalName().trim();
  if (!hospital) return { ...values };
  return {
    ...values,
    hospitalName: hospital,
    orgName: String(values.orgName ?? '').trim() || hospital,
  };
}

/** 仅当当前纸面来自带院名槽的模板时，把院名写入页眉标题行 */
function applyHospitalTitle(command: Command, hospital: string) {
  const text = hospital.trim();
  if (!text) return false;
  const data = command.getValue()?.data;
  const header = data?.header ?? [];
  if (!data || !headerHasHospitalTitleSlot(header)) return false;
  command.executeSetValue(
    {
      header: replaceHeaderHospitalTitle(header, text),
      main: data.main,
      footer: data.footer ?? [],
    },
    { isSetCursor: false },
  );
  return true;
}

/**
 * 按 conceptId 把元数据写入正文控件，并把院名写入页眉标题。
 * 落款时间 / 医生签字：即使 overwrite=true 也只填空槽，避免查看历史时盖成当天/当前登录人。
 * （套模板/复用须先 strip 再 bake 进正文，不依赖此处强盖。）
 */
export function applyMetadataValues(
  command: Command | null | undefined,
  values: Record<string, string>,
  options?: { overwrite?: boolean },
) {
  if (!command) return 0;
  const overwrite = options?.overwrite !== false;
  const enriched = withHospitalMetadata(values);
  const payload = Object.entries(enriched)
    .filter(([key, value]) => {
      if (key === 'hospitalName' || key === 'orgName') return false;
      return value != null && String(value).trim() !== '';
    })
    .map(([conceptId, value]) => ({
      conceptId,
      value: String(value),
      isOverwrite: shouldPreserveExistingControlValue(conceptId) ? false : overwrite,
    }));
  if (payload.length) {
    command.executeSetControlValueList(payload);
  }
  const titled = applyHospitalTitle(command, enriched.hospitalName ?? '');
  return payload.length + (titled ? 1 : 0);
}
