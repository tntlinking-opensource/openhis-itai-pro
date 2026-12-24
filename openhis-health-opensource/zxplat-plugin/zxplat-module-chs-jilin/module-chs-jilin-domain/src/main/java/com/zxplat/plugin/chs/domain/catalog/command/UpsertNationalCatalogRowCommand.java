/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.catalog.command;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 国家目录镜像 upsert 单行入参312/1301 解析后写入域层） */
@Data
public class UpsertNationalCatalogRowCommand {

    private String listType;
    private String hilistCode;
    private String hilistName;
    private String chrgitmLv;
    private String lmtUsedFlag;
    private LocalDate begndate;
    private LocalDate enddate;
    private String valiFlag;
    private String pinyin;
    private String spec;
    private String dosform;
    private String aprvno;
    private String prodentpName;
    private String sourceInfno;
    private LocalDateTime updtTime;
    private String rawJson;

    /** 1301 最小包装数量（规范第 42 列） */
    private String minPacCnt;

    /** 1301 最小包装单位（规范第 43 列） */
    private String minPacunt;

    /** 1301 最小制剂单位（规范第 44 列） */
    private String minPrepunt;

    /** 1301 最小计价单位（规范第 49 列） */
    private String minPrcunt;

    /** 1301 文件查询号（与游last_file_qury_no 一致） */
    private String sourceFileQuryNo;

    /** 1301 TXT 行号（从 1 起） */
    private Integer sourceLineNo;

    /** 1305 计价单位（规范第 2 列 / raw[1]） */
    private String medServPricUnit;

    /** 1305 计价单位名称（第 3 列 / raw[2]） */
    private String medServPricUnitName;

    /** 1305 诊疗项目说明（第 4 列 / raw[3]） */
    private String medServItemDesc;

    /** 1305 诊疗除外内容（第 5 列 / raw[4]） */
    private String medServExcluded;

    /** 1305 诊疗项目内涵（第 6 列 / raw[5]） */
    private String medServConnotation;

    /** 1305 服务项目类别（第 9 列 / raw[8]） */
    private String medServCategory;

    /** 1305 项目说明（第 11 列 / raw[10]） */
    private String medServProjNote;
}
