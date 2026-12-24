/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.mrms;

import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.framework.setting.domain.SettingDefinitionEnum;
import com.zxplat.framework.setting.domain.service.SettingManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 读取「门诊病例是否自动提交归档」全局开关。
 *
 * <p>对应 {@link SettingDefinitionEnum#OUTPATIENT_CASE_AUTO_SUBMIT_ARCHIVE_SWITCH}；
 * 开启后定时任务在接诊满 24 小时自动将草稿文书提交归档审批。</p>
 */
@Component
@RequiredArgsConstructor
public class OutpatientCaseAutoSubmitArchiveSettingResolver {

    /** 全局设置管理器。 */
    private final SettingManager settingManager;

    /**
     * 当前租户上下文下是否启用门诊病例自动提交归档。
     *
     * @return {@code true} 表示值为 {@link GeneralSharedConstants#SETTING_SWITCH_ON}；缺省/非 1 为 false
     */
    public boolean isEnabled() {
        String value = this.settingManager.getEffectiveValue(
            SettingDefinitionEnum.OUTPATIENT_CASE_AUTO_SUBMIT_ARCHIVE_SWITCH.getName());
        // 未配置或空值：与种子默认「关」一致
        if (value == null) {
            return false;
        }
        return GeneralSharedConstants.SETTING_SWITCH_ON.equals(value.trim());
    }
}
