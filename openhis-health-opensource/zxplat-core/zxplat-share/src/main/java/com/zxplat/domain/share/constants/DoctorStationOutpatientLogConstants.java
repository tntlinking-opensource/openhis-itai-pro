/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.constants;

/**
 * 门诊医生站「日志」应用层业务常量（AS-OP-DOR-012 / IF-DOR-40～41）。
 */
public interface DoctorStationOutpatientLogConstants {

    /**
     * 未选就诊/患者或串患者。
     */
    String EX_DOR_LOG_101 = "EX-DOR-LOG-101";

    /**
     * 日志加载失败。
     */
    String EX_DOR_LOG_102 = "EX-DOR-LOG-102";

    /**
     * 可见必填缺失。
     */
    String EX_DOR_LOG_103 = "EX-DOR-LOG-103";

    /**
     * 患者主档校验失败。
     */
    String EX_DOR_LOG_104 = "EX-DOR-LOG-104";

    /**
     * 日志保存失败。
     */
    String EX_DOR_LOG_105 = "EX-DOR-LOG-105";

    /**
     * EX-DOR-LOG-101 用户提示。
     */
    String MSG_SELECT_PATIENT = "请先选择患者";

    /**
     * EX-DOR-LOG-102 用户提示。
     */
    String MSG_LOAD_FAILED = "日志加载失败";

    /**
     * EX-DOR-LOG-103 用户提示。
     */
    String MSG_REQUIRED_MISSING = "请完整填写日志必填项";

    /**
     * EX-DOR-LOG-104 用户提示。
     */
    String MSG_PATIENT_PROFILE_FAILED = "患者信息校验失败（如身份证冲突）";

    /**
     * EX-DOR-LOG-105 用户提示。
     */
    String MSG_SAVE_FAILED = "日志保存失败";

    /**
     * 仅填初步诊断文案、无诊断定义且当前无主诊时无法落库（须诊断页选目录或带 conditionDefinitionId）。
     */
    String MSG_PRELIMINARY_DEFINITION_REQUIRED = "请先在诊断页选择初步诊断，或从诊断目录选择后再保存日志";
}
