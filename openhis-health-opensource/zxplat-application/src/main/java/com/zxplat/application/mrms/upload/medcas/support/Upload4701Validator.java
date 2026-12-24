/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.mrms.upload.medcas.support;

import com.zxplat.domain.share.constants.MrmsErrorCodes;
import com.zxplat.framework.core.application.exception.BusinessException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * 4701 组装结果业务校验（上传前）。
 *
 * <p>只校验平台入参的结构性前提：存在入院信息、医保就诊标识齐全；病历字段内容是否必填由平台判定，
 * 院内不替临床补值。</p>
 */
public final class Upload4701Validator {

    /**
     * 禁止实例化：仅静态校验方法。
     */
    private Upload4701Validator() {
    }

    /**
     * 判断组装结果是否无任何可传内容。
     *
     * @param input 4701 input
     * @return 空则 true
     */
    public static boolean isEmpty(Map<String, Object> input) {
        return input == null || input.isEmpty();
    }

    /**
     * 校验 4701 入参可上传性。
     *
     * @param input 4701 input（节点名 → 单行 Map / 多行 List）
     * @param insurancePatient 是否医保患者（决定 mdtrt_id/psn_no 必填）
     */
    public static void validate(Map<String, Object> input, boolean insurancePatient) {
        // 无任何节点内容：没有已写病历或未抽到医保键值
        if (isEmpty(input)) {
            throw new BusinessException(MrmsErrorCodes.UPLOAD_ASSEMBLE_VALIDATION, "4701 无电子病历可上传");
        }
        List<String> errors = new ArrayList<>();
        Object adminfoRaw = input.get("adminfo");
        // 入院信息为单行必传节点
        if (!(adminfoRaw instanceof Map<?, ?> adminfo) || adminfo.isEmpty()) {
            errors.add("缺入院信息（adminfo），请确认入院记录已填写且元数据已配置医保键");
        } else {
            // 就医流水号为 4701 主键，所有患者必填
            if (trimToNull(asText(adminfo.get("mdtrt_sn"))) == null) {
                errors.add("adminfo 缺 mdtrt_sn");
            }
            // 医保患者：须带就诊 ID 与人员编号
            if (insurancePatient) {
                // 医保就诊 ID 缺失
                if (trimToNull(asText(adminfo.get("mdtrt_id"))) == null) {
                    errors.add("adminfo 缺 mdtrt_id");
                }
                // 人员编号缺失
                if (trimToNull(asText(adminfo.get("psn_no"))) == null) {
                    errors.add("adminfo 缺 psn_no");
                }
            }
        }
        // 汇总全部缺项一次性报出，便于临床补齐
        if (!errors.isEmpty()) {
            throw new BusinessException(
                    MrmsErrorCodes.UPLOAD_ASSEMBLE_VALIDATION,
                    String.join("；", errors));
        }
    }

    /**
     * 任意值转文本。
     *
     * @param value 值
     * @return 文本；null 返回 null
     */
    private static String asText(Object value) {
        // 空值无文本
        if (value == null) {
            return null;
        }
        return String.valueOf(value);
    }
}
