/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.infrastructure.integration.emr.ExtensionOut;

import lombok.Data;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 4701 电子病历上传：EMR 侧按 {@code chsKeys} 抽取后的节点结果。
 *
 * <p>键为医保参数代码（如 {@code chfcomp}），不含节点前缀；{@code adminfo} 为单行，其余节点为多行。
 * 值已按定义 {@code from=code|label} 取码或取名。</p>
 */
@Data
@Accessors(chain = true)
public class EmrChsUploadAssembleExtensionOut {

    /** 入院信息单行（adminfo）。 */
    private Map<String, Object> adminfo = new LinkedHashMap<>();

    /** 诊断多行（diseinfo）。 */
    private List<Map<String, Object>> diseinfo = new ArrayList<>();

    /** 病程多行（coursrinfo）。 */
    private List<Map<String, Object>> coursrinfo = new ArrayList<>();

    /** 手术/围术期多行（oprninfo）。 */
    private List<Map<String, Object>> oprninfo = new ArrayList<>();

    /** 抢救多行（rescinfo）。 */
    private List<Map<String, Object>> rescinfo = new ArrayList<>();

    /** 死亡多行（dieinfo）。 */
    private List<Map<String, Object>> dieinfo = new ArrayList<>();

    /** 出院小结多行（dscginfo）。 */
    private List<Map<String, Object>> dscginfo = new ArrayList<>();

    /** 参与抽取的文书份数（有正文、不限归档状态）；0 表示无已写病历。 */
    private int sourceDocumentCount;
}
