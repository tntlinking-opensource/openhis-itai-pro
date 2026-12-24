/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.constants;

import java.util.Map;
import java.util.Set;

import com.zxplat.framework.core.application.util.StringUtils;

/**
 * 产品内置诊疗项目身份与维护门禁。
 *
 * <p>皮试检查 / 代煎中药 / 采血费：按 {@code bus_no} 识别（改显示名不影响链路）。
 * 嘱托：仍按 {@code name} 精确匹配。</p>
 *
 * <p>写侧：编号内置项禁止删除/停用、改编号、改类型/类目（允许改名）；
 * 嘱托禁止删除/停用、改名、改类型/类目。换编码（{@code rebindBuiltInActivityBusNo}）可对调保留号。</p>
 *
 * <p>内置三项写死为 {@code AD99000001}–{@code AD99000003}（高位少碰撞）。
 * 序号对齐与日常采番<strong>只排除这三项</strong>，不封死整段 {@code 99xxxxxx}；
 * 自然递增若真到达该区段，采番跳过这三项后从 {@code AD99000004} 继续（见 BR-ACTDEF-012）。</p>
 */
public interface BuiltInActivityDefinitionConstants {

    /** 内置角色：皮试检查（保留号 {@link GeneralSharedConstants#SKIN_TEST_INSPECTION_ACTIVITY_BUS_NO}）。 */
    String ROLE_SKIN_TEST = "SKIN_TEST";

    /** 内置角色：代煎中药（保留号 {@link DoctorStationTcmConstants#DECOCTION_ACTIVITY_BUS_NO}）。 */
    String ROLE_DECOCTION = "DECOCTION";

    /** 内置角色：采血费（保留号 {@link SpecimenTubeMergeConstants#BLOOD_COLLECTION_FEE_ACTIVITY_BUS_NO}）。 */
    String ROLE_BLOOD_COLLECTION = "BLOOD_COLLECTION";

    /**
     * 角色码 → 保留 {@code bus_no}。
     */
    Map<String, String> BUS_NO_BY_ROLE = Map.of(
        ROLE_SKIN_TEST, GeneralSharedConstants.SKIN_TEST_INSPECTION_ACTIVITY_BUS_NO,
        ROLE_DECOCTION, DoctorStationTcmConstants.DECOCTION_ACTIVITY_BUS_NO,
        ROLE_BLOOD_COLLECTION, SpecimenTubeMergeConstants.BLOOD_COLLECTION_FEE_ACTIVITY_BUS_NO);

    /**
     * 角色码 → 维护台展示名（业务意义，非身份锚点）。
     */
    Map<String, String> ROLE_LABEL_BY_CODE = Map.of(
        ROLE_SKIN_TEST, "皮试检查",
        ROLE_DECOCTION, "代煎中药",
        ROLE_BLOOD_COLLECTION, "采血费");

    /**
     * 角色码 → 一句业务说明（换编码弹窗，面向业务人员）。
     */
    Map<String, String> ROLE_PURPOSE_BY_CODE = Map.of(
        ROLE_SKIN_TEST, "护士站做皮试时，系统按这里选中的项目计费、开单",
        ROLE_DECOCTION, "开中药饮片并勾选代煎时，系统按这里选中的项目收代煎费",
        ROLE_BLOOD_COLLECTION, "检验合管需要收采血费时，系统按这里选中的项目计费");

    /**
     * 按编号识别的内置 {@code bus_no}（仅此三项写死；序号 MAX 与采番只排除它们）。
     */
    Set<String> BUILT_IN_BUS_NOS = Set.of(
        GeneralSharedConstants.SKIN_TEST_INSPECTION_ACTIVITY_BUS_NO,
        DoctorStationTcmConstants.DECOCTION_ACTIVITY_BUS_NO,
        SpecimenTubeMergeConstants.BLOOD_COLLECTION_FEE_ACTIVITY_BUS_NO);

    /**
     * 仍按名称识别的内置名（目前仅嘱托）。
     */
    Set<String> BUILT_IN_NAME_ONLY = Set.of(GeneralSharedConstants.ENTRUST_ACTIVITY_NAME);

    /**
     * 编号内置项锁定类目：bus_no → {@code category_code}。
     *
     * <p>「其他」类目码 31 与术语 activity_category_code 一致（代煎中药）。</p>
     */
    Map<String, String> LOCKED_CATEGORY_CODE_BY_BUS_NO = Map.of(
        GeneralSharedConstants.SKIN_TEST_INSPECTION_ACTIVITY_BUS_NO,
        ServiceRequestCategoryConstants.SERVICE_CATEGORY_PROOF,
        DoctorStationTcmConstants.DECOCTION_ACTIVITY_BUS_NO,
        "31",
        SpecimenTubeMergeConstants.BLOOD_COLLECTION_FEE_ACTIVITY_BUS_NO,
        ServiceRequestCategoryConstants.SERVICE_CATEGORY_PROOF);

