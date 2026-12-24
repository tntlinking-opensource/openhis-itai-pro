/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.doctorstation.surgeryanesth.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.application.inpatient.doctorstation.surgeryanesth.dto.AnesthesiaApplyFormLineRequest;
import com.zxplat.application.inpatient.doctorstation.surgeryanesth.dto.PlannedSurgeryFieldsDto;
import com.zxplat.application.inpatient.doctorstation.surgeryanesth.dto.SurgeryApplyFormLineRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * AS-IP-DOR-012 请求：SaveSurgeryApplyForm。
 *
 * <p>手术横表可带麻醉方法/麻醉医师（供麻醉页选关联手术时带回）；
 * <strong>禁止</strong>再通过 {@code nestAnesthesia} 从手术侧嵌套生成麻醉申请——关联仅麻醉→手术。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "SaveSurgeryApplyFormRequest")
public class SaveSurgeryApplyFormRequest {

    /** 就诊标识。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "就诊标识", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long encounterId;

    /** 编辑时旧申请单号。 */
    @Schema(description = "编辑时旧申请单号", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private String previousPrescriptionNo;

    /** 申请行（术式 + 术前嘱托）。 */
    @Schema(description = "申请行", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<SurgeryApplyFormLineRequest> lines;

    /**
     * 计划字段（拟手术时间/级别/切口/麻醉方法/拟人员等）。
     *
     * <p>麻醉方法与麻醉医师可写在手术行上，供麻醉申请选「关联手术」时带回并可改。</p>
     */
    @Schema(description = "计划字段", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private PlannedSurgeryFieldsDto planned;

    /**
     * 已废弃：手术侧嵌套生成麻醉。
     *
     * <p>传 {@code true} 时服务端拒绝；请改在麻醉申请中关联手术。</p>
     *
     * @deprecated 仅麻醉→手术单向关联
     */
    @Deprecated
    @Schema(description = "已废弃：是否嵌套生成麻醉申请", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private Boolean nestAnesthesia;

    /**
     * 已废弃：嵌套麻醉明细行。
     *
     * <p>与 {@code nestAnesthesia} 一并忽略/拒绝。</p>
     *
     * @deprecated 仅麻醉→手术单向关联
     */
    @Deprecated
    @Schema(description = "已废弃：嵌套麻醉明细行", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private List<AnesthesiaApplyFormLineRequest> anesthesiaLines;
}
