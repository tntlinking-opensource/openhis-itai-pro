/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.infrastructure.integration.insurance.medcas.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 4402 住院医嘱单行（与平台字段一一对应）。
 */
@Data
public class MedcasOrderRow {

    /** 就医流水号。 */
    @JsonProperty("mdtrt_sn")
    private String mdtrtSn;

    /** 医保就诊 ID。 */
    @JsonProperty("mdtrt_id")
    private String mdtrtId;

    /** 医保人员编号。 */
    @JsonProperty("psn_no")
    private String psnNo;

    /** 住院床号。 */
    @JsonProperty("ipt_bedno")
    private String iptBedno;

    /** 医嘱号。 */
    @JsonProperty("drord_no")
    private String drordNo;

    /** 下达科室代码（医保科室码）。 */
    @JsonProperty("isu_dept_code")
    private String isuDeptCode;

    /** 医嘱下达时间。 */
    @JsonProperty("drord_isu_no")
    private String drordIsuNo;

    /** 执行科室代码（医保科室码）。 */
    @JsonProperty("exe_dept_code")
    private String exeDeptCode;

    /** 执行科室名称。 */
    @JsonProperty("exedept_name")
    private String exedeptName;

    /** 医嘱审核人姓名。 */
    @JsonProperty("drord_chker_name")
    private String drordChkerName;

    /** 医嘱执行人姓名（与审核人同口径）。 */
    @JsonProperty("drord_ptr_name")
    private String drordPtrName;

    /** 医嘱组号。 */
    @JsonProperty("drord_grpno")
    private String drordGrpno;

    /** 医嘱类别（1 临时 / 2 长期 / 3 备用）。 */
    @JsonProperty("drord_type")
    private String drordType;

    /** 医嘱项目分类代码。 */
    @JsonProperty("drord_item_type")
    private String drordItemType;

    /** 医嘱项目分类名称。 */
    @JsonProperty("drord_item_name")
    private String drordItemName;

    /** 医嘱明细代码。 */
    @JsonProperty("drord_detl_code")
    private String drordDetlCode;

    /** 医嘱明细名称。 */
    @JsonProperty("drord_detl_name")
    private String drordDetlName;

    /** 药物类型代码。 */
    @JsonProperty("medn_type_code")
    private String mednTypeCode;

    /** 药物类型名称。 */
    @JsonProperty("medn_type_name")
    private String mednTypeName;

    /** 药品剂型代码。 */
    @JsonProperty("drug_dosform")
    private String drugDosform;

    /** 药品剂型名称。 */
    @JsonProperty("drug_dosform_name")
    private String drugDosformName;

    /** 药品规格。 */
    @JsonProperty("drug_spec")
    private String drugSpec;

    /** 发药数量。 */
    @JsonProperty("dismed_cnt")
    private BigDecimal dismedCnt;

    /** 发药数量单位。 */
    @JsonProperty("dismed_cnt_unt")
    private String dismedCntUnt;

    /** 药物使用频率。 */
    @JsonProperty("medn_use_frqu")
    private String mednUseFrqu;

    /** 药物使用-剂量单位。 */
    @JsonProperty("medn_used_dosunt")
    private String mednUsedDosunt;

    /** 药物使用-次剂量。 */
    @JsonProperty("drug_used_sdose")
    private BigDecimal drugUsedSdose;

    /** 药物使用-总剂量。 */
    @JsonProperty("drug_used_idose")
    private BigDecimal drugUsedIdose;

    /** 药物使用-途径代码。 */
    @JsonProperty("drug_used_way_code")
    private String drugUsedWayCode;

    /** 药物使用-途径名称。 */
    @JsonProperty("drug_used_way")
    private String drugUsedWay;

    /** 用药天数。 */
    @JsonProperty("medc_days")
    private BigDecimal medcDays;

    /** 用药开始时间。 */
    @JsonProperty("medc_begntime")
    private String medcBegntime;

    /** 用药停止时间。 */
    @JsonProperty("medc_endtime")
    private String medcEndtime;

    /** 皮试判别（0 否 / 1 是）。 */
    @JsonProperty("skintst_dicm")
    private String skintstDicm;

    /** 草药脚注。 */
    @JsonProperty("tcmherb_foote")
    private String tcmherbFoote;

    /** 医嘱结束时间。 */
    @JsonProperty("drord_endtime")
    private String drordEndtime;

    /** 住院科室代码（医保科别码）。 */
    @JsonProperty("ipt_dept_code")
    private String iptDeptCode;

    /** 定点医疗机构编号（H 开头）。 */
    @JsonProperty("medins_orgcode")
    private String medinsOrgcode;

    /** 统一采购药品标志（0 否 / 1 是）。 */
    @JsonProperty("unif_purc_drug_flag")
    private String unifPurcDrugFlag;

    /** 药品管理平台代码。 */
    @JsonProperty("drug_mgt_plaf_code")
    private String drugMgtPlafCode;

    /** 药品采购代码（国家药品编码）。 */
    @JsonProperty("drug_purc_code")
    private String drugPurcCode;

    /** 基本药物标志（1 是 / 2 否）。 */
    @JsonProperty("bas_medn_flag")
    private String basMednFlag;

    /** 有效标志（1 有效 / 0 作废）。 */
    @JsonProperty("vali_flag")
    private String valiFlag;

    /** 病案医嘱明细 ID（院内 req 主键字符串）。 */
    @JsonProperty("medcas_drord_detl_id")
    private String medcasDrordDetlId;
}