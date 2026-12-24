/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.mrms.upload.medcas.service;

import com.alibaba.fastjson2.JSON;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zxplat.application.mrms.upload.medcas.dto.CaseRecordUploadSummaryDto;
import com.zxplat.application.mrms.upload.medcas.dto.OneClickReportResultDto;
import com.zxplat.application.mrms.upload.medcas.dto.SettleListQuery4103Dto;
import com.zxplat.application.mrms.upload.medcas.dto.UploadLogDto;
import com.zxplat.application.mrms.upload.medcas.dto.UploadResultDto;
import com.zxplat.application.mrms.upload.medcas.config.MrmsMedcasUploadProperties;
import com.zxplat.application.mrms.upload.medcas.mapper.CaseRecord4401Mapper;
import com.zxplat.application.mrms.upload.medcas.mapper.CaseRecord4402Mapper;
import com.zxplat.application.mrms.upload.medcas.mapper.CaseRecord4701Mapper;
import com.zxplat.application.mrms.upload.medcas.mapper.CaseRecord4101AMapper;
import com.zxplat.application.mrms.upload.medcas.mapper.UploadMapper;
import com.zxplat.application.mrms.upload.medcas.request.ListUploadLogsRequest;
import com.zxplat.application.mrms.upload.medcas.request.MedcasReportRequest;
import com.zxplat.application.mrms.upload.medcas.request.ModifySettleListStatusRequest;
import com.zxplat.application.mrms.upload.medcas.request.QuerySettleList4103Request;
import com.zxplat.application.mrms.upload.medcas.request.QueryUploadPageRequest;
import com.zxplat.application.mrms.upload.medcas.request.OneClickStepRequest;
import com.zxplat.application.mrms.upload.medcas.request.RetryUploadRequest;
import com.zxplat.application.mrms.upload.medcas.request.Upload4401Request;
import com.zxplat.application.mrms.upload.medcas.request.Upload4402Request;
import com.zxplat.application.mrms.upload.medcas.request.Upload4701Request;
import com.zxplat.application.mrms.upload.medcas.support.InsuranceEncounterContext;
import com.zxplat.application.mrms.upload.medcas.support.InsuranceEncounterLoader;
import com.zxplat.application.mrms.upload.medcas.support.SettleListOutputSupport;
import com.zxplat.application.mrms.upload.medcas.support.SettleListQueryOutputSupport;
import com.zxplat.application.mrms.upload.medcas.support.Upload4101AValidator;
import com.zxplat.application.mrms.upload.medcas.support.Upload4102Validator;
import com.zxplat.application.mrms.upload.medcas.support.Upload4401Validator;
import com.zxplat.application.mrms.upload.medcas.support.Upload4402Validator;
import com.zxplat.application.mrms.upload.medcas.support.Upload4701Validator;
import com.zxplat.application.shared.pagination.PagedResultBuilder;
import com.zxplat.application.shared.validator.MrmsOperatorResolver;
import com.zxplat.framework.core.application.paging.PageWindowGate;
import com.zxplat.domain.administration.account.entity.Account;
import com.zxplat.domain.administration.account.service.AccountQueryService;
import com.zxplat.domain.financial.contract.service.ContractQueryService;
import com.zxplat.domain.mrms.caserecord.entity.CaseRecord;
import com.zxplat.domain.mrms.caserecord.entity.CaseRecordHomepage;
import com.zxplat.domain.mrms.caserecord.queries.CaseRecordUploadPageQuery;
import com.zxplat.domain.mrms.caserecord.service.CaseRecordDomainService;
import com.zxplat.domain.mrms.caserecord.service.CaseRecordHomepageDomainService;
import com.zxplat.domain.mrms.caserecord.service.CaseRecordQueryService;
import com.zxplat.domain.mrms.upload.entity.UploadLog;
import com.zxplat.domain.mrms.upload.service.UploadLogDomainService;
import com.zxplat.domain.share.constants.MrmsErrorCodes;
import com.zxplat.domain.share.constants.MrmsOneClickSteps;
import com.zxplat.domain.share.constants.MrmsSettleUploadFlags;
import com.zxplat.domain.share.enums.ChsUploadStatus;
import com.zxplat.domain.infrastructure.integration.insurance.medcas.MedcasHomepageUploadExtension;
import com.zxplat.domain.infrastructure.integration.insurance.medcas.MedcasInfCodes;
import com.zxplat.domain.infrastructure.integration.insurance.medcas.ExtensionIn.MedcasEmrUploadExtensionIn;
import com.zxplat.domain.infrastructure.integration.insurance.medcas.ExtensionIn.MedcasHomepageUploadExtensionIn;
import com.zxplat.domain.infrastructure.integration.insurance.medcas.ExtensionIn.MedcasOrderUploadExtensionIn;
import com.zxplat.domain.infrastructure.integration.insurance.medcas.ExtensionIn.MedcasSettleListQueryExtensionIn;
import com.zxplat.domain.infrastructure.integration.insurance.medcas.ExtensionIn.MedcasSettleListStatusExtensionIn;
import com.zxplat.domain.infrastructure.integration.insurance.medcas.ExtensionIn.MedcasSettleListUploadExtensionIn;
import com.zxplat.domain.infrastructure.integration.insurance.medcas.ExtensionOut.MedcasUploadExtensionOut;
import com.zxplat.domain.infrastructure.integration.insurance.medcas.dto.MedcasHomepagePayload;
import com.zxplat.domain.infrastructure.integration.insurance.medcas.dto.MedcasOrderPayload;
import com.zxplat.domain.infrastructure.integration.insurance.medcas.dto.MedcasSettleListPayload;
import com.zxplat.framework.core.application.dto.PagedResult;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.exception.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * 病案医保上报应用服务（4401 / 4402 / 4701 / 4101A / 4102 / 4103 / 一键编排）。
 *
 * <p>一键链：{@code 4401（可关）→ 4402（可关）→ 4701（可关）→ 4101A → 4102}。路由前缀
 * {@code POST /api/app/mrmsCaseRecordUpload/*}。</p>
 */
@Service
@RequiredArgsConstructor
public class MrmsCaseRecordUploadAppService {

    private final CaseRecordDomainService caseRecordDomainService;
    private final CaseRecordQueryService caseRecordQueryService;
    private final CaseRecordHomepageDomainService caseRecordHomepageDomainService;
    private final UploadLogDomainService uploadLogDomainService;
    private final InsuranceEncounterLoader insuranceEncounterLoader;
    private final MedcasHomepageUploadExtension medcasHomepageUploadExtension;
    private final ContractQueryService contractQueryService;
    private final AccountQueryService accountQueryService;
    private final CaseRecord4401Mapper caseRecord4401Mapper;
    private final CaseRecord4402Mapper caseRecord4402Mapper;
    private final CaseRecord4701Mapper caseRecord4701Mapper;
    private final CaseRecord4101AMapper caseRecord4101AMapper;
    private final UploadMapper uploadMapper;
    private final MrmsOperatorResolver operatorResolver;
    private final PageWindowGate pageWindowGate;
    private final ObjectMapper objectMapper;
    /** 4401 开关（通辽院点可关，与前端入口同口径）。 */
    private final MrmsMedcasUploadProperties medcasUploadProperties;

    /**
     * 上传 4401 病案首页至医保平台。
     *
     * @param request 上传请求
     * @return 上传结果
     */
    public UploadResultDto upload(Upload4401Request request) {
        // Gate：院点未开通 4401 时拒绝单侧上传，避免绕过前端开关
        assertHomepage4401Enabled();
        // Gate：病案必填；合同可省略（从医保账户解析）
        Long caseRecordId = requireCaseRecordId(request.getCaseRecordId());
        // Pre：装载主档并解析契约
        CaseRecord record = caseRecordDomainService.requireById(caseRecordId);
        String contractBusNo = resolveContractBusNo(record.getEncounterId(), request.getContractBusNo());
        // Cmd：出站 4401 并落日志/回写
        return doUpload4401(caseRecordId, contractBusNo, false);
    }

    /**
     * 预览 4401 组装载荷（不调医保网关）。
     *
     * @param request 预览请求
     * @return 4401 载荷
     */
    public MedcasHomepagePayload previewAssembled(Upload4401Request request) {
        // Gate：未开通 4401 时不允许预览组装
        assertHomepage4401Enabled();
        // Gate：病案主键必填
        Long caseRecordId = requireCaseRecordId(request.getCaseRecordId());
        // Pre：装载主档并校验基础字段（不归档不冻结）
        CaseRecord prepared = prepareForUpload(caseRecordId);
        String contractBusNo = resolveContractBusNo(prepared.getEncounterId(), request.getContractBusNo());
        Optional<InsuranceEncounterContext> insCtx = insuranceEncounterLoader.findContext(
                prepared.getEncounterId(), contractBusNo);
        InsuranceEncounterContext ctx = null;
        // 有结算上下文才做必填校验；无上下文仅组装预览
        if (insCtx.isPresent()) {
            ctx = insCtx.get();
        }
        // Asm：Mapper 组装载荷
        MedcasHomepagePayload payload = caseRecord4401Mapper.assemble(prepared, ctx);
        if (insCtx.isPresent()) {
            Upload4401Validator.validate(payload, true);
        }
        return payload;
    }

    /**
     * 上传 4402 住院医嘱至医保平台。
     *
     * @param request 上传请求
     * @return 上传结果
     */
    public UploadResultDto uploadOrder(Upload4402Request request) {
        // Gate：院点未开通 4402 时拒绝单侧上传
        assertOrder4402Enabled();
        // Gate：病案主键必填
        Long caseRecordId = requireCaseRecordId(request.getCaseRecordId());
        // Pre：装载主档并解析契约
        CaseRecord record = caseRecordDomainService.requireById(caseRecordId);
        String contractBusNo = resolveContractBusNo(record.getEncounterId(), request.getContractBusNo());
        // Cmd：出站 4402 并落日志/回写（单侧重试不跳过已成功）
        return doUpload4402(caseRecordId, contractBusNo, false);
    }

    /**
     * 预览 4402 组装载荷（不调医保网关）。
     *
     * @param request 预览请求
     * @return 4402 载荷
     */
    public MedcasOrderPayload previewOrderAssembled(Upload4402Request request) {
        // Gate：未开通 4402 时不允许预览组装
        assertOrder4402Enabled();
        // Gate：病案主键必填
        Long caseRecordId = requireCaseRecordId(request.getCaseRecordId());
        // Pre：装载主档（不归档不冻结）
        CaseRecord prepared = prepareForUpload(caseRecordId);
        String contractBusNo = resolveContractBusNo(prepared.getEncounterId(), request.getContractBusNo());
        Optional<InsuranceEncounterContext> insCtx = insuranceEncounterLoader.findContext(
                prepared.getEncounterId(), contractBusNo);
        InsuranceEncounterContext ctx = null;
        // 有结算上下文才做医保必填校验
        if (insCtx.isPresent()) {
            ctx = insCtx.get();
        }
        // Asm：Mapper 组装载荷
        MedcasOrderPayload payload = caseRecord4402Mapper.assemble(prepared, ctx);
        if (insCtx.isPresent()) {
            Upload4402Validator.validate(payload, true);
        } else {
            Upload4402Validator.validate(payload, false);
        }
        return payload;
    }

    /**
     * 上传 4701 电子病历至医保平台。
     *
     * @param request 上传请求
     * @return 上传结果
     */
    public UploadResultDto uploadEmr(Upload4701Request request) {
        // Gate：院点未开通 4701 时拒绝单侧上传
        assertEmr4701Enabled();
        // Gate：病案主键必填
        Long caseRecordId = requireCaseRecordId(request.getCaseRecordId());
        // Pre：装载主档并解析契约
        CaseRecord record = caseRecordDomainService.requireById(caseRecordId);
        String contractBusNo = resolveContractBusNo(record.getEncounterId(), request.getContractBusNo());
        // Cmd：出站 4701 并落日志（单侧重试不跳过已成功）
        return doUpload4701(caseRecordId, contractBusNo, false);
    }

    /**
     * 预览 4701 组装入参（不调医保网关）。
     *
     * @param request 预览请求
     * @return 4701 input（节点名 → 单行/多行）
     */
    public Map<String, Object> previewEmrAssembled(Upload4701Request request) {
        // Gate：未开通 4701 时不允许预览组装
        assertEmr4701Enabled();
        // Gate：病案主键必填
        Long caseRecordId = requireCaseRecordId(request.getCaseRecordId());
        // Pre：装载主档（不归档不冻结）
        CaseRecord prepared = prepareForUpload(caseRecordId);
        String contractBusNo = resolveContractBusNo(prepared.getEncounterId(), request.getContractBusNo());
        Optional<InsuranceEncounterContext> insCtx = insuranceEncounterLoader.findContext(
                prepared.getEncounterId(), contractBusNo);
        InsuranceEncounterContext ctx = null;
        // 有结算上下文才叠加医保标识并做医保必填校验
        if (insCtx.isPresent()) {
            ctx = insCtx.get();
        }
        // Asm：Mapper 组装 input 并校验
        Map<String, Object> payload = caseRecord4701Mapper.assemble(prepared, ctx);
        Upload4701Validator.validate(payload, insCtx.isPresent());
        return payload;
    }

    /**
     * 上传 4101A 结算清单。
     *
     * @param request 病案+合同
     * @return 上传结果（含 setl_list_id）
     */
    public UploadResultDto uploadSettleList(MedcasReportRequest request) {
        // Gate：病案主键必填
        Long caseRecordId = requireCaseRecordId(request.getCaseRecordId());
        // Pre：装载主档并解析契约
        CaseRecord record = caseRecordDomainService.requireById(caseRecordId);
        String contractBusNo = resolveContractBusNo(record.getEncounterId(), request.getContractBusNo());
        // Cmd：出站 4101A 并回写 setl_list_id
        return doUpload4101A(caseRecordId, contractBusNo, false);
    }

    /**
     * 预览 4101A 组装载荷。
     *
     * @param request 病案+合同
     * @return 4101A 载荷
     */
    public MedcasSettleListPayload previewSettleList(MedcasReportRequest request) {
        // Gate：病案主键必填
        Long caseRecordId = requireCaseRecordId(request.getCaseRecordId());
        // Pre：归档冻结 + 已结算上下文
        CaseRecord record = prepareForUpload(caseRecordId);
        String contractBusNo = resolveContractBusNo(record.getEncounterId(), request.getContractBusNo());
        InsuranceEncounterContext ctx = requireSettledContext(record, contractBusNo);
        Long operatorId = operatorResolver.requireOperatorId();
        // Asm：组装并校验规范必填
        MedcasSettleListPayload payload = caseRecord4101AMapper.assemble(record, ctx, operatorId);
        Upload4101AValidator.validate(payload);
        return payload;
    }

    /**
     * 4102 提交审核 / 撤回审核。
     *
     * @param request 含 stas_type
     * @return 调用结果
     */
    public UploadResultDto modifySettleListStatus(ModifySettleListStatusRequest request) {
        // Gate：病案主键必填
        Long caseRecordId = requireCaseRecordId(request.getCaseRecordId());
        // Pre：装载主档、契约与 stas_type
        CaseRecord record = caseRecordDomainService.requireById(caseRecordId);
        String contractBusNo = resolveContractBusNo(record.getEncounterId(), request.getContractBusNo());
        String stasType = trimToNull(request.getStasType());
        // Cmd：出站 4102 并回写 settle_upload_status_code
        return do4102(caseRecordId, contractBusNo, stasType, false);
    }

    /**
     * 一键上报：4401（可关）→ 4402（可关）→ 4701（可关）→ 4101A → 4102(stas=1)；已成功侧跳过。
     *
     * <p>一键只是快捷方式：各步与单侧上传同口径、<b>各自独立调用</b>，某步失败<b>不中止</b>后续步，
     * 结果逐步给出成功/失败/跳过及原因；下次再点一键，已成功的步自动跳过，只重试失败步。
     * 院点关闭 4401/4402/4701 时对应步记为 skipped。校验/业务异常落成该步失败结果（不抛笼统错误）。
     * 4102 依赖 4101A 已上传，未上传时该步自身前置校验会点名失败原因。</p>
     *
     * @param request 病案+合同
     * @return 五步分步结果（均非 null）
     */
    public OneClickReportResultDto reportOneClick(MedcasReportRequest request) {
        // Gate：病案主键必填
        Long caseRecordId = requireCaseRecordId(request.getCaseRecordId());
        // Pre：装载主档与契约
        CaseRecord record = caseRecordDomainService.requireById(caseRecordId);
        String contractBusNo = resolveContractBusNo(record.getEncounterId(), request.getContractBusNo());
        OneClickReportResultDto result = new OneClickReportResultDto();
        // Cmd：五步依次独立执行，失败不挡后续步（4102 的前置由其自身校验）
        UploadResultDto step4401 = executeOneClickStep(MrmsOneClickSteps.STEP_4401, caseRecordId, contractBusNo);
        UploadResultDto step4402 = executeOneClickStep(MrmsOneClickSteps.STEP_4402, caseRecordId, contractBusNo);
        UploadResultDto step4701 = executeOneClickStep(MrmsOneClickSteps.STEP_4701, caseRecordId, contractBusNo);
        UploadResultDto step4101A = executeOneClickStep(MrmsOneClickSteps.STEP_4101A, caseRecordId, contractBusNo);
        UploadResultDto step4102 = executeOneClickStep(MrmsOneClickSteps.STEP_4102, caseRecordId, contractBusNo);
        result.setHomepage4401(step4401);
        result.setOrder4402(step4402);
        result.setEmr4701(step4701);
        result.setSettle4101A(step4101A);
        result.setCommit4102(step4102);
        // Asm：汇总各步是否均成功（含跳过）
        result.setAllSuccess(isStepOk(step4401) && isStepOk(step4402) && isStepOk(step4701)
                && isStepOk(step4101A) && isStepOk(step4102));
        return result;
    }

    /**
     * 一键中的单步执行（供前端逐步调用以展示进度条，最后由前端汇总成整份结果）。
     *
     * <p>与 {@link #reportOneClick} 同口径：院点关闭则 skipped；已成功步跳过；
     * 业务/校验异常落成本步失败结果，不向外抛。</p>
     *
     * @param request 病案+合同+步骤码（4401 / 4402 / 4701 / 4101A / 4102）
     * @return 本步结果
     */
    public UploadResultDto reportOneClickStep(OneClickStepRequest request) {
        // Gate：病案主键与步骤码必填
        Long caseRecordId = requireCaseRecordId(request.getCaseRecordId());
        String step = trimToNull(request.getStep());
        // 步骤码缺失或不在一键范围（Set.of 对 null 会抛 NPE，须先判空）
        if (step == null || !MrmsOneClickSteps.ALL.contains(step)) {
            throw new ValidationException("一键步骤码非法，应为 4401/4402/4701/4101A/4102");
        }
        // Pre：装载主档与契约
        CaseRecord record = caseRecordDomainService.requireById(caseRecordId);
        String contractBusNo = resolveContractBusNo(record.getEncounterId(), request.getContractBusNo());
        // Cmd：执行本步
        return executeOneClickStep(step, caseRecordId, contractBusNo);
    }

    /**
     * 执行一键中的某一步：关闭则 skipped，否则捕获本步异常并落失败结果。
     *
     * @param step 步骤码
     * @param caseRecordId 病案
     * @param contractBusNo 合同
     * @return 本步结果
     */
    private UploadResultDto executeOneClickStep(String step, Long caseRecordId, String contractBusNo) {
        UploadResultDto skipped = skippedStepResult();
        // 按步骤码分发到对应出站；院点可关的三步先看开关
        switch (step) {
            case MrmsOneClickSteps.STEP_4401:
                // 院点未开通首页上传：本步记 skipped
                if (!medcasUploadProperties.isHomepage4401Enabled()) {
                    skipped.setErrMsg("院点未开通 4401，已跳过首页上传");
                    return skipped;
                }
                return runOneClickStep(step, () -> doUpload4401(caseRecordId, contractBusNo, true));
            case MrmsOneClickSteps.STEP_4402:
                // 院点未开通医嘱上传：本步记 skipped
                if (!medcasUploadProperties.isOrder4402Enabled()) {
                    skipped.setErrMsg("院点未开通 4402，已跳过医嘱上传");
                    return skipped;
                }
                return runOneClickStep(step, () -> doUpload4402(caseRecordId, contractBusNo, true));
            case MrmsOneClickSteps.STEP_4701:
                // 院点未开通电子病历上传：本步记 skipped
                if (!medcasUploadProperties.isEmr4701Enabled()) {
                    skipped.setErrMsg("院点未开通 4701，已跳过电子病历上传");
                    return skipped;
                }
                return runOneClickStep(step, () -> doUpload4701(caseRecordId, contractBusNo, true));
            case MrmsOneClickSteps.STEP_4101A:
                return runOneClickStep(step, () -> doUpload4101A(caseRecordId, contractBusNo, true));
            default:
                // 4102 提交审核（未上传清单时由 do4102 前置校验点名失败）
                return runOneClickStep(step, () -> do4102(caseRecordId, contractBusNo, "1", true));
        }
    }

    /**
     * 按上传日志重试（按日志 infno 分发）。
     *
     * @param request 重试请求
     * @return 上传结果
     */
    public UploadResultDto retry(RetryUploadRequest request) {
        // Gate：上传日志主键必填
        if (request.getUploadLogId() == null) {
            throw new ValidationException("上传日志主键不能为空");
        }
        // Pre：从日志还原病案与 contractBusNo
        UploadLog log = uploadLogDomainService.requireById(request.getUploadLogId());
        String infno = trimToNull(log.getInfno());
        // Cmd：按交易号分发到对应出站（4103 为只读查询，不支持重试上传）
        if (MedcasInfCodes.SETTLE_LIST_UPLOAD.equals(infno)) {
            return doUpload4101A(log.getCaseRecordId(), trimToNull(log.getContractBusNo()), false);
        }
        if (MedcasInfCodes.SETTLE_LIST_STATUS.equals(infno)) {
            return do4102(log.getCaseRecordId(), trimToNull(log.getContractBusNo()), "1", false);
        }
        if (MedcasInfCodes.MEDCAS_ORDER.equals(infno)) {
            // Gate：4402 院点开关与单侧上传同关
            assertOrder4402Enabled();
            return doUpload4402(log.getCaseRecordId(), trimToNull(log.getContractBusNo()), false);
        }
        if (MedcasInfCodes.EMR_UPLOAD.equals(infno)) {
            // Gate：4701 院点开关与单侧上传同关
            assertEmr4701Enabled();
            return doUpload4701(log.getCaseRecordId(), trimToNull(log.getContractBusNo()), false);
        }
        // 默认按 4401 重试；院点关闭时拒绝
        assertHomepage4401Enabled();
        return doUpload4401(log.getCaseRecordId(), trimToNull(log.getContractBusNo()), false);
    }

    /**
     * 查询病案上传日志列表。
     *
     * @param request 查询请求
     * @return 日志 DTO 列表
     */
    public List<UploadLogDto> queryUploadLogs(ListUploadLogsRequest request) {
        // Gate：病案主键必填且主档存在
        Long caseRecordId = requireCaseRecordId(request.getCaseRecordId());
        caseRecordDomainService.requireById(caseRecordId);
        // Asm：实体转 DTO（含 infno，便于运维区分 4401/4101A/4102/4103）
        List<UploadLogDto> result = new ArrayList<>();
        for (UploadLog row : uploadLogDomainService.listByCaseRecord(caseRecordId)) {
            result.add(uploadMapper.toLogDto(row));
        }
        return result;
    }

    /**
     * 【4103】查询平台结算清单信息（只读，不改院内首页）。
     *
     * <p>可直接传 psn_no+setl_id；或传 caseRecordId/medcasno 由院内结算上下文解析。
     * 能定位病案时写入上传流水，便于运维「看上传记录」。</p>
     *
     * @param request 查询入参
     * @return 平台 setlinfo 摘要
     */
    public SettleListQuery4103Dto querySettleList(QuerySettleList4103Request request) {
        // Gate：Extension 已装配；操作员/租户可解析
        requireExtensionEnabled();
        Long operatorId = operatorResolver.requireOperatorId();
        Long tenantId = operatorResolver.requireTenantId();
        String psnNo = trimToNull(request.getPsnNo());
        String setlId = trimToNull(request.getSetlId());
        CaseRecord record = null;
        String contractBusNo;
        // Pre：缺平台键时按病案主键或病案号解析结算上下文
        if (psnNo == null || setlId == null) {
            Long caseRecordId = request.getCaseRecordId();
            // 无主键则要求病案号精确命中
            if (caseRecordId == null) {
                String medcasno = trimToNull(request.getMedcasno());
                if (medcasno == null) {
                    throw new ValidationException("请填写 psn_no+setl_id，或病案主键/病案号");
                }
                record = caseRecordQueryService.findOptionalByMedcasno(tenantId, medcasno)
                        .orElseThrow(() -> new ValidationException("未找到病案号：" + medcasno));
                caseRecordId = record.getId();
            } else {
                record = caseRecordDomainService.requireById(caseRecordId);
            }
            contractBusNo = resolveContractBusNo(record.getEncounterId(), request.getContractBusNo());
            InsuranceEncounterContext ctx = requireSettledContext(record, contractBusNo);
            psnNo = ctx.getPsnNo();
            setlId = trimToNull(ctx.getSetlId());
            // 结算未落库则无法打平台 4103
            if (setlId == null) {
                throw new BusinessException(MrmsErrorCodes.UPLOAD_PRECONDITION, "医保 setl_id 缺失，无法查询 4103");
            }
        } else if (request.getCaseRecordId() != null) {
            // 已有平台键：可选挂病案以便写查询流水
            record = caseRecordDomainService.requireById(request.getCaseRecordId());
            contractBusNo = resolveContractBusNo(record.getEncounterId(), request.getContractBusNo());
        } else {
            String medcasno = trimToNull(request.getMedcasno());
            // 可选病案号：命中则挂流水；未命中则要求显式契约
            if (medcasno != null) {
                Optional<CaseRecord> byNo = caseRecordQueryService.findOptionalByMedcasno(tenantId, medcasno);
                if (byNo.isPresent()) {
                    record = byNo.get();
                    contractBusNo = resolveContractBusNo(record.getEncounterId(), request.getContractBusNo());
                } else {
                    contractBusNo = requireExplicitContractBusNo(request.getContractBusNo());
                }
            } else {
                contractBusNo = requireExplicitContractBusNo(request.getContractBusNo());
            }
        }
        // Cmd：出站 4103（只读）
        MedcasSettleListQueryExtensionIn command = new MedcasSettleListQueryExtensionIn();
        command.setContractBusNo(contractBusNo);
        command.setPsnNo(psnNo);
        command.setSetlId(setlId);
        command.setOperatorId(operatorId);
        MedcasUploadExtensionOut platform = medcasHomepageUploadExtension.querySettleList(command);
        // 能定位病案时落查询流水（不回写首页上传标志）
        if (record != null) {
            String inputJson = JSON.toJSONString(command);
            persistPlatformResult(
                    tenantId,
                    record.getId(),
                    contractBusNo,
                    MedcasInfCodes.SETTLE_LIST_QUERY,
                    inputJson,
                    platform,
                    operatorId,
                    false,
                    record.getSetlListId());
        }
        // Asm：解析平台全量 output + setlinfo 摘要
        SettleListQuery4103Dto dto = new SettleListQuery4103Dto();
        dto.setSuccess(platform.isSuccess());
        dto.setErrMsg(platform.getErrMsg());
        dto.setInfcode(platform.getInfcode());
        dto.setPsnNo(psnNo);
        dto.setSetlId(setlId);
        if (record != null) {
            dto.setMedcasno(trimToNull(record.getMedcasno()));
            dto.setPsnName(trimToNull(record.getPsnName()));
            dto.setSetlListId(trimToNull(record.getSetlListId()));
        }
        // 有 output 即解析（成功展示全量；失败也可能带回包片段）
        if (trimToNull(platform.getOutput()) != null) {
            SettleListQueryOutputSupport.fillFromOutput(dto, platform.getOutput());
        }
        if (!platform.isSuccess()) {
            dto.setPlatformMsg(platform.getErrMsg());
        }
        return dto;
    }

    /**
     * 分页检索病案上传摘要。
     *
     * @param request 分页请求
     * @return 分页结果
     */
    public PagedResult<CaseRecordUploadSummaryDto> queryUploadPage(QueryUploadPageRequest request) {
        // Gate：分页窗口合法且每页不超过 200
        pageWindowGate.requirePositivePageWindow(request, MrmsErrorCodes.CASE_RECORD_INVALID_STATUS, "分页参数非法");
        int pageNo = request.getPageNo();
        int pageSize = request.getPageSize();
        if (pageSize > 200) {
            throw new ValidationException("每页条数不能超过 200");
        }
        // Pre：租户 + 交易号/出院窗/状态条件下推
        CaseRecordUploadPageQuery query = new CaseRecordUploadPageQuery();
        query.setTenantId(operatorResolver.requireTenantId());
        query.setInfno(trimToNull(request.getInfno()));
        query.setUploadStatusCode(trimToNull(request.getStatusCode()));
        query.setKeyword(request.getKeyword());
        query.setDscgTimeFrom(request.getDscgTimeFrom());
        query.setDscgTimeTo(request.getDscgTimeTo());
        String infno = trimToNull(request.getInfno());
        Sort sort;
        // 4401 按归档时间；结算清单按最近结算上传/出院时间
        if ("4401".equals(infno)) {
            sort = Sort.by(Sort.Direction.DESC, "archivedAt", "id");
        } else {
            sort = Sort.by(Sort.Direction.DESC, "settleUploadAt", "dscgTime", "id");
        }
        Page<CaseRecord> page = caseRecordQueryService.queryUploadPage(
                query,
                PageRequest.of(pageNo - 1, pageSize, sort));
        // Asm：主档 → 摘要 DTO，并补齐医保 psn_no/setl_id 供运维可见可点查
        List<CaseRecordUploadSummaryDto> items = new ArrayList<>();
        for (CaseRecord row : page.getContent()) {
            CaseRecordUploadSummaryDto dto = uploadMapper.toUploadSummaryDto(row);
            this.fillInsuranceKeys(dto, row);
            items.add(dto);
        }
        return PagedResultBuilder.build(new PagedResult<>(), items, page);
    }

    /**
     * 列表行补齐医保人员编号/结算 ID（失败不阻断列表）。
     *
     * @param dto 摘要行
     * @param row 病案主档
     */
    private void fillInsuranceKeys(CaseRecordUploadSummaryDto dto, CaseRecord row) {
        if (row == null || row.getEncounterId() == null) {
            return;
        }
        try {
            String busNo = resolveContractBusNo(row.getEncounterId(), null);
            Optional<InsuranceEncounterContext> ctxOpt =
                    insuranceEncounterLoader.findContext(row.getEncounterId(), busNo);
            if (ctxOpt.isEmpty()) {
                return;
            }
            InsuranceEncounterContext ctx = ctxOpt.get();
            dto.setPsnNo(trimToNull(ctx.getPsnNo()));
            dto.setSetlId(trimToNull(ctx.getSetlId()));
        } catch (Exception ex) {
            // 未结算/缺契约时跳过，列表仍可展示上传态
        }
    }

    /**
     * 4401 实际上传。
     *
     * @param caseRecordId 病案
     * @param contractBusNo 合同
     * @param skipIfSuccess 已成功则跳过
     * @return 结果
     */
    private UploadResultDto doUpload4401(Long caseRecordId, String contractBusNo, boolean skipIfSuccess) {
        CaseRecord record = prepareForUpload(caseRecordId);
        Long operatorId = operatorResolver.requireOperatorId();
        Long tenantId = operatorResolver.requireTenantId();
        // 已成功侧跳过：仍补齐自动归档冻结（上传成功后才锁死编辑）
        if (skipIfSuccess && ChsUploadStatus.SUCCESS.getCode().equals(trimToNull(record.getChsUploadStatusCode()))) {
            ensureArchivedAfterHomepageUpload(caseRecordId);
            return skippedStepResult();
        }
        // 非医保住院直接标记跳过（不上报、不归档）
        if (!insuranceEncounterLoader.isInsuranceInpatient(record.getEncounterId())) {
            return skippedResult(caseRecordId, operatorId);
        }
        InsuranceEncounterContext ctx = requireSettledContext(record, contractBusNo);
        MedcasHomepagePayload payload = caseRecord4401Mapper.assemble(record, ctx);
        Upload4401Validator.validate(payload, true);
        String inputJson = serialize(payload, "4401");
        requireExtensionEnabled();
        MedcasHomepageUploadExtensionIn uploadCommand = new MedcasHomepageUploadExtensionIn();
        uploadCommand.setContractBusNo(contractBusNo);
        uploadCommand.setInputJson(inputJson);
        uploadCommand.setOperatorId(operatorId);
        MedcasUploadExtensionOut platform = medcasHomepageUploadExtension.upload(uploadCommand);
        UploadResultDto dto = persistPlatformResult(
                tenantId,
                record.getId(),
                contractBusNo,
                MedcasInfCodes.MEDCAS_HOMEPAGE,
                inputJson,
                platform,
                operatorId,
                true,
                null);
        // 4401 成功后自动归档冻结，之后不可再改首页
        if (ChsUploadStatus.SUCCESS.getCode().equals(trimToNull(dto.getStatusCode()))) {
            ensureArchivedAfterHomepageUpload(caseRecordId);
        }
        return dto;
    }

    /**
     * 4402 实际上传。
     *
     * @param caseRecordId 病案
     * @param contractBusNo 合同
     * @param skipIfSuccess 一键编排时已成功/已跳过则不再打平台
     * @return 结果
     */
    private UploadResultDto doUpload4402(Long caseRecordId, String contractBusNo, boolean skipIfSuccess) {
        CaseRecord record = prepareForUpload(caseRecordId);
        Long operatorId = operatorResolver.requireOperatorId();
        Long tenantId = operatorResolver.requireTenantId();
        // 一键：以 upload_log(infno=4402) 最新态判定已成功/已跳过，禁止再扩主档列
        if (skipIfSuccess) {
            Optional<UploadLog> latestOrderLog = uploadLogDomainService.findLatestByCaseRecordAndInfno(
                    caseRecordId, MedcasInfCodes.MEDCAS_ORDER);
            if (latestOrderLog.isPresent()) {
                String orderStatus = trimToNull(latestOrderLog.get().getStatusCode());
                if (ChsUploadStatus.SUCCESS.getCode().equals(orderStatus)
                        || ChsUploadStatus.SKIPPED.getCode().equals(orderStatus)) {
                    return skippedStepResult();
                }
            }
        }
        // 非医保住院：落 skipped 日志（列表按 infno 派生），不打网关
        if (!insuranceEncounterLoader.isInsuranceInpatient(record.getEncounterId())) {
            return skippedOrderResult(tenantId, caseRecordId, contractBusNo, operatorId);
        }
        InsuranceEncounterContext ctx = requireSettledContext(record, contractBusNo);
        MedcasOrderPayload payload = caseRecord4402Mapper.assemble(record, ctx);
        // 一键：无可传医嘱不挡后续结算；单侧上传仍拒绝空包
        if (payload.getData() == null || payload.getData().isEmpty()) {
            if (skipIfSuccess) {
                UploadResultDto emptySkip = skippedStepResult();
                emptySkip.setErrMsg("无可上传医嘱行，已跳过");
                return emptySkip;
            }
            throw new BusinessException(MrmsErrorCodes.UPLOAD_ASSEMBLE_VALIDATION, "4402 医嘱行不能为空");
        }
        Upload4402Validator.validate(payload, true);
        String inputJson = serialize(payload, "4402");
        requireExtensionEnabled();
        MedcasOrderUploadExtensionIn uploadCommand = new MedcasOrderUploadExtensionIn();
        uploadCommand.setContractBusNo(contractBusNo);
        uploadCommand.setInputJson(inputJson);
        uploadCommand.setOperatorId(operatorId);
        MedcasUploadExtensionOut platform = medcasHomepageUploadExtension.uploadOrder(uploadCommand);
        return persistPlatformResult(
                tenantId,
                record.getId(),
                contractBusNo,
                MedcasInfCodes.MEDCAS_ORDER,
                inputJson,
                platform,
                operatorId,
                false,
                null);
    }

    /**
     * 4701 实际上传。
     *
     * @param caseRecordId 病案
     * @param contractBusNo 合同
     * @param skipIfSuccess 一键编排时已成功/已跳过则不再打平台
     * @return 结果
     */
    private UploadResultDto doUpload4701(Long caseRecordId, String contractBusNo, boolean skipIfSuccess) {
        CaseRecord record = prepareForUpload(caseRecordId);
        Long operatorId = operatorResolver.requireOperatorId();
        Long tenantId = operatorResolver.requireTenantId();
        // 一键：以 upload_log(infno=4701) 最新态判定已成功/已跳过
        if (skipIfSuccess) {
            Optional<UploadLog> latestEmrLog = uploadLogDomainService.findLatestByCaseRecordAndInfno(
                    caseRecordId, MedcasInfCodes.EMR_UPLOAD);
            // 曾有 4701 日志才需判断是否已成功
            if (latestEmrLog.isPresent()) {
                String emrStatus = trimToNull(latestEmrLog.get().getStatusCode());
                // 已成功或已跳过：不重复上传，重试只补失败步
                if (ChsUploadStatus.SUCCESS.getCode().equals(emrStatus)
                        || ChsUploadStatus.SKIPPED.getCode().equals(emrStatus)) {
                    return skippedStepResult();
                }
            }
        }
        // 非医保住院：落 skipped 日志，不打网关
        if (!insuranceEncounterLoader.isInsuranceInpatient(record.getEncounterId())) {
            return skippedInfnResult(
                    tenantId, caseRecordId, contractBusNo, operatorId,
                    MedcasInfCodes.EMR_UPLOAD, "非医保住院，电子病历上传已跳过");
        }
        // Pre：EMR 抽取能力须已装配，否则明确失败而不是传空包
        if (!caseRecord4701Mapper.isEmrAssembleEnabled()) {
            throw new BusinessException(
                    MrmsErrorCodes.UPLOAD_PRECONDITION, "EMR 模块未装配，无法抽取电子病历（4701）");
        }
        InsuranceEncounterContext ctx = requireSettledContext(record, contractBusNo);
        Map<String, Object> payload = caseRecord4701Mapper.assemble(record, ctx);
        // 一键：无可传病历不挡后续结算；单侧上传仍拒绝空包
        if (skipIfSuccess && Upload4701Validator.isEmpty(payload)) {
            UploadResultDto emptySkip = skippedStepResult();
            emptySkip.setErrMsg("无电子病历可上传，已跳过");
            return emptySkip;
        }
        Upload4701Validator.validate(payload, true);
        String inputJson = serialize(payload, "4701");
        requireExtensionEnabled();
        MedcasEmrUploadExtensionIn uploadCommand = new MedcasEmrUploadExtensionIn();
        uploadCommand.setContractBusNo(contractBusNo);
        uploadCommand.setInputJson(inputJson);
        uploadCommand.setOperatorId(operatorId);
        MedcasUploadExtensionOut platform = medcasHomepageUploadExtension.uploadEmr(uploadCommand);
        return persistPlatformResult(
                tenantId,
                record.getId(),
                contractBusNo,
                MedcasInfCodes.EMR_UPLOAD,
                inputJson,
                platform,
                operatorId,
                false,
                null);
    }

    /**
     * 4101A 实际上传。
     *
     * @param caseRecordId 病案
     * @param contractBusNo 合同
     * @param skipIfSuccess 已上传(≥1)则跳过
     * @return 结果
     */
    private UploadResultDto doUpload4101A(Long caseRecordId, String contractBusNo, boolean skipIfSuccess) {
        CaseRecord record = prepareForUpload(caseRecordId);
        Long operatorId = operatorResolver.requireOperatorId();
        Long tenantId = operatorResolver.requireTenantId();
        String settleFlag = trimToNull(record.getSettleUploadStatusCode());
        // 已上传未提交或已提交：一键时跳过
        if (skipIfSuccess
                && (MrmsSettleUploadFlags.UPLOADED.equals(settleFlag)
                        || MrmsSettleUploadFlags.COMMITTED.equals(settleFlag))) {
            UploadResultDto skipped = skippedStepResult();
            skipped.setSetlListId(record.getSetlListId());
            return skipped;
        }
        if (!insuranceEncounterLoader.isInsuranceInpatient(record.getEncounterId())) {
            throw new BusinessException(MrmsErrorCodes.UPLOAD_PRECONDITION, "非医保住院不可上传结算清单");
        }
        InsuranceEncounterContext ctx = requireSettledContext(record, contractBusNo);
        MedcasSettleListPayload payload = caseRecord4101AMapper.assemble(record, ctx, operatorId);
        Upload4101AValidator.validate(payload);
        String inputJson = serialize(payload, "4101A");
        requireExtensionEnabled();
        MedcasSettleListUploadExtensionIn command = new MedcasSettleListUploadExtensionIn();
        command.setContractBusNo(contractBusNo);
        command.setInputJson(inputJson);
        command.setOperatorId(operatorId);
        MedcasUploadExtensionOut platform = medcasHomepageUploadExtension.uploadSettleList(command);
        String setlListId = SettleListOutputSupport.parseSetlListId(platform.getOutput());
        UploadResultDto dto = persistPlatformResult(
                tenantId,
                record.getId(),
                contractBusNo,
                MedcasInfCodes.SETTLE_LIST_UPLOAD,
                inputJson,
                platform,
                operatorId,
                false,
                setlListId);
        // 成功回写 settle 标志=1
        if (platform.isSuccess()) {
            uploadLogDomainService.updateCaseRecordSettleUploadStatus(
                    record.getId(),
                    MrmsSettleUploadFlags.UPLOADED,
                    setlListId,
                    false,
                    null,
                    operatorId);
            dto.setSetlListId(setlListId);
        } else {
            uploadLogDomainService.updateCaseRecordSettleUploadStatus(
                    record.getId(),
                    settleFlag,
                    null,
                    false,
                    platform.getErrMsg(),
                    operatorId);
        }
        return dto;
    }

    /**
     * 4102 状态修改。
     *
     * @param caseRecordId 病案
     * @param contractBusNo 合同
     * @param stasType 0/1
     * @param skipIfCommitted 一键时已提交则跳过
     * @return 结果
     */
    private UploadResultDto do4102(
            Long caseRecordId, String contractBusNo, String stasType, boolean skipIfCommitted) {
        CaseRecord record = prepareForUpload(caseRecordId);
        Long operatorId = operatorResolver.requireOperatorId();
        Long tenantId = operatorResolver.requireTenantId();
        if (skipIfCommitted
                && "1".equals(stasType)
                && MrmsSettleUploadFlags.COMMITTED.equals(trimToNull(record.getSettleUploadStatusCode()))) {
            return skippedStepResult();
        }
        // 正式提交须先已上传
        if ("1".equals(stasType)
                && !MrmsSettleUploadFlags.UPLOADED.equals(trimToNull(record.getSettleUploadStatusCode()))
                && !MrmsSettleUploadFlags.COMMITTED.equals(trimToNull(record.getSettleUploadStatusCode()))) {
            throw new BusinessException(MrmsErrorCodes.UPLOAD_PRECONDITION, "结算已上传状态才能提交结算清单");
        }
        InsuranceEncounterContext ctx = requireSettledContext(record, contractBusNo);
        Upload4102Validator.validate(ctx.getPsnNo(), ctx.getSetlId(), stasType);
        requireExtensionEnabled();
        MedcasSettleListStatusExtensionIn command = new MedcasSettleListStatusExtensionIn();
        command.setContractBusNo(contractBusNo);
        command.setPsnNo(ctx.getPsnNo());
        command.setSetlId(ctx.getSetlId());
        command.setStasType(stasType);
        command.setOperatorId(operatorId);
        MedcasUploadExtensionOut platform = medcasHomepageUploadExtension.modifySettleListStatus(command);
        String inputJson = JSON.toJSONString(command);
        UploadResultDto dto = persistPlatformResult(
                tenantId,
                record.getId(),
                contractBusNo,
                MedcasInfCodes.SETTLE_LIST_STATUS,
                inputJson,
                platform,
                operatorId,
                false,
                record.getSetlListId());
        if (platform.isSuccess()) {
            if ("1".equals(stasType)) {
                uploadLogDomainService.updateCaseRecordSettleUploadStatus(
                        record.getId(),
                        MrmsSettleUploadFlags.COMMITTED,
                        record.getSetlListId(),
                        false,
                        null,
                        operatorId);
            } else {
                // 撤回为待提交：保留 setl_list_id，状态回 1
                uploadLogDomainService.updateCaseRecordSettleUploadStatus(
                        record.getId(),
                        MrmsSettleUploadFlags.UPLOADED,
                        record.getSetlListId(),
                        false,
                        null,
                        operatorId);
            }
        }
        return dto;
    }

    /**
     * 上报前准备：基础字段齐全即可；上传前不归档不冻结，保证可反复编辑保存。
     *
     * @param caseRecordId 病案主键
     * @return 主档
     */
    private CaseRecord prepareForUpload(Long caseRecordId) {
        // Pre：装载主档与首页，校验上报必备标识
        CaseRecord record = caseRecordDomainService.requireById(caseRecordId);
        CaseRecordHomepage homepage = caseRecordHomepageDomainService.requireExistingByCaseRecordId(record.getId());
        if (trimToNull(homepage.getIptMedcasHmpgSn()) == null) {
            throw new BusinessException(MrmsErrorCodes.UPLOAD_PRECONDITION, "首页流水号缺失");
        }
        if (trimToNull(record.getMedcasno()) == null) {
            throw new BusinessException(MrmsErrorCodes.UPLOAD_PRECONDITION, "病案号缺失");
        }
        return record;
    }

    /**
     * 4401 成功后自动归档冻结（自动管理病案：上传后不可再改）。
     *
     * @param caseRecordId 病案主键
     */
    private void ensureArchivedAfterHomepageUpload(Long caseRecordId) {
        Long operatorId = operatorResolver.requireOperatorId();
        // Cmd：隐性推进 SUBMIT→RECEIVE→START_QC→ARCHIVE 并冻结首页
        caseRecordDomainService.ensureArchivedAndFrozenForUpload(caseRecordId, operatorId);
    }

    /**
     * 要求已医保结算上下文。
     *
     * @param record        主档
     * @param contractBusNo 合同业务号
     * @return 上下文
     */
    private InsuranceEncounterContext requireSettledContext(CaseRecord record, String contractBusNo) {
        Optional<InsuranceEncounterContext> insCtxOpt = insuranceEncounterLoader.findContext(
                record.getEncounterId(), contractBusNo);
        if (insCtxOpt.isEmpty()) {
            throw new BusinessException(
                    MrmsErrorCodes.UPLOAD_PRECONDITION, "病人确认结算后才能上报（缺 mdtrt_id/setl_id）");
        }
        InsuranceEncounterContext ctx = insCtxOpt.get();
        if (trimToNull(ctx.getPsnNo()) == null) {
            throw new BusinessException(MrmsErrorCodes.UPLOAD_PRECONDITION, "医保 psn_no 缺失");
        }
        // 定点编码须来自 chs-contract；fin_contract 列常为空，缺配置时提前阻断
        if (trimToNull(ctx.getFixmedinsCode()) == null) {
            throw new BusinessException(
                    MrmsErrorCodes.UPLOAD_PRECONDITION,
                    "定点医药机构编号缺失（请检查 chs-contract.properties 中 contract."
                            + contractBusNo
                            + ".fixmedins_code）");
        }
        return ctx;
    }

    /**
     * 要求 CHS Extension 已启用。
     */
    private void requireExtensionEnabled() {
        if (!medcasHomepageUploadExtension.isEnabled()) {
            throw new BusinessException(
                    MrmsErrorCodes.UPLOAD_PRECONDITION, "医保网关未装配，请启用 chs-jilin 或 chs-tongliao starter");
        }
    }

    /**
     * 院点未开通 4401 时拒绝单侧上传/预览/重试。
     */
    private void assertHomepage4401Enabled() {
        // 通辽等矩阵「暂不对接」：配置 false，与前端入口同关
        if (!medcasUploadProperties.isHomepage4401Enabled()) {
            throw new BusinessException(
                    MrmsErrorCodes.UPLOAD_PRECONDITION, "本院点未开通病案首页上传（4401）");
        }
    }

    /**
     * 院点未开通 4402 时拒绝单侧上传/预览/重试。
     */
    private void assertOrder4402Enabled() {
        // 院点矩阵与前端 4402 菜单同关，避免绕过入口直打 API
        if (!medcasUploadProperties.isOrder4402Enabled()) {
            throw new BusinessException(
                    MrmsErrorCodes.UPLOAD_PRECONDITION, "本院点未开通住院医嘱上传（4402）");
        }
    }

    /**
     * 院点未开通 4701 时拒绝单侧上传/预览/重试。
     */
    private void assertEmr4701Enabled() {
        // 院点矩阵与前端 4701 菜单同关，避免绕过入口直打 API
        if (!medcasUploadProperties.isEmr4701Enabled()) {
            throw new BusinessException(
                    MrmsErrorCodes.UPLOAD_PRECONDITION, "本院点未开通电子病历上传（4701）");
        }
    }

    /**
     * 落上传日志；可选回写 4401 主档状态（4402 等仅记日志，列表按 infno 派生）。
     *
     * @param tenantId 租户
     * @param caseRecordId 病案
     * @param contractBusNo 合同
     * @param infno 交易码
     * @param inputJson 请求体
     * @param platform 平台出参
     * @param operatorId 操作人
     * @param updateChsHomepageFlag 是否回写 4401 主档标志
     * @param setlListId 清单号（可选）
     * @return 结果 DTO
     */
    private UploadResultDto persistPlatformResult(
            Long tenantId,
            Long caseRecordId,
            String contractBusNo,
            String infno,
            String inputJson,
            MedcasUploadExtensionOut platform,
            Long operatorId,
            boolean updateChsHomepageFlag,
            String setlListId) {
        Long contractId = contractQueryService.findOptionalContractEntityByBusNo(contractBusNo)
                .map(contract -> contract.getId())
                .orElse(null);
        String status;
        ChsUploadStatus uploadStatus;
        if (platform.isSuccess()) {
            status = ChsUploadStatus.SUCCESS.getCode();
            uploadStatus = ChsUploadStatus.SUCCESS;
        } else {
            status = ChsUploadStatus.FAILED.getCode();
            uploadStatus = ChsUploadStatus.FAILED;
        }
        UploadLog log = uploadLogDomainService.appendLog(
                tenantId,
                caseRecordId,
                contractBusNo,
                contractId,
                infno,
                status,
                digest(inputJson),
                platform.getInfcode(),
                platform.getErrMsg(),
                JSON.toJSONString(platform),
                operatorId);
        if (updateChsHomepageFlag) {
            uploadLogDomainService.updateCaseRecordUploadStatus(
                    caseRecordId, uploadStatus, platform.getErrMsg(), operatorId);
        }
        UploadResultDto dto = new UploadResultDto();
        dto.setStatusCode(status);
        dto.setUploadLogId(String.valueOf(log.getId()));
        dto.setInfcode(platform.getInfcode());
        dto.setErrMsg(platform.getErrMsg());
        dto.setAssembledAt(LocalDateTime.now());
        dto.setSetlListId(setlListId);
        dto.setSkipped(false);
        return dto;
    }

    /**
     * 非医保住院：仅更新主档 4401 状态为 skipped。
     *
     * @param caseRecordId 病案
     * @param operatorId 操作人
     * @return 跳过结果
     */
    private UploadResultDto skippedResult(Long caseRecordId, Long operatorId) {
        uploadLogDomainService.updateCaseRecordUploadStatus(
                caseRecordId, ChsUploadStatus.SKIPPED, null, operatorId);
        UploadResultDto dto = new UploadResultDto();
        dto.setStatusCode(ChsUploadStatus.SKIPPED.getCode());
        dto.setAssembledAt(LocalDateTime.now());
        dto.setSkipped(true);
        return dto;
    }

    /**
     * 非医保住院：4402 落 skipped 上传日志（列表按 infno 派生，不写主档列）。
     *
     * @param tenantId      租户
     * @param caseRecordId  病案
     * @param contractBusNo 合同业务号
     * @param operatorId    操作人
     * @return 跳过结果
     */
    private UploadResultDto skippedOrderResult(
            Long tenantId, Long caseRecordId, String contractBusNo, Long operatorId) {
        return skippedInfnResult(
                tenantId, caseRecordId, contractBusNo, operatorId,
                MedcasInfCodes.MEDCAS_ORDER, "非医保住院，医嘱上传已跳过");
    }

    /**
     * 非医保住院：按交易号落 skipped 上传日志（不写主档列，不打网关）。
     *
     * @param tenantId      租户
     * @param caseRecordId  病案
     * @param contractBusNo 合同业务号
     * @param operatorId    操作人
     * @param infno         交易号
     * @param errMsg        日志说明文案
     * @return 跳过结果
     */
    private UploadResultDto skippedInfnResult(
            Long tenantId, Long caseRecordId, String contractBusNo, Long operatorId,
            String infno, String errMsg) {
        Long contractId = contractQueryService.findOptionalContractEntityByBusNo(contractBusNo)
                .map(contract -> contract.getId())
                .orElse(null);
        UploadLog log = uploadLogDomainService.appendLog(
                tenantId,
                caseRecordId,
                contractBusNo,
                contractId,
                infno,
                ChsUploadStatus.SKIPPED.getCode(),
                null,
                null,
                errMsg,
                null,
                operatorId);
        UploadResultDto dto = new UploadResultDto();
        dto.setStatusCode(ChsUploadStatus.SKIPPED.getCode());
        dto.setUploadLogId(String.valueOf(log.getId()));
        dto.setAssembledAt(LocalDateTime.now());
        dto.setSkipped(true);
        return dto;
    }

    /**
     * 一键编排中「已成功侧跳过」结果。
     *
     * @return 跳过结果
     */
    private UploadResultDto skippedStepResult() {
        UploadResultDto dto = new UploadResultDto();
        dto.setStatusCode(ChsUploadStatus.SUCCESS.getCode());
        dto.setAssembledAt(LocalDateTime.now());
        dto.setSkipped(true);
        return dto;
    }

    /**
     * 执行一键中的单步；业务/校验异常转为该步失败 DTO，便于前端点名失败步骤。
     *
     * @param stepLabel 步骤标签（写入 errMsg 前缀，如 4401）
     * @param action 实际上传动作
     * @return 成功/跳过/失败结果，不向外抛业务异常
     */
    private UploadResultDto runOneClickStep(String stepLabel, java.util.function.Supplier<UploadResultDto> action) {
        try {
            return action.get();
        } catch (BusinessException ex) {
            // 本步业务/校验失败（含 ValidationException）：落失败结果，由调用方中止后续
            return failedStepResult(stepLabel + "：" + safeExceptionMessage(ex));
        } catch (RuntimeException ex) {
            // 非预期运行时异常同样落本步失败，避免整单被全局异常吞成笼统「上报失败」
            return failedStepResult(stepLabel + "：" + safeExceptionMessage(ex));
        }
    }

    /**
     * 一键编排中某步失败结果（未真正打到平台或平台前校验失败）。
     *
     * @param errMsg 失败原因（含步骤前缀）
     * @return 失败 DTO
     */
    private UploadResultDto failedStepResult(String errMsg) {
        UploadResultDto dto = new UploadResultDto();
        dto.setStatusCode(ChsUploadStatus.FAILED.getCode());
        dto.setAssembledAt(LocalDateTime.now());
        dto.setErrMsg(errMsg);
        return dto;
    }

    /**
     * 异常文案兜底，避免 null。
     *
     * @param ex 异常
     * @return 可读消息
     */
    private String safeExceptionMessage(Throwable ex) {
        if (ex == null) {
            return "未知错误";
        }
        String msg = trimToNull(ex.getMessage());
        if (msg != null) {
            return msg;
        }
        return ex.getClass().getSimpleName();
    }

    /**
     * 分步是否视为成功（success 或 skipped）。
     *
     * @param step 分步结果
     * @return true 可继续下一步
     */
    private boolean isStepOk(UploadResultDto step) {
        if (step == null) {
            return false;
        }
        if (Boolean.TRUE.equals(step.getSkipped())) {
            return true;
        }
        return ChsUploadStatus.SUCCESS.getCode().equals(trimToNull(step.getStatusCode()));
    }

    /**
     * 载荷 JSON 序列化。
     *
     * @param payload 对象
     * @param label 标签（错误提示）
     * @return JSON
     */
    private String serialize(Object payload, String label) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception ex) {
            throw new BusinessException(MrmsErrorCodes.UPLOAD_ASSEMBLE_VALIDATION, label + " 载荷序列化失败");
        }
    }

    /**
     * 请求体 SHA-256 摘要（截断 128 字符）。
     *
     * @param json JSON
     * @return 摘要
     */
    private String digest(String json) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(json.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            String full = sb.toString();
            if (full.length() > 128) {
                return full.substring(0, 128);
            }
            return full;
        } catch (Exception ex) {
            return null;
        }
    }

    /**
     * 校验病案主键。
     *
     * @param caseRecordId 主键
     * @return 主键
     */
    private Long requireCaseRecordId(Long caseRecordId) {
        if (caseRecordId == null) {
            throw new ValidationException("病案主档主键不能为空");
        }
        return caseRecordId;
    }

    /**
     * 显式合同号必填（无病案可解析时）。
     *
     * @param contractBusNo 请求合同号
     * @return 非空合同号
     */
    private String requireExplicitContractBusNo(String contractBusNo) {
        String explicit = trimToNull(contractBusNo);
        if (explicit == null) {
            throw new ValidationException("费用性质 contractBusNo 不能为空");
        }
        return explicit;
    }

    /**
     * 解析费用性质业务号：请求显式传入优先，否则取就诊医保账户合同号。
     *
     * @param encounterId 就诊主键
     * @param contractBusNo 请求中的合同号，可空
     * @return 非空合同业务号
     */
    private String resolveContractBusNo(long encounterId, String contractBusNo) {
        String explicit = trimToNull(contractBusNo);
        if (explicit != null) {
            return explicit;
        }
        Account ybAccount = accountQueryService.getYbAccount(encounterId);
        if (ybAccount == null || trimToNull(ybAccount.getContractNo()) == null) {
            throw new ValidationException("费用性质 contractBusNo 不能为空（就诊无医保账户合同）");
        }
        return ybAccount.getContractNo().trim();
    }
}
