/**
 * 1901 平台字典 type — 取自基线规范「字典表」章节括号内英文代码；
 * 另含局点扩展的医保区划 type（通辽/内蒙古用于参保地回显）。
 * @see docs/chs-jilin/参考/医疗保障信息平台定点基线版医药机构接口规范-AI.md#字典表
 */
export const YB_PLATFORM_DICT_TYPE_MED_TYPE = 'med_type';

/** 1901 同步/查询默认 type */
export const YB_PLATFORM_DICT_DEFAULT = YB_PLATFORM_DICT_TYPE_MED_TYPE;

/** 参保地展示桶（同步区划成功后入库 type，与后端 LOOKUP_INSUPLC_ADMDVS 一致） */
export const YB_PLATFORM_DICT_TYPE_INSUPLC_ADMDVS_LOOKUP = 'insuplc_admdvs';

/** 国标常用 type + 局点区划 type */
export const YB_PLATFORM_DICT_TYPE_OPTIONS = [
  { label: '医疗类别 (med_type)', value: 'med_type' },
  { label: '险种类型 (insutype)', value: 'insutype' },
  { label: '人员类别 (psn_type)', value: 'psn_type' },
  { label: '性别 (gend)', value: 'gend' },
  { label: '就诊凭证类型 (mdtrt_cert_type)', value: 'mdtrt_cert_type' },
  { label: '支付地点 (pay_loc)', value: 'pay_loc' },
  { label: '清算类别 (clr_type)', value: 'clr_type' },
  { label: '目录类别 (list_type)', value: 'list_type' },
  { label: '诊断类别 (diag_type)', value: 'diag_type' },
  { label: '行政区划 (ADMDVS)', value: 'ADMDVS' },
  { label: '参保地区划 (INSUPLC_ADMDVS)', value: 'INSUPLC_ADMDVS' },
  {
    label: '参保地展示桶 (insuplc_admdvs)',
    value: YB_PLATFORM_DICT_TYPE_INSUPLC_ADMDVS_LOOKUP,
  },
] as const;

export const PLATFORM_DICT_SYNC_HINT =
  '国标字典表含 med_type 等；参保地回显需同步医保区划（ADMDVS / INSUPLC_ADMDVS）。同步成功后入库到展示桶 insuplc_admdvs。可先同步 med_type 验证 1901 链路。';
