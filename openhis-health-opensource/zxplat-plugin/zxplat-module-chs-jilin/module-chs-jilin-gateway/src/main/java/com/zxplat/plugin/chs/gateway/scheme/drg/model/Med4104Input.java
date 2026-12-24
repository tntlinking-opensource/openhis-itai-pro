/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.gateway.scheme.drg.model;

import com.alibaba.fastjson2.annotation.JSONField;
import com.zxplat.plugin.chs.gateway.scheme.common.model.wrapper.ChsDataInput;
import lombok.Data;
import lombok.experimental.Accessors;

/** 【4104】医疗保障基金结算清单质控结果查询 input。 */
public class Med4104Input extends ChsDataInput<Med4104Input.Med4104Data> {

    /** 4104 input.data */
    @Data
    @Accessors(chain = true)
    public static class Med4104Data {

        /** 结算年月 yyyyMM。 */
        @JSONField(name = "setl_ym")
        private String setlYm;

        /** 结算 ID。 */
        @JSONField(name = "setl_id")
        private String setlId;

        /** 人员编号。 */
        @JSONField(name = "psn_no")
        private String psnNo;

        /** 错误等级。 */
        @JSONField(name = "err_lv")
        private String errLv;

        /** 回退标志。 */
        @JSONField(name = "retn_flag")
        private String retnFlag;

        /** 当前页数。 */
        @JSONField(name = "page_num")
        private Integer pageNum;

        /** 本页数据量。 */
        @JSONField(name = "page_size")
        private Integer pageSize;
    }
}
