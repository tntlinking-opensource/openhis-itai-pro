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
 * 读取「住院病例是否自动提交归档」全局开关。
 *
 * <p>对应 {@link SettingDefinitionEnum#INPATIENT_CASE_AUTO_SUBMIT_ARCHIVE_SWITCH}；
 * 开启后定时任务在结算满 72 小时自动将草稿住院文书与病案主档提交归档审批。</p>
 */
@Component
@RequiredArgsConstructor
public class InpatientCaseAutoSubmitArchiveSettingResolver {

    /** 全局设置管理器。 */
    private final SettingManager settingManager;

    /**
     * 当前租户上下文下是否启用住院病例/病案自动提交归档。
     *
     * @return {@code true} 表示值为 {@link GeneralSharedConstants#SETTING_SWITCH_ON}；缺省/非 1 为 false
     */
    public boolean isEnabled() {
        String value = this.settingManager.getEffectiveValue(
            SettingDefinitionEnum.INPATIENT_CASE_AUTO_SUBMIT_ARCHIVE_SWITCH.getName());
        // 未配置或空值：与种子默认「关」一致
        if (value == null) {
            return false;
        }
        return GeneralSharedConstants.SETTING_SWITCH_ON.equals(value.trim());
    }
}
