/**
 * 可绑定患者/就诊等系统字段的元数据项（后续可由配置中心下发）。
 * - fieldKey：模板与病历中的机器字段名，用于从患者信息取值
 * - editable：false 时正文内不可改，且值随 metadataValues 自动刷新；true 时可手工改写展示内容
 */
export interface EmrMetadataField {
  fieldKey: string;
  label: string;
  /** 默认 true：可编辑；false 表示仅展示绑定值（随患者信息更新） */
  editable?: boolean;
  /** 值类型（string/number/date…） */
  dataType?: string;
  /** 纸面控件：text / date / datetime / select / multi_select */
  controlType?: string;
  /** 书写是否必填 */
  required?: boolean;
  /** 纸面槽是否允许删除 */
  allowDelete?: boolean;
  /** 静态预设选项；动态选项（如就诊诊断）运行时灌入 */
  options?: Array<{ code?: string; label?: string; [key: string]: unknown }>;
  /** 日期/日期时间展示格式 */
  formatPattern?: string;
  /** 取值来源（与 MetadataValueSource 对齐），侧栏按此分组 */
  valueSource?: string;
}

/** 医生站 / 草稿 / 套模板用的病历 JSON（Canvas 信封） */
export type EmrStationDoc = Record<string, unknown>;

/** Tab 正文别名 */
export type EmrTabContent = EmrStationDoc;
