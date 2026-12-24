import type { WorkbenchGroupConfig } from './workbench-types';

/** 明青主色与浅阶（对齐产品 primary #006d75） */
const MING = {
  accent: '#006d75',
  gradient: 'linear-gradient(135deg, #3aa8ad 0%, #006d75 100%)',
  iconBg: ['#e7f4f5', '#d8eef0', '#c8e7ea', '#b7dfe3'],
  iconFg: ['#006d75', '#005960', '#004d54', '#004148'],
} as const;

/**
 * 平台管理员工作台分组与菜单映射（非管理员走 workbench-staff-allowlist + 菜单树父级分组）。
 * menuCodes 须与 zxplat_menus.code / 路由 name 一致。
 */
export const WORKBENCH_GROUPS: WorkbenchGroupConfig[] = [
  {
    id: 'doctor',
    title: '医生',
    subtitle: '临床诊疗与病历',
    icon: 'lucide:stethoscope',
    accentColor: MING.accent,
    accentGradient: MING.gradient,
    iconBgColors: [...MING.iconBg],
    iconColors: [...MING.iconFg],
    menuCodes: [
      'OutpatientDoctorStation',
      'InpatientDoctorStation',
      'order_template',
      'EmrTemplate',
      'OpFeeDetail',
    ],
  },
  {
    id: 'nurse',
    title: '护士',
    subtitle: '护理执行与病区管理',
    icon: 'lucide:heart-pulse',
    accentColor: MING.accent,
    accentGradient: MING.gradient,
    iconBgColors: [...MING.iconBg],
    iconColors: [...MING.iconFg],
    menuCodes: ['OutpatientNurseStation', 'InpatientNurseStation'],
  },
  {
    id: 'surgery-anesth',
    title: '手麻',
    subtitle: '手术与麻醉工作站',
    icon: 'lucide:scissors',
    accentColor: MING.accent,
    accentGradient: MING.gradient,
    iconBgColors: [...MING.iconBg],
    iconColors: [...MING.iconFg],
    menuCodes: ['InpatientSurgeryWorkstation', 'InpatientAnesthesiaWorkstation'],
  },
  {
    id: 'medical-tech',
    title: '医技',
    subtitle: '医技执行与计费',
    icon: 'lucide:microscope',
    accentColor: MING.accent,
    accentGradient: MING.gradient,
    iconBgColors: [...MING.iconBg],
    iconColors: [...MING.iconFg],
    menuCodes: ['MedicalTechWorkstation'],
  },
  {
    id: 'cashier',
    title: '收费',
    subtitle: '挂号收费与结算',
    icon: 'lucide:wallet',
    accentColor: MING.accent,
    accentGradient: MING.gradient,
    iconBgColors: [...MING.iconBg],
    iconColors: [...MING.iconFg],
    menuCodes: [
      'ChargeOpRegister',
      'ChargeOpCharge',
      'ChargeOpRefund',
      'ChargeOpDayClose',
      'ChargeIpRegister',
      'ChargeIpSettle',
      'ChargeIpPrepay',
      'ChargeIpFee',
      'ChargeIpDayClose',
    ],
  },
  {
    id: 'pharmacy',
    title: '药房',
    subtitle: '发药退药与记录',
    icon: 'lucide:pill',
    accentColor: MING.accent,
    accentGradient: MING.gradient,
    iconBgColors: [...MING.iconBg],
    iconColors: [...MING.iconFg],
    menuCodes: [
      'DispenseOp',
      'DispenseIp',
      'MedicineReturnOp',
      'MedicineReturnIp',
      'DispenseRecordOp',
      'DispenseRecordIp',
    ],
  },
  {
    id: 'admin',
    title: '管理',
    subtitle: '系统配置与权限',
    icon: 'lucide:shield-check',
    accentColor: MING.accent,
    accentGradient: MING.gradient,
    iconBgColors: [...MING.iconBg],
    iconColors: [...MING.iconFg],
    menuCodes: [
      'user_management',
      'role_management',
      'menu_management',
      'dept_management',
      'PrintTemplate',
      'setting_management',
    ],
  },
];

/** 概览页自身，不参与快捷入口展示 */
export const WORKBENCH_EXCLUDED_ROUTE_NAMES = new Set(['Analytics']);
