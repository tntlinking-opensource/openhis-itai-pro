/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.mrms.caserecord.homepage.support;

import com.zxplat.domain.administration.patient.command.ModifyPatientProfileCommand;
import com.zxplat.domain.administration.patient.command.PatientIdentifierItemCommand;
import com.zxplat.domain.administration.patient.queries.model.PatientCoreQueryModel;
import com.zxplat.domain.administration.patient.queries.model.PatientDetailQueryModel;
import com.zxplat.domain.administration.patient.queries.model.PatientIdentifierQueryModel;
import com.zxplat.domain.administration.patient.service.PatientDomainService;
import com.zxplat.domain.administration.patient.service.PatientQueryService;
import com.zxplat.domain.administration.patient.support.PatientAddressExtendSupport;
import com.zxplat.domain.mrms.caserecord.entity.CaseRecordHomepage;
import com.zxplat.domain.share.utils.AdministrativeGenderOutboundUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * 病案首页人口学 → 患者主档回写（医生改首页后与款员登记同源）。
 *
 * <p>以主档既有行为底；仅叠写本次脏字段（{@code dirtyFields}）。未脏字段绝不碰主档，
 * 避免空壳/未水合首页保存把款台已填人口学挤掉。脏且空 → 允许清空主档（叉掉不同 soft 填回）。
 * 旧客户端未传 dirtyFields 时走非空保全：首页空白不消主档已有非空。</p>
 */
@Component
@RequiredArgsConstructor
public class HomepagePatientDemographicsSyncSupport {

    private final PatientQueryService patientQueryService;
    private final PatientDomainService patientDomainService;

    /**
     * 将已落库首页人口学叠写到患者主档（现住址/户口/出生地/联系人等）。
     *
     * @param patientId   患者主键；空则跳过
     * @param homepage    已保存的首页实体；空则跳过
     * @param dirtyFields 本次保存脏字段（camelCase，与 SaveHomepageRequest 字段名一致）；
     *                    null=旧客户端非空保全；empty=人口学无变更不回写
     */
    public void syncFromSavedHomepage(
            Long patientId, CaseRecordHomepage homepage, List<String> dirtyFields) {
        // Gate：无患者或无首页体无法回写
        if (patientId == null || homepage == null) {
            return;
        }
        // Gate：显式空脏集=本端未改人口学，禁止回写
        if (dirtyFields != null && dirtyFields.isEmpty()) {
            return;
        }
        // Pre：读主档详情（含证件），作叠写底稿；改档操作人由领域取会话
        PatientDetailQueryModel detail = patientQueryService.loadPatientDetail(patientId);
        if (detail == null || detail.getPatient() == null) {
            return;
        }
        Set<String> dirty = null;
        // 有脏列表时拷贝为 Set，便于 contains
        if (dirtyFields != null) {
            dirty = new HashSet<>(dirtyFields);
        }
        ModifyPatientProfileCommand command = this.buildModifyCommand(detail, homepage, dirty);
        // Cmd：领域改档（操作人取会话；identifierItems 已拷贝或 null 跳过子表）
        patientDomainService.modifyPatientProfile(command);
    }

    /**
     * 组装改档命令：主档全量拷贝 + 按脏集/非空保全叠写首页人口学。
     *
     * @param detail   患者详情
     * @param homepage 首页
     * @param dirty    脏字段 camelCase；null=非空保全模式
     * @return 改档命令
     */
    private ModifyPatientProfileCommand buildModifyCommand(
            PatientDetailQueryModel detail,
            CaseRecordHomepage homepage,
            Set<String> dirty) {
        PatientCoreQueryModel existing = detail.getPatient();
        ModifyPatientProfileCommand command = new ModifyPatientProfileCommand();
        ModifyPatientProfileCommand.ModifyPatientProfileItemCommand item =
                new ModifyPatientProfileCommand.ModifyPatientProfileItemCommand();
        item.setPatientId(existing.getId());
        // Pre：先拷贝主档，避免首页未采字段被 null 清空
        this.copyExistingCore(item, existing);
        this.copyExistingIdentifiers(item, detail.getIdentifiers());
        // Cmd：按脏集或非空保全叠写
        this.overlayHomepageDemographics(item, homepage, existing.getAddressExtendJson(), dirty);
        command.setItem(item);
        return command;
    }

