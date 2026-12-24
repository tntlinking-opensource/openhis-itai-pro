/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.medicaltech.execution.request;

import com.zxplat.application.shared.pagination.AbstractHealthPageRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * 分页查询医技患者队列请求（AS-MT-EXE-001 IF-MT-EXE-01）。
 *
 * <p>关键字与日期窗继承 {@link AbstractHealthPageRequest}
 * （{@code keyword}/{@code startDate}/{@code endDate}）。
 * 门诊按结算 {@code entered_date}，住院按入院 {@code start_time}
 * （前端门诊默认近一周、住院默认近一个月，BR-MT-EXE-002）。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
@Schema(description = "分页查询医技患者队列请求")
public class PageMedicalTechPatientQueueRequest extends AbstractHealthPageRequest {

    /** 就诊类别 scope：{@code OUTPATIENT} / {@code INPATIENT}。 */
    @Schema(description = "就诊类别 scope", requiredMode = Schema.RequiredMode.REQUIRED)
    private String encounterScope;

    /** true=再收窄「仍有本站待发耗材」；单开本站待发耗材亦可进队（BR-MT-EXE-002/003）。 */
    @Schema(description = "仅待发耗材（本站耗材房挂靠登录 TECH 可见轴）")
    private Boolean pendingDeviceOnly;

    /**
     * 队列执行态筛选：{@code PENDING}（待执行）/ {@code EXECUTED}（已执行）。
     *
     * <p>空或非法时不按执行态收窄。按<strong>项目</strong>分桶（非整单做完才进已执行）：
     * 待执行=仍有尚可执行诊疗（门诊另含待发耗材）；已执行=仍有已做满诊疗（门诊另含非待发耗材）；
     * 住院仅看诊疗。同一就诊可同时进两桶。对齐 BR-MT-EXE-023。</p>
     */
    @Schema(description = "队列执行态 PENDING/EXECUTED（按项目分桶）")
    private String executionQueueFilter;

    /**
     * 住院在院态筛选（仅住院生效）：{@code IN_HOSPITAL}（默认）/ {@code NOT_IN_HOSPITAL}（已出院）。
     *
     * <p>空或非法时按在院处理；门诊忽略。</p>
     */
    @Schema(description = "住院在院态筛选 IN_HOSPITAL/NOT_IN_HOSPITAL")
    private String inpatientStayFilter;
}
