/** 总览下钻 / 快捷开立：对齐门诊医生站顶栏 Tab 文案 */
export const OVERVIEW_DRILL_TABS = {
  ORDER: '开立医嘱',
  TCM: '中医处方',
  PRESCRIPTION: '电子处方',
  DIAGNOSIS: '诊断录入',
} as const;

export type OverviewDrillTab =
  (typeof OVERVIEW_DRILL_TABS)[keyof typeof OVERVIEW_DRILL_TABS];

/** 总览快捷入口命令 */
export type OrderHubFlatCommand =
  | 'exam'
  | 'infusion'
  | 'lab'
  | 'tcm'
  | 'treatment'
  | 'western';

/** 总览快捷入口元数据 */
export const ORDER_HUB_FLAT_ENTRIES: Array<{
  command: OrderHubFlatCommand;
  label: string;
  /** Iconify 图标（lucide） */
  icon: string;
}> = [
  { command: 'western', label: '西药', icon: 'lucide:pill' },
  { command: 'tcm', label: '中药饮片', icon: 'lucide:leaf' },
  { command: 'infusion', label: '输液', icon: 'lucide:syringe' },
  { command: 'exam', label: '检查', icon: 'lucide:scan' },
  { command: 'lab', label: '检验', icon: 'lucide:flask-conical' },
  { command: 'treatment', label: '治疗', icon: 'lucide:heart-pulse' },
];

/** 检查/检验/治疗 → 申请单类型 */
export const ORDER_HUB_APPLY_KIND: Record<'exam' | 'lab' | 'treatment', 'exam' | 'lab' | 'treatment'> =
  {
    exam: 'exam',
    lab: 'lab',
    treatment: 'treatment',
  };

/** 是否为申请单快捷入口 */
export function isOrderHubApplyCommand(
  command: OrderHubFlatCommand,
): command is 'exam' | 'lab' | 'treatment' {
  return command === 'exam' || command === 'lab' || command === 'treatment';
}