    /**
     * 拷贝主档核心字段到改档项。
     *
     * @param item     改档项
     * @param existing 主档核心
     */
    private void copyExistingCore(
            ModifyPatientProfileCommand.ModifyPatientProfileItemCommand item,
            PatientCoreQueryModel existing) {
        item.setName(existing.getName());
        item.setNameJson(existing.getNameJson());
        item.setGenderEnum(existing.getGenderEnum());
        item.setBirthDate(existing.getBirthDate());
        item.setIdCard(existing.getIdCard());
        item.setMaritalStatusEnum(existing.getMaritalStatusEnum());
        item.setPrfsEnum(existing.getPrfsEnum());
        item.setPhone(existing.getPhone());
        item.setAddress(existing.getAddress());
        item.setAddressProvince(existing.getAddressProvince());
        item.setAddressCity(existing.getAddressCity());
        item.setAddressDistrict(existing.getAddressDistrict());
        item.setAddressStreet(existing.getAddressStreet());
        item.setAddressExtendJson(existing.getAddressExtendJson());
        item.setNationalityCode(existing.getNationalityCode());
        item.setEducationLevelCode(existing.getEducationLevelCode());
        item.setWorkCompany(existing.getWorkCompany());
        item.setNativePlace(existing.getNativePlace());
        item.setCountryCode(existing.getCountryCode());
        item.setLinkName(existing.getLinkName());
        item.setLinkRelationCode(existing.getLinkRelationCode());
        item.setLinkTelcom(existing.getLinkTelcom());
        item.setLinkAddr(existing.getLinkAddr());
        item.setLinkJsons(existing.getLinkJsons());
        item.setBloodTypeAbo(existing.getBloodTypeAbo());
        item.setBloodTypeRh(existing.getBloodTypeRh());
    }

    /**
     * 拷贝证件子表，保证改档全量对齐时不丢证。
     *
     * @param item        改档项
     * @param identifiers 详情证件列表；可空
     */
    private void copyExistingIdentifiers(
            ModifyPatientProfileCommand.ModifyPatientProfileItemCommand item,
            List<PatientIdentifierQueryModel> identifiers) {
        // 无证件列表：null=不变更子表（勿传空列表，空列表会全量软删）
        if (identifiers == null || identifiers.isEmpty()) {
            item.setIdentifierItems(null);
            return;
        }
        List<PatientIdentifierItemCommand> items = new ArrayList<>();
        for (PatientIdentifierQueryModel row : identifiers) {
            // 跳过空行
            if (row == null) {
                continue;
            }
            PatientIdentifierItemCommand idItem = new PatientIdentifierItemCommand();
            idItem.setId(row.getId());
            idItem.setTypeCode(row.getTypeCode());
            idItem.setIdentifierNo(row.getIdentifierNo());
            idItem.setStateEnum(row.getStateEnum());
            idItem.setStartTime(row.getStartTime());
            idItem.setEndTime(row.getEndTime());
            items.add(idItem);
        }
        item.setIdentifierItems(items);
    }

    /**
     * 用首页已落库人口学叠写改档项。
     *
     * @param item               改档项（已含主档底）
     * @param homepage           首页
     * @param existingExtendJson 主档既有 address_extend
     * @param dirty              脏字段；null=非空保全（空不消主档非空）
     */
    private void overlayHomepageDemographics(
            ModifyPatientProfileCommand.ModifyPatientProfileItemCommand item,
            CaseRecordHomepage homepage,
            String existingExtendJson,
            Set<String> dirty) {
        // 姓名：非空才叠；脏清空不抹身份名（与旧口径一致）
        if (this.shouldApply(dirty, "psnName")) {
            String name = trimToNull(homepage.getPsnName());
            if (name != null) {
                item.setName(name);
            }
        }
        // 性别：能映射才写
        if (this.shouldApply(dirty, "gendCode")) {
            String genderEnum = AdministrativeGenderOutboundUtil.fromHomepageGenderCode(homepage.getGendCode());
            if (genderEnum != null) {
                item.setGenderEnum(genderEnum);
            }
        }
        if (this.shouldApply(dirty, "brdy") && homepage.getBrdy() != null) {
            item.setBirthDate(homepage.getBrdy());
        }
        // 证件：非空才叠
        if (this.shouldApply(dirty, "certno")) {
            String idCard = trimToNull(homepage.getCertno());
            if (idCard != null) {
                item.setIdCard(idCard);
            }
        }
        // 可清空人口学：脏则首页为准（空→主档 null）；非空保全则仅非空写入
        this.applyClearableString(item::setPhone, homepage.getPsnTel(), dirty, "psnTel", item.getPhone());
        this.applyClearableString(
                item::setMaritalStatusEnum, homepage.getMrgStasCode(), dirty, "mrgStasCode", item.getMaritalStatusEnum());
        this.applyClearableString(item::setPrfsEnum, homepage.getPrfsCode(), dirty, "prfsCode", item.getPrfsEnum());
        this.applyClearableString(
                item::setCountryCode, homepage.getNtlyCode(), dirty, "ntlyCode", item.getCountryCode());
        this.applyClearableString(
                item::setNationalityCode, homepage.getNatyCode(), dirty, "natyCode", item.getNationalityCode());
        this.applyClearableString(
                item::setWorkCompany, homepage.getEmprAddr(), dirty, "emprAddr", item.getWorkCompany());
        this.applyClearableString(
                item::setNativePlace, homepage.getNaplCodes(), dirty, "naplCodes", item.getNativePlace());
        this.overlayCurrentAddress(item, homepage, dirty);
        this.applyClearableString(
                item::setLinkName, homepage.getConerName(), dirty, "conerName", item.getLinkName());
        this.applyClearableString(
                item::setLinkTelcom, homepage.getConerTel(), dirty, "conerTel", item.getLinkTelcom());
        this.applyClearableString(
                item::setLinkAddr, homepage.getConerAddr(), dirty, "conerAddr", item.getLinkAddr());
        // 关系：脏则按首页；非空保全仅非空写入
        if (this.shouldApply(dirty, "conerRltsCode")) {
            item.setLinkRelationCode(this.parseRelationCode(homepage.getConerRltsCode()));
        } else if (dirty == null) {
            Integer rel = this.parseRelationCode(homepage.getConerRltsCode());
            // 非空保全：仅有码才盖主档
            if (rel != null) {
                item.setLinkRelationCode(rel);
            }
        }
        // 出生地/户口/邮编：仅相关脏键时 merge；非空保全不因空串删键
        this.overlayAddressExtend(item, homepage, existingExtendJson, dirty);
    }

