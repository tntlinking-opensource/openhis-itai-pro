/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.nursingrecord.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 通辽博德蒙医院护理评估单结构化载荷（对齐纸质图二；库内仍落 {@code item_json}，IF 禁止透出 JSON 串）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "护理评估单载荷")
public class NursingAssessmentPayloadDto {

    /** 姓名。 */
    @Schema(description = "姓名")
    private String name;

    /** 性别。 */
    @Schema(description = "性别")
    private String gender;

    /** 年龄。 */
    @Schema(description = "年龄")
    private String age;

    /** 科室。 */
    @Schema(description = "科室")
    private String department;

    /** 床号。 */
    @Schema(description = "床号")
    private String bedNo;

    /**
     * 病历号展示值（取患者主档 {@code busNo}；字段名历史兼容保留 inpatientNo）。
     */
    @Schema(description = "病历号（患者病历号）")
    private String inpatientNo;

    /** 民族。 */
    @Schema(description = "民族")
    private String ethnicity;

    /** 职业。 */
    @Schema(description = "职业")
    private String occupation;

    /** 文化程度。 */
    @Schema(description = "文化程度")
    private String education;

    /** 入院诊断。 */
    @Schema(description = "入院诊断")
    private String admissionDiagnosis;

    /** 入院时间。 */
    @Schema(description = "入院时间")
    private String admissionTime;

    /** 患者入院方式。 */
    @Schema(description = "患者入院方式")
    private String admissionMethod;

    /** 入院主诉。 */
    @Schema(description = "入院主诉")
    private String chiefComplaint;

    /** 体温。 */
    @Schema(description = "体温")
    private String temperature;

    /** 脉搏。 */
    @Schema(description = "脉搏")
    private String pulse;

    /** 呼吸。 */
    @Schema(description = "呼吸")
    private String respiratory;

    /** 血压。 */
    @Schema(description = "血压")
    private String bloodPressure;

    /** 体重。 */
    @Schema(description = "体重")
    private String weight;

    /** 身高。 */
    @Schema(description = "身高")
    private String height;

    /** 意识。 */
    @Schema(description = "意识")
    private String consciousness;

    /** 面部表情。 */
    @Schema(description = "面部表情")
    private String facialExpression;

    /** 精神状态。 */
    @Schema(description = "精神状态")
    private String mentalState;

    /** 语言沟通。 */
    @Schema(description = "语言沟通")
    private String language;

    /** 既往史：无/有；{@code detail} 为有则注明内容。 */
    @Schema(description = "既往史")
    @JsonDeserialize(using = NursingAssessmentCheckboxGroupFlexibleDeserializer.class)
    private NursingAssessmentCheckboxGroupDto pastHistory;

    /** 药物过敏史：无/有；{@code detail} 为过敏药物注明。 */
    @Schema(description = "药物过敏史")
    @JsonDeserialize(using = NursingAssessmentCheckboxGroupFlexibleDeserializer.class)
    private NursingAssessmentCheckboxGroupDto drugAllergy;

    /** 过敏物质：无/有 + {@code items} 子项（碘剂等）；{@code detail} 为其他注明。 */
    @Schema(description = "过敏物质")
    @JsonDeserialize(using = NursingAssessmentCheckboxGroupFlexibleDeserializer.class)
    private NursingAssessmentCheckboxGroupDto allergen;

    /**
     * 饮酒史：无/偶尔/经常；{@code detail} 为两/日。
     * 兼容历史 item_json 纯字符串。
     */
    @Schema(description = "饮酒史")
    @JsonDeserialize(using = NursingAssessmentCheckboxGroupFlexibleDeserializer.class)
    private NursingAssessmentCheckboxGroupDto drinking;

    /** 饮酒持续年数（纸质「持续___年」）。 */
    @Schema(description = "饮酒持续年数")
    private String drinkingYears;

    /** 吸烟史：无/偶尔/经常；{@code detail} 为支/日。 */
    @Schema(description = "吸烟史")
    @JsonDeserialize(using = NursingAssessmentCheckboxGroupFlexibleDeserializer.class)
    private NursingAssessmentCheckboxGroupDto smoking;

    /** 吸烟持续年数（纸质「持续___年」）。 */
    @Schema(description = "吸烟年数")
    private String smokingYears;

    /** 是否生活在吸烟环境中。 */
    @Schema(description = "是否生活在吸烟环境中")
    private String secondhandSmoke;

    /** 饮食。 */
    @Schema(description = "饮食")
    private String diet;

    /** 嗜好：无/甜食/咸食/其他；选其他时 {@code detail} 为注明。 */
    @Schema(description = "嗜好")
    @JsonDeserialize(using = NursingAssessmentCheckboxGroupFlexibleDeserializer.class)
    private NursingAssessmentCheckboxGroupDto preference;

    /** 营养。 */
    @Schema(description = "营养")
    private String nutrition;

