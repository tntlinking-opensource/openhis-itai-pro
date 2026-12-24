/*

 * Copyright © 2026 OpenHIS Contributors

 * SPDX-License-Identifier: LGPL-3.0-or-later

 */

package com.zxplat.framework.setting.domain;



import java.util.Arrays;

import java.util.List;



import com.zxplat.framework.core.application.exception.ValidationException;



/**

 * 配置项定义（配置源）

 *

 * <p>

 * 在此枚举中维护可用的配置项（标题/名称）。前端维护配置时以此为准。

 * </p>

 */

public enum SettingDefinitionEnum {



    /** 控制耗材业务是否自动扣库；值约定：{@code 1} 自动扣库，{@code 0} 不自动扣库。 */

    DEVICE_AUTO_INVENTORY_DEDUCT_SWITCH("deviceAutoInventoryDeductSwich", "耗材是否自动扣库"),



    /** 门诊处方单张金额上限（元）；不按金额分时配置为 {@code 99999} 等大值即可。 */

    OUTPATIENT_PRESCRIPTION_AMOUNT_LIMIT_YUAN("outpatientPrescriptionAmountLimitYuan", "门诊处方金额上限（元）"),



    /** 库存明细效期预警：剩余效期天数 ≤ 配置值（种子默认 90）。 */

    INVENTORY_EXPIRE_WARNING_DAYS("inventoryExpireWarningDays", "库存效期预警天数"),



    /** 库存明细库存预警全局包装阈值：目录未维护警戒线时，全院品种各库房合计包装数 &lt; 配置值（种子默认 30）。 */

    INVENTORY_MIN_PACKAGE_QUANTITY_WARNING("inventoryMinPackageQuantityWarning", "库存预警包装单位数量"),



    /**

     * 住院长期医嘱是否允许拆分执行/记账；值约定：{@code 1} 可拆，{@code 0} 不可拆（种子默认可拆）。

     */

    INPATIENT_STANDING_ORDER_SPLITTABLE("inpatientStandingOrderSplittable", "住院长嘱是否可拆"),



    /**

     * 门诊/住院医生站西医诊断检索可用的目录来源；值约定：逗号分隔的 {@code source_enum}，

     * 默认 {@code hospital_dx,general_dx}；中医检索不受此配置影响。

     */

    DOCTOR_STATION_WESTERN_DIAGNOSIS_SOURCES(

        "doctorStationWesternDiagnosisSources", "医生站西医诊断检索目录来源"),



    /**

     * 门诊病例（文书）是否在接诊后自动提交归档审批；值约定：{@code 1} 开 / {@code 0} 关。

     * <p>开启后由定时任务在接诊满 24 小时将仍为草稿的门诊文书提交为待归档审批；种子默认关。</p>

     */

    OUTPATIENT_CASE_AUTO_SUBMIT_ARCHIVE_SWITCH(

        "outpatientCaseAutoSubmitArchiveSwitch", "门诊病例是否自动提交归档"),



    /**

     * 住院病例（文书）与病案首页是否在结算后自动提交归档审批；值约定：{@code 1} 开 / {@code 0} 关。

     * <p>开启后由定时任务在住院结算满 72 小时将仍为草稿的住院文书与病案主档提交为待归档审批；种子默认关。</p>

     */

    INPATIENT_CASE_AUTO_SUBMIT_ARCHIVE_SWITCH(

        "inpatientCaseAutoSubmitArchiveSwitch", "住院病例是否自动提交归档"),



    /**

     * 药耗新挂费售价取源策略；值约定：{@code 0}=批号售价（ACTIVE {@code LOT_NUMBER_PRICE}），

     * {@code 1}=目录售价（ACTIVE {@code SALE}），二者互斥。只影响之后新挂费售价，已落库账单认行额；

     * 不管进价；策略 {@code 1} 时批号仅库存，缺售价账单须报错、禁止回落批号价。

     */

    MEDICATION_DEVICE_SALE_PRICING_STRATEGY(

        "medicationDeviceSalePricingStrategy", "药耗售价策略");



    private final String name;

    private final String title;



    SettingDefinitionEnum(String name, String title) {

        this.name = name;

        this.title = title;

    }



    public String getName() {

        return name;

    }



    public String getTitle() {

        return title;

    }



    public static List<SettingDefinitionEnum> all() {

        return List.of(values());

    }



    public static SettingDefinitionEnum ofName(String name) {

        if (name == null || name.trim().isEmpty()) {

            throw new ValidationException("设置名称不能为空");

        }

        String normalized = name.trim();

        return Arrays.stream(values()).filter(x -> x.name.equals(normalized)).findFirst()

            .orElseThrow(() -> new ValidationException("不支持的设置名称: " + name));

    }

}


