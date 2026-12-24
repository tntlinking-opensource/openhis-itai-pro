/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.diagnosis.vitalsign.enums;

import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;

/**
 * 护理子单据种类（主表 {@code doc_kind}；与 {@link VitalSignTypeEnum#NURSING_RECORD} 搭配）。
 */
public enum NursingDocKindEnum {

    /** 护理记录单。 */
    RECORD("RECORD", "护理记录单"),

    /** 护理评估单。 */
    ASSESSMENT("ASSESSMENT", "护理评估单"),

    /** 血糖监测表（一天一行，时段值进 item_json）。 */
    GLUCOSE("GLUCOSE", "血糖监测表"),

    /** 引流管护理记录单（一天一行，管抬头+日观测进 item_json）。 */
    DRAINAGE("DRAINAGE", "引流管护理记录单");

    private final String code;
    private final String display;

    NursingDocKindEnum(String code, String display) {
        this.code = code;
        this.display = display;
    }

    /**
     * 持久化 code。
     *
     * @return code
     */
    public String getCode() {
        return code;
    }

    /**
     * 展示名。
     *
     * @return 中文名
     */
    public String getDisplay() {
        return display;
    }

    /**
     * 解析 code；空白视为 {@link #RECORD}；非法抛业务异常。
     *
     * @param code 入参 code
     * @return 枚举
     */
    public static NursingDocKindEnum fromCodeOrDefaultRecord(String code) {
        // 业务分支：写侧空白视为护理记录单，兼容历史未传 doc_kind
        if (StringUtils.isEmpty(code)) {
            return RECORD;
        }
        for (NursingDocKindEnum item : values()) {
            // 业务分支：命中已知 code 则返回对应子单据
            if (item.code.equals(code)) {
                return item;
            }
        }
        throw new BusinessException(ErrorCodeConstants.VITAL_SIGN_INVALID_ARGUMENT, "非法护理单据种类: " + code);
    }
}
