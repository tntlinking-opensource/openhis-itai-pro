/**
 * 产品内置诊疗项目身份常量（对齐后端 BuiltInActivityDefinitionConstants）。
 *
 * <p>皮试/代煎/采血费按 bus_no 识别（改显示名不影响）；嘱托仍按名称。
 * 缺编号则皮试/代煎/合管采血费链路失败；维护台禁删/停用、禁改编号与类型/类目（编号三项允许改名）。
 * 换编码可将保留号换绑到其它目录项（类比换床）。</p>
 */

/** 皮试检查保留业务编码 */
export const BUILT_IN_ACTIVITY_BUS_NO_SKIN_TEST = 'AD99000001';

/** 代煎中药保留业务编码 */
export const BUILT_IN_ACTIVITY_BUS_NO_DECOCTION = 'AD99000002';

/** 采血费保留业务编码 */
export const BUILT_IN_ACTIVITY_BUS_NO_BLOOD_COLLECTION = 'AD99000003';

/** 内置角色码（换编码 API） */
export const BUILT_IN_ACTIVITY_ROLE_SKIN_TEST = 'SKIN_TEST';
export const BUILT_IN_ACTIVITY_ROLE_DECOCTION = 'DECOCTION';
export const BUILT_IN_ACTIVITY_ROLE_BLOOD_COLLECTION = 'BLOOD_COLLECTION';

/** 按编号识别的内置 bus_no 集合 */
export const BUILT_IN_ACTIVITY_BUS_NOS = new Set<string>([
  BUILT_IN_ACTIVITY_BUS_NO_SKIN_TEST,
  BUILT_IN_ACTIVITY_BUS_NO_DECOCTION,
  BUILT_IN_ACTIVITY_BUS_NO_BLOOD_COLLECTION,
]);

/** 嘱托（仍按名称识别） */
export const BUILT_IN_ACTIVITY_NAME_ENTRUST = '嘱托';

/** 默认展示名（仅文案/运维对照，不作身份） */
export const BUILT_IN_ACTIVITY_DEFAULT_NAME_SKIN_TEST = '皮试检查';
export const BUILT_IN_ACTIVITY_DEFAULT_NAME_DECOCTION = '代煎中药';
export const BUILT_IN_ACTIVITY_DEFAULT_NAME_BLOOD_COLLECTION = '采血费';

/** @deprecated 请改用 {@link BUILT_IN_ACTIVITY_BUS_NO_SKIN_TEST} */
export const BUILT_IN_ACTIVITY_NAME_SKIN_TEST = BUILT_IN_ACTIVITY_DEFAULT_NAME_SKIN_TEST;
/** @deprecated 请改用 {@link BUILT_IN_ACTIVITY_BUS_NO_DECOCTION} */
export const BUILT_IN_ACTIVITY_NAME_DECOCTION = BUILT_IN_ACTIVITY_DEFAULT_NAME_DECOCTION;
/** @deprecated 请改用 {@link BUILT_IN_ACTIVITY_BUS_NO_BLOOD_COLLECTION} */
export const BUILT_IN_ACTIVITY_NAME_BLOOD_COLLECTION =
  BUILT_IN_ACTIVITY_DEFAULT_NAME_BLOOD_COLLECTION;

/** 换编码弹窗：三个写死业务身份元数据 */
export interface BuiltInActivityRoleMeta {
  roleCode: string;
  roleLabel: string;
  rolePurpose: string;
  reservedBusNo: string;
}

/** 固定三角色（顺序与后端 listBuiltInActivityBindings 一致） */
export const BUILT_IN_ACTIVITY_ROLES: BuiltInActivityRoleMeta[] = [
  {
    roleCode: BUILT_IN_ACTIVITY_ROLE_SKIN_TEST,
    roleLabel: BUILT_IN_ACTIVITY_DEFAULT_NAME_SKIN_TEST,
    rolePurpose: '护士站做皮试时，系统按这里选中的项目计费、开单',
    reservedBusNo: BUILT_IN_ACTIVITY_BUS_NO_SKIN_TEST,
  },
  {
    roleCode: BUILT_IN_ACTIVITY_ROLE_DECOCTION,
    roleLabel: BUILT_IN_ACTIVITY_DEFAULT_NAME_DECOCTION,
    rolePurpose: '开中药饮片并勾选代煎时，系统按这里选中的项目收代煎费',
    reservedBusNo: BUILT_IN_ACTIVITY_BUS_NO_DECOCTION,
  },
  {
    roleCode: BUILT_IN_ACTIVITY_ROLE_BLOOD_COLLECTION,
    roleLabel: BUILT_IN_ACTIVITY_DEFAULT_NAME_BLOOD_COLLECTION,
    rolePurpose: '检验合管需要收采血费时，系统按这里选中的项目计费',
    reservedBusNo: BUILT_IN_ACTIVITY_BUS_NO_BLOOD_COLLECTION,
  },
];

/** 内置项锁定的表单字段（编号三项锁 busNo/类目/类型；嘱托另锁 name） */
export const BUILT_IN_ACTIVITY_LOCKED_FORM_FIELDS = [
  'busNo',
  'categoryCode',
  'typeEnum',
] as const;

/** 嘱托额外锁定名称 */
export const BUILT_IN_ENTRUST_LOCKED_FORM_FIELDS = ['name', 'categoryCode', 'typeEnum'] as const;

/**
 * 是否为按编号识别的产品内置诊疗。
 *
 * @param busNo 业务编码
 */
export function isBuiltInActivityBusNo(busNo: string | null | undefined): boolean {
  const trimmed = String(busNo ?? '').trim();
  if (!trimmed) {
    return false;
  }
  return BUILT_IN_ACTIVITY_BUS_NOS.has(trimmed);
}

/**
 * 是否为嘱托（按名称）。
 *
 * @param name 项目名称
 */
export function isBuiltInEntrustName(name: string | null | undefined): boolean {
  return String(name ?? '').trim() === BUILT_IN_ACTIVITY_NAME_ENTRUST;
}

/**
 * 是否为产品内置诊疗（编号三项或嘱托名）。
 *
 * @param busNo 业务编码
 * @param name  项目名称
 */
export function isBuiltInActivity(
  busNo: string | null | undefined,
  name?: string | null | undefined,
): boolean {
  if (isBuiltInActivityBusNo(busNo)) {
    return true;
  }
  return isBuiltInEntrustName(name);
}

/**
 * @deprecated 请改用 {@link isBuiltInActivity}（须传 busNo）
 */
export function isBuiltInActivityName(name: string | null | undefined): boolean {
  return isBuiltInEntrustName(name);
}

/** 内置项维护提示文案 */
export const BUILT_IN_ACTIVITY_EDIT_HINT =
  '系统专用项目：不能删除、停用。皮试/代煎/采血费可改名称，编码与分类请用「换编码」调整；嘱托不能改名。';
