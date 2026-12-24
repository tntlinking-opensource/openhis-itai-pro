/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.encounter.command;

import lombok.Getter;
import lombok.Setter;

/**
 * 更正门诊挂号科室与/或挂号医生。
 *
 * <p>改的是挂号时选错的就诊科室或意向医生；不改就诊状态、不重占号源、不改接诊医生。</p>
 * <p>{@code practitionerId} 为 null 表示清空活动 {@code REGISTRATION_DOCTOR}；有值则替换为该医师。</p>
 */
@Getter
@Setter
public class CorrectOutpatientRegistrationDepartmentCommand {

    /** 门诊就诊主键。 */
    private Long encounterId;

    /** 目标门诊科室主键，写入就诊 {@code organization_id}；可与当前相同（仅改医生时）。 */
    private Long departmentId;

    /**
     * 目标挂号医生主键；null 表示清空活动挂号医生参与者。
     */
    private Long practitionerId;

    /**
     * 院点放宽同日同科多挂时为 true，领域侧跳过同日同科占名额断言。
     */
    private Boolean skipSameDaySameDeptDuplicateCheck;
}
