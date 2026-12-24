/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.nursingrecord.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 护理评估单选 + 补充说明（对齐纸质「无/有 + 注明」等）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "护理评估单选组")
public class NursingAssessmentCheckboxGroupDto {

    /** 选中项展示文案（与纸质勾选项一致，落库即展示值）。 */
    @Schema(description = "选中项")
    private String value;

    /** 补充说明：既往史注明、吸烟支/日、皮肤部位、辅助睡眠药物名等。 */
    @Schema(description = "补充说明")
    private String detail;

    /** 多选子项（过敏物质：碘剂/酒精/海鲜/橡胶/其他）；无子项时为空列表。 */
    @Schema(description = "多选子项")
    private List<String> items = new ArrayList<>();
}
