/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.emr.bridge.integration.mrms;

import com.zxplat.domain.infrastructure.integration.emr.EmrAdmissionConditionExtension;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * {@link EmrAdmissionConditionExtension} 实现：从 EMR 文书结构化内容解析入院病情。
 *
 * <p>现行正文为 Canvas 信封；服务端按 conceptId 解析入院病情尚未实现，当前恒返回空映射。</p>
 */
@ConditionalOnClass(name = "com.zxplat.plugin.emr.domain.document.entity.Document")
@Component
@Primary
@RequiredArgsConstructor
public class EmrAdmissionConditionExtensionImpl implements EmrAdmissionConditionExtension {

    /**
     * EMR classpath 已装配且本 Bean 已注册。
     *
     * @return 恒为 true
     */
    @Override
    public boolean isEnabled() {
        return true;
    }

    /**
     * 按就诊解析入院病情（ICD 编码 → adm_cond_type / adm_cond_code）。
     * Canvas 服务端解析未实现，恒返回空。
     *
     * @param encounterId 就诊主键
     * @return 诊断编码（大写）→ 入院病情码；无数据时空 Map
     */
    @Override
    public Map<String, String> resolveByEncounterId(Long encounterId) {
        return Map.of();
    }
}
