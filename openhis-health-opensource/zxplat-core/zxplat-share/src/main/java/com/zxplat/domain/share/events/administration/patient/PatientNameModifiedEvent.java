/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.events.administration.patient;

import com.zxplat.domain.share.constants.AggregateTypeConstants;
import com.zxplat.framework.core.domain.event.DomainEvent;
import lombok.Getter;
import lombok.Setter;

/**
 * 患者姓名（及检索码）窄写更新事件。
 *
 * <p>挂号复用纠偏等路径触发，不表示全档案 {@code modifyPatientProfile}。</p>
 */
@Getter
@Setter
public class PatientNameModifiedEvent extends DomainEvent {

    /**
     * 更新后的患者姓名。
     */
    private String name;

    /**
     * 无参构造函数。
     */
    public PatientNameModifiedEvent() {
        super();
    }

    /**
     * 事件构造函数。
     *
     * @param patientId 患者标识
     * @param name 更新后的姓名
     */
    public PatientNameModifiedEvent(Long patientId, String name) {
        super(patientId, AggregateTypeConstants.PATIENT);
        this.name = name;
    }
}