    /**
     * 可清空字符串叠写：脏模式允许空清；非空保全空不消主档已有值。
     *
     * @param setter       主档 setter
     * @param homepageVal  首页列值
     * @param dirty        脏集；null=非空保全
     * @param field        camelCase 字段名
     * @param existingVal  主档当前值（非空保全比较用）
     */
    private void applyClearableString(
            java.util.function.Consumer<String> setter,
            String homepageVal,
            Set<String> dirty,
            String field,
            String existingVal) {
        // 未脏：跳过
        if (!this.shouldApply(dirty, field)) {
            return;
        }
        String next = trimToNull(homepageVal);
        // 脏模式：空也写入 null
        if (dirty != null) {
            setter.accept(next);
            return;
        }
        // 非空保全：首页空且主档已有 → 保留主档
        if (next == null && trimToNull(existingVal) != null) {
            return;
        }
        // 首页有值则盖；首页空且主档也空则保持 null
        if (next != null) {
            setter.accept(next);
        }
    }

    /**
     * 现住址：脏或非空保全规则下叠写主档 Address 分量。
     *
     * @param item     改档项
     * @param homepage 首页
     * @param dirty    脏集
     */
    private void overlayCurrentAddress(
            ModifyPatientProfileCommand.ModifyPatientProfileItemCommand item,
            CaseRecordHomepage homepage,
            Set<String> dirty) {
        boolean touchAddr = this.shouldApply(dirty, "currAddr")
                || this.shouldApply(dirty, "currAddrCodes")
                || this.shouldApply(dirty, "currAddrDetail");
        // 地址相关均未脏：不碰主档地址
        if (!touchAddr) {
            return;
        }
        String codes = trimToNull(homepage.getCurrAddrCodes());
        String detail = trimToNull(homepage.getCurrAddrDetail());
        String full = trimToNull(homepage.getCurrAddr());
        // 脏且全空：清空主档地址
        if (dirty != null && codes == null && detail == null && full == null) {
            item.setAddress(null);
            item.setAddressProvince(null);
            item.setAddressCity(null);
            item.setAddressDistrict(null);
            item.setAddressStreet(null);
            return;
        }
        // 非空保全：首页全空则保留主档地址
        if (dirty == null && codes == null && detail == null && full == null) {
            return;
        }
        if (codes != null) {
            String[] parts = codes.split("/");
            // 省
            if (parts.length >= 1) {
                item.setAddressProvince(trimToNull(parts[0]));
            } else {
                item.setAddressProvince(null);
            }
            // 市
            if (parts.length >= 2) {
                item.setAddressCity(trimToNull(parts[1]));
            } else {
                item.setAddressCity(null);
            }
            // 区
            if (parts.length >= 3) {
                item.setAddressDistrict(trimToNull(parts[2]));
            } else {
                item.setAddressDistrict(null);
            }
        } else if (dirty != null) {
            // 脏且无省市区：清掉旧省市区，避免半更新残留
            item.setAddressProvince(null);
            item.setAddressCity(null);
            item.setAddressDistrict(null);
        }
        // 详址优先 curr_addr_detail，否则 curr_addr 全文
        if (detail != null) {
            item.setAddressStreet(detail);
            item.setAddress(detail);
        } else if (full != null) {
            item.setAddress(full);
            item.setAddressStreet(null);
        } else if (dirty != null) {
            item.setAddress(null);
            item.setAddressStreet(null);
        }
    }