    /**
     * 嘱托锁定类目：name → {@code category_code}。
     */
    Map<String, String> LOCKED_CATEGORY_CODE_BY_NAME = Map.of(
        GeneralSharedConstants.ENTRUST_ACTIVITY_NAME,
        ServiceRequestCategoryConstants.SERVICE_CATEGORY_ENTRUST);

    /**
     * 编号内置项锁定目录标签 {@code type_enum}。
     */
    Map<String, String> LOCKED_TYPE_ENUM_BY_BUS_NO = Map.of(
        GeneralSharedConstants.SKIN_TEST_INSPECTION_ACTIVITY_BUS_NO,
        "1",
        DoctorStationTcmConstants.DECOCTION_ACTIVITY_BUS_NO,
        "5",
        SpecimenTubeMergeConstants.BLOOD_COLLECTION_FEE_ACTIVITY_BUS_NO,
        "1");

    /**
     * 嘱托锁定目录标签 {@code type_enum}。
     */
    Map<String, String> LOCKED_TYPE_ENUM_BY_NAME = Map.of(
        GeneralSharedConstants.ENTRUST_ACTIVITY_NAME,
        "5");

    /**
     * 是否为按编号识别的产品内置 {@code bus_no}。
     *
     * @param busNo 业务编码（可含首尾空白）
     * @return true 表示皮试/代煎/采血费内置编号
     */
    static boolean isBuiltInBusNo(String busNo) {
        if (StringUtils.isEmpty(busNo)) {
            return false;
        }
        return BUILT_IN_BUS_NOS.contains(busNo.trim());
    }

    /**
     * 是否为合法的内置角色码。
     *
     * @param roleCode 角色码
     * @return true 表示皮试/代煎/采血费之一
     */
    static boolean isKnownRoleCode(String roleCode) {
        if (StringUtils.isEmpty(roleCode)) {
            return false;
        }
        return BUS_NO_BY_ROLE.containsKey(roleCode.trim());
    }

    /**
     * 按角色码解析保留 {@code bus_no}；非法角色抛业务语义由调用方包装。
     *
     * @param roleCode 角色码
     * @return 保留业务编码；未知角色返回 null
     */
    static String resolveBusNoByRole(String roleCode) {
        if (StringUtils.isEmpty(roleCode)) {
            return null;
        }
        return BUS_NO_BY_ROLE.get(roleCode.trim());
    }

    /**
     * 按保留 {@code bus_no} 反查角色码。
     *
     * @param busNo 业务编码
     * @return 角色码；非内置号返回 null
     */
    static String resolveRoleByBusNo(String busNo) {
        if (StringUtils.isEmpty(busNo)) {
            return null;
        }
        String trimmed = busNo.trim();
        for (Map.Entry<String, String> entry : BUS_NO_BY_ROLE.entrySet()) {
            if (entry.getValue().equals(trimmed)) {
                return entry.getKey();
            }
        }
        return null;
    }

    /**
     * 是否为仍按名称识别的内置名（嘱托）。
     *
     * @param name 项目名称（可含首尾空白）
     * @return true 表示嘱托
     */
    static boolean isBuiltInNameOnly(String name) {
        if (StringUtils.isEmpty(name)) {
            return false;
        }
        return BUILT_IN_NAME_ONLY.contains(name.trim());
    }

    /**
     * 是否为产品内置诊疗（编号三项或嘱托名）。
     *
     * @param busNo 业务编码
     * @param name  项目名称
     * @return true 表示内置
     */
    static boolean isBuiltIn(String busNo, String name) {
        if (isBuiltInBusNo(busNo)) {
            return true;
        }
        return isBuiltInNameOnly(name);
    }

    /**
     * 兼容旧调用：仅当名称仍属「按名识别」内置（嘱托）时为 true。
     *
     * <p>皮试/代煎/采血费请改用 {@link #isBuiltInBusNo} / {@link #isBuiltIn}。</p>
     *
     * @param name 项目名称
     * @return true 表示嘱托
     * @deprecated 请改用 {@link #isBuiltIn(String, String)} 或 {@link #isBuiltInNameOnly(String)}
     */
    @Deprecated
    static boolean isBuiltInName(String name) {
        return isBuiltInNameOnly(name);
    }
}
