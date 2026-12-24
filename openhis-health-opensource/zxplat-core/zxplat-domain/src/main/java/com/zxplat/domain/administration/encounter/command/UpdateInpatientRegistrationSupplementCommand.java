/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.encounter.command;

import lombok.Getter;
import lombok.Setter;

/**
 * 住院登记后补录就诊侧补充项（入院途径/治疗类别/病情优先级/主治医生）。
 *
 * <p>不改科室病区床、不改就诊状态；供款员在「查看」弹窗继续完善与病案首页对齐的字段。</p>
 */
@Getter
@Setter
public class UpdateInpatientRegistrationSupplementCommand {

    /** 住院就诊主键。 */
    private Long encounterId;

    /** 入院途径 code（与病案 adm_way 同字典）；null=不改。 */
    private String inWayCode;

    /**
     * 治疗类别字典码（医保 {@code trt_type}）；null=不改；空串经 trim 后清空。
     */
    private String trtTypeCode;

    /** 病情优先级 code；null=不改。 */
    private String priorityEnum;

    /** 主治医生医务人员主键；null=不改，传空语义由调用方决定是否清空（本命令不支持清空）。 */
    private Long attendingDoctorId;

    /** 操作人。 */
    private Long operatorId;
}