    /** 口腔粘膜。 */
    @Schema(description = "口腔粘膜")
    private String oralMucosa;

    /** 食欲。 */
    @Schema(description = "食欲")
    private String appetite;

    /** 睡眠。 */
    @Schema(description = "睡眠")
    private String sleep;

    /** 辅助睡眠：无/有；{@code detail} 为药物名称。 */
    @Schema(description = "辅助睡眠")
    @JsonDeserialize(using = NursingAssessmentCheckboxGroupFlexibleDeserializer.class)
    private NursingAssessmentCheckboxGroupDto sleepAid;

    /** 自理程度。 */
    @Schema(description = "自理程度")
    private String selfCare;

    /** 活动：自如/受限；{@code detail} 为受限部位注明。 */
    @Schema(description = "活动")
    @JsonDeserialize(using = NursingAssessmentCheckboxGroupFlexibleDeserializer.class)
    private NursingAssessmentCheckboxGroupDto activity;

    /** 体位。 */
    @Schema(description = "体位")
    private String position;

    /** 皮肤颜色。 */
    @Schema(description = "皮肤颜色")
    private String skinColor;

    /**
     * 皮肤弹性勾选（正常/破裂/红斑/薄如纸/水肿）；{@code detail} 为部位。
     * 兼容历史 item_json 纯字符串。
     */
    @Schema(description = "皮肤弹性")
    @JsonDeserialize(using = NursingAssessmentCheckboxGroupFlexibleDeserializer.class)
    private NursingAssessmentCheckboxGroupDto skinElasticity;

    /** 皮肤弹性程度（纸质「程度」填写线）。 */
    @Schema(description = "皮肤弹性程度")
    private String skinElasticityDegree;

    /** 皮肤完整性勾选（完整/皮疹/出血点/破损）；{@code detail} 为部位。 */
    @Schema(description = "皮肤完整性")
    @JsonDeserialize(using = NursingAssessmentCheckboxGroupFlexibleDeserializer.class)
    private NursingAssessmentCheckboxGroupDto skinIntegrity;

    /** 皮肤完整性大小（纸质「大小」填写线）。 */
    @Schema(description = "皮肤完整性大小")
    private String skinIntegritySize;

    /** 排尿勾选文案（正常/潴留/失禁/尿频/尿急/少尿/留置导尿管）。 */
    @Schema(description = "排尿")
    private String urination;

    /** 尿管更换日期（留置导尿管时填写）。 */
    @Schema(description = "尿管更换日期")
    private String catheterReplaceDate;

    /** 排便勾选文案（正常/便秘/腹泻/失禁）。 */
    @Schema(description = "排便")
    private String defecation;

    /** 便秘天数（纸质「___天」）。 */
    @Schema(description = "便秘天数")
    private String constipationDays;

    /** 便秘次数（纸质「___次」）。 */
    @Schema(description = "便秘次数")
    private String constipationTimes;

    /** 末次排便时间（纸质填写线）。 */
    @Schema(description = "末次排便时间")
    private String lastDefecationTime;

    /** 腹泻频次（纸质「___次/日」）。 */
    @Schema(description = "腹泻次/日")
    private String diarrheaTimes;

    /** 造口部位。 */
    @Schema(description = "造口部位")
    private String stomaSite;

    /** 对疾病的认识。 */
    @Schema(description = "对疾病的认识")
    private String illnessAwareness;

    /** 照顾者对疾病的认识。 */
    @Schema(description = "照顾者对疾病的认识")
    private String caregiverAwareness;

    /** 入院宣教。 */
    @Schema(description = "入院宣教")
    private String admissionEducation;

    /**
     * 宣教方法多选（讲解/示范/视频/免费资料/讨论）。
     * 兼容历史 item_json 单字符串。
     */
    @Schema(description = "宣教方法")
    @JsonDeserialize(using = NursingAssessmentStringListFlexibleDeserializer.class)
    private List<String> educationMethod = new ArrayList<>();

    /**
     * 宣教对象多选（女儿/儿子/父亲/母亲/配偶/朋友/患者）。
     * 兼容历史 item_json 单字符串。
     */
    @Schema(description = "宣教对象")
    @JsonDeserialize(using = NursingAssessmentStringListFlexibleDeserializer.class)
    private List<String> educationTarget = new ArrayList<>();

    /** 接受能力。 */
    @Schema(description = "接受能力")
    private String acceptance;

    /** 主要护理措施。 */
    @Schema(description = "主要护理措施")
    private String nursingMeasures;

    /** 评估日期。 */
    @Schema(description = "评估日期")
    private String assessDate;

    /** 评估人医务人员 id。 */
    @Schema(description = "评估人医务人员 id")
    private String assessorId;

    /** 评估人姓名。 */
    @Schema(description = "评估人姓名")
    private String assessorName;
}
