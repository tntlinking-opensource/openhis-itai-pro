/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.nursingrecord.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 引流管护理记录单一日载荷（IF 出参；库内写入明细 {@code item_json}，禁止透出 JSON 串）。
 *
 * <p>抬头字段（管类型/置拔管/闭式引流）可在日行冗余；日观测含引流量、颜色、性状、通畅、固定、敷料。</p>
 */
@Data
@Schema(description = "引流管护理记录单一日载荷")
public class NursingDrainagePayloadDto {

    /** 科室类型（内科/外科）。 */
    @Schema(description = "科室类型")
    private String departmentType;

    /** 引流管类型多选（纸质勾选项文案）。 */
    @Schema(description = "引流管类型")
    private List<String> tubeTypes = new ArrayList<>();

    /** 引流管类型「其他」手输。 */
    @Schema(description = "引流管类型其他")
    private String tubeTypeOther;

    /** 置管日期 yyyy-MM-dd。 */
    @Schema(description = "置管日期")
    private String insertDate;

    /** 拔管日期 yyyy-MM-dd。 */
    @Schema(description = "拔管日期")
    private String removeDate;

    /** 是否闭式引流（是/否）。 */
    @Schema(description = "是否闭式引流")
    private String closedDrainage;

    /** 闭式引流日期 yyyy-MM-dd（勾选「是」时可填）。 */
    @Schema(description = "闭式引流日期")
    private String closedDrainageDate;

    /** 引流量（ml）。 */
    @Schema(description = "引流量ml")
    private String volumeMl;

    /** 颜色多选（纸质勾选项文案）。 */
    @Schema(description = "颜色")
    private List<String> colors = new ArrayList<>();

    /** 性状（有浑浊度/有絮状物/无）。 */
    @Schema(description = "性状")
    private String character;

    /** 通畅情况（是/否）。 */
    @Schema(description = "通畅情况")
    private String patency;

    /** 固定情况（完好/脱落）。 */
    @Schema(description = "固定情况")
    private String fixation;

    /** 敷料情况（有渗出/无渗出）。 */
    @Schema(description = "敷料情况")
    private String dressing;
}
