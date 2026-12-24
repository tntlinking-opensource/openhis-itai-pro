/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.doctorstation.surgeryanesth.response;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * AS-IP-DOR-012 响应：SaveSurgeryApplyForm。
 */
@Data
@Accessors(chain = true)
@Schema(description = "SaveSurgeryApplyFormResponse")
public class SaveSurgeryApplyFormResponse {

    /** 申请单号。 */
    @Schema(description = "申请单号")
    private String prescriptionNo;

    /** 服务申请主键列表。 */
    @JsonSerialize(contentUsing = ToStringSerializer.class)
    @Schema(description = "服务申请主键列表")
    private List<Long> serviceRequestIds;

    /**
     * 麻醉侧已回写到本手术的 AA 单号（只读回显）。
     *
     * <p>本 IF 不再从手术侧新建麻醉；编辑重存时原样保留既有关联指针。</p>
     */
    @Schema(description = "麻醉侧已关联的 AA 单号（只读）")
    private String nestedAnesthesiaPrescriptionNo;
}
