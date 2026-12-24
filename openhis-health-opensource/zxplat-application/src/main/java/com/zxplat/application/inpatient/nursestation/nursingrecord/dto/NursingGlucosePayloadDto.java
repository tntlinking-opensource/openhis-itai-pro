/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.nursingrecord.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 血糖监测表一日时段载荷（IF 出参；库内写入明细 {@code item_json}，禁止透出 JSON 串）。
 *
 * <p>纸质列：空腹、早餐后 2H、午餐前、午餐后 2H、晚餐前、晚餐后 2H、睡前。</p>
 */
@Data
@Schema(description = "血糖监测表一日时段载荷")
public class NursingGlucosePayloadDto {

    /** 空腹血糖。 */
    @Schema(description = "空腹")
    private String fasting;

    /** 早餐后 2 小时血糖。 */
    @Schema(description = "早餐后2H")
    private String afterBreakfast2h;

    /** 午餐前血糖。 */
    @Schema(description = "午餐前")
    private String beforeLunch;

    /** 午餐后 2 小时血糖。 */
    @Schema(description = "午餐后2H")
    private String afterLunch2h;

    /** 晚餐前血糖。 */
    @Schema(description = "晚餐前")
    private String beforeDinner;

    /** 晚餐后 2 小时血糖。 */
    @Schema(description = "晚餐后2H")
    private String afterDinner2h;

    /** 睡前血糖。 */
    @Schema(description = "睡前")
    private String beforeSleep;
}
