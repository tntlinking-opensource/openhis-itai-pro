/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.doctorstation.surgeryanesth.response;

import com.zxplat.framework.core.application.dto.OptionDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * AS-IP-DOR-012 响应：InitSurgeryAnesth。
 */
@Data
@Accessors(chain = true)
@Schema(description = "InitSurgeryAnesthResponse")
public class InitSurgeryAnesthResponse {

    /** 手术级别下拉。 */
    @Schema(description = "手术级别下拉")
    private List<OptionDto> procedureLevelOptions;

    /** 切口类别下拉。 */
    @Schema(description = "切口类别下拉")
    private List<OptionDto> incisionTypeOptions;

    /** 麻醉方法下拉。 */
    @Schema(description = "麻醉方法下拉")
    private List<OptionDto> anesthesiaMethodOptions;

    /** 是/否下拉。 */
    @Schema(description = "是/否下拉")
    private List<OptionDto> yesNoOptions;

    /** 频次下拉（与医嘱开立同口径，cus_frequency）。 */
    @Schema(description = "频次下拉")
    private List<OptionDto> rateOptions;

    /** 用法/给药途径下拉（药品开立）。 */
    @Schema(description = "用法下拉")
    private List<OptionDto> methodOptions;

    /**
     * 单次剂量单位下拉（术语 {@code dose_unit}）。
     *
     * <p>麻醉药品不按剂量单位换算总量，开立端可自由改选并按名称/码检索。</p>
     */
    @Schema(description = "单次剂量单位下拉（dose_unit）")
    private List<OptionDto> doseUnitOptions;

    /**
     * 麻醉医师下拉（激活 {@code ROLE_ANESTHETIST} ∪ 有住院出诊科室的 {@code ROLE_DOCTOR}；
     * 排除平台 admin；含 {@code pyStr}/{@code wbStr} 供拼音检索）。
     */
    @Schema(description = "麻醉医师下拉（麻醉师+住院出诊医生，含拼音）")
    private List<OptionDto> anesthetistOptions;

    /**
     * 巡回护士下拉（激活 {@code ROLE_CIRCULATING_NURSE}；排除平台 admin）。
     *
     * <p>病案首页手术行护士列与手麻场景同池；无巡回护士岗时为空。</p>
     */
    @Schema(description = "巡回护士下拉")
    private List<OptionDto> circulatingNurseOptions;
}