    /**
     * 出生地/户口/邮编 extend：按脏键 merge；非空保全不因空串删键。
     *
     * @param item               改档项
     * @param homepage           首页
     * @param existingExtendJson 既有 extend
     * @param dirty              脏集
     */
    private void overlayAddressExtend(
            ModifyPatientProfileCommand.ModifyPatientProfileItemCommand item,
            CaseRecordHomepage homepage,
            String existingExtendJson,
            Set<String> dirty) {
        boolean touchExtend = this.shouldApply(dirty, "birplcCodes")
                || this.shouldApply(dirty, "birplcName")
                || this.shouldApply(dirty, "resdAddrCodes")
                || this.shouldApply(dirty, "resdAddrDetail")
                || this.shouldApply(dirty, "resdAddrPoscode")
                || this.shouldApply(dirty, "currAddrPoscode");
        // extend 相关未脏：保留主档 extend
        if (!touchExtend) {
            return;
        }
        String birplcCodes;
        String birplcName;
        String resdCodes;
        String resdDetail;
        String resdPos;
        String currPos;
        // 脏模式：空串删键；非脏字段传 null=merge 不改
        if (dirty != null) {
            birplcCodes = null;
            if (dirty.contains("birplcCodes")) {
                birplcCodes = this.clearableOverlay(homepage.getBirplcCodes());
            }
            birplcName = null;
            if (dirty.contains("birplcName")) {
                birplcName = this.clearableOverlay(homepage.getBirplcName());
            }
            resdCodes = null;
            if (dirty.contains("resdAddrCodes")) {
                resdCodes = this.clearableOverlay(homepage.getResdAddrCodes());
            }
            resdDetail = null;
            if (dirty.contains("resdAddrDetail")) {
                resdDetail = this.clearableOverlay(homepage.getResdAddrDetail());
            }
            resdPos = null;
            if (dirty.contains("resdAddrPoscode")) {
                resdPos = this.clearableOverlay(homepage.getResdAddrPoscode());
            }
            currPos = null;
            if (dirty.contains("currAddrPoscode")) {
                currPos = this.clearableOverlay(homepage.getCurrAddrPoscode());
            }
        } else {
            // 非空保全：仅非空覆盖，空白不删键（传 null）
            birplcCodes = this.nonEmptyOverlayOrNull(homepage.getBirplcCodes());
            birplcName = this.nonEmptyOverlayOrNull(homepage.getBirplcName());
            resdCodes = this.nonEmptyOverlayOrNull(homepage.getResdAddrCodes());
            resdDetail = this.nonEmptyOverlayOrNull(homepage.getResdAddrDetail());
            resdPos = this.nonEmptyOverlayOrNull(homepage.getResdAddrPoscode());
            currPos = this.nonEmptyOverlayOrNull(homepage.getCurrAddrPoscode());
        }
        item.setAddressExtendJson(PatientAddressExtendSupport.merge(
                existingExtendJson,
                birplcCodes,
                birplcName,
                resdCodes,
                resdDetail,
                resdPos,
                currPos));
    }

    /**
     * 是否应叠写该字段：脏集含该键，或旧客户端非空保全模式（dirty==null）。
     *
     * @param dirty 脏集
     * @param field camelCase 字段名
     * @return true 表示进入叠写分支
     */
    private boolean shouldApply(Set<String> dirty, String field) {
        if (dirty == null) {
            return true;
        }
        return dirty.contains(field);
    }

    /**
     * 首页可清空字段 → merge 入参：空落空串以删键，禁止传 null（null=不改）。
     *
     * @param homepageValue 首页列值
     * @return 非 null；空白为 {@code ""}
     */
    private String clearableOverlay(String homepageValue) {
        if (homepageValue == null || homepageValue.isBlank()) {
            return "";
        }
        return homepageValue.trim();
    }

    /**
     * 非空保全：有值返回 trim；空白返回 null（merge 不改）。
     *
     * @param homepageValue 首页列值
     * @return 非空串或 null
     */
    private String nonEmptyOverlayOrNull(String homepageValue) {
        return trimToNull(homepageValue);
    }

    /**
     * 联系人关系码：首页字符串 → 主档 Integer；非数字则 null。
     *
     * @param raw 首页 coner_rlts_code
     * @return 整型码或 null
     */
    private Integer parseRelationCode(String raw) {
        String code = trimToNull(raw);
        if (code == null) {
            return null;
        }
        // 仅接受纯数字关系码，避免脏串写入
        for (int i = 0; i < code.length(); i++) {
            if (!Character.isDigit(code.charAt(i))) {
                return null;
            }
        }
        try {
            return Integer.valueOf(code);
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
