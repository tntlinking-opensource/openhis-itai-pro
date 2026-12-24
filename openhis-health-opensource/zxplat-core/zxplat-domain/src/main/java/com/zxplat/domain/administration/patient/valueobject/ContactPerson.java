/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.patient.valueobject;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.Getter;
import lombok.Setter;

/**
 * 患者联系人值对象。
 */
@Getter
@Setter
@Embeddable
public class ContactPerson {

    /**
     * 联系人姓名。
     */
    @Column(name = "link_name")
    private String name;

    /**
     * 关系编码。
     */
    @Column(name = "link_relation_code")
    private Integer relationCode;

    /**
     * 联系电话。
     */
    @Column(name = "link_telcom")
    private String telcom;

    /**
     * 联系人地址（紧急联系人住址；对齐病案 {@code coner_addr}）。
     */
    @Column(name = "link_addr", length = 500)
    private String address;
}
