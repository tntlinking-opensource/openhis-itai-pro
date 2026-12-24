/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.constants;

/**
 * 标本合管配置共享常量。
 */
public interface SpecimenTubeMergeConstants {

    /**
     * 采血费诊疗项目业务编码（产品内置身份；{@code wkf_activity_definition.bus_no} 精确匹配）。
     *
     * <p>与代煎 {@link DoctorStationTcmConstants#DECOCTION_ACTIVITY_BUS_NO} 同构：按编号解析唯一 activity。
     * 高位保留号，正常采番难碰撞。见 {@link BuiltInActivityDefinitionConstants}。</p>
     */
    String BLOOD_COLLECTION_FEE_ACTIVITY_BUS_NO = "AD99000003";

    /**
     * 采血费默认展示名（合管勾选文案/运维对照；<strong>不作</strong>运行时身份，改名不影响链路）。
     */
    String BLOOD_COLLECTION_FEE_ACTIVITY_NAME = "采血费";
    /** 检验类诊疗目录类别 code（activity_category_code）。 */
    String LAB_ACTIVITY_CATEGORY_CODE = "22";

    /**
     * 设备内合管组默认序号（存量迁移与首组）。
     *
     * <p>展示名由应用层拼「组」+ 序号，不落库组名。</p>
     */
    int DEFAULT_GROUP_NO = 1;

    /** 设备内合管组序号下限（含）。 */
    int MIN_GROUP_NO = 1;

    /**
     * 合管配置页检索检验类诊疗项目时的默认条数上限（IF-STM-05）。
     *
     * <p>防止下拉一次拉全库；请求显式传更大 {@code limit} 时以请求为准。</p>
     */
    int DEFAULT_ACTIVITY_SEARCH_LIMIT = 50;
}
