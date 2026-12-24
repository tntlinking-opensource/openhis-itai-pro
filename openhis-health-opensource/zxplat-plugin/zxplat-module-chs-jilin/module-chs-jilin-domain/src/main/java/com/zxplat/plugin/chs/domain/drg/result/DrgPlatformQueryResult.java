/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.drg.result;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * DRG/DIP/结算清单质控平台查询统一出参。
 *
 * <p>行数据以平台字段名透传（Map），便于联调与后续页面/病案/外系统复用；不落库。</p>
 */
@Data
@Accessors(chain = true)
public class DrgPlatformQueryResult {

    /** 交易编号（3604/3605/3606/3607/4104）。 */
    private String infno;

    /** 平台返回码；{@code 0} 表示成功。 */
    private String infcode;

    /** 是否成功（infcode=0）。 */
    private boolean success;

    /** 平台错误信息。 */
    private String errMsg;

    /** 平台警告信息。 */
    private String warnMsg;

    /**
     * 主列表行（3605/3606/3607/4104 的分组或质控行；含嵌套明细字段时保留在行内 Map）。
     */
    private List<Map<String, Object>> rows = new ArrayList<>();

    /** 【3604】预结算基金分项列表（节点 {@code preSetl_invy_evt_list}）。 */
    private List<Map<String, Object>> preSetlInvyEvtList = new ArrayList<>();

    /** 【3604】申请审核意见列表（节点 {@code appy_chk_opnn_evt_list}）。 */
    private List<Map<String, Object>> appyChkOpnnEvtList = new ArrayList<>();
}
