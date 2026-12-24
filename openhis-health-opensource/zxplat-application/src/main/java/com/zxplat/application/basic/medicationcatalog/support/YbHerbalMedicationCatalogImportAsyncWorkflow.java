/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.medicationcatalog.support;

import com.zxplat.application.basic.medicationcatalog.request.CreateMedicationCatalogRequest;
import com.zxplat.application.shared.option.TerminologyOptionLoader;
import com.zxplat.domain.infrastructure.integration.insurance.catalog.InsuranceMedicationCatalogRow;
import com.zxplat.domain.infrastructure.integration.insurance.catalog.InsuranceMedicationCatalogSourceExtension;
import com.zxplat.domain.medication.medicationdefinition.service.MedicationDefinitionQueryService;
import com.zxplat.domain.share.constants.DailySettlementSharedConstants;
import com.zxplat.domain.share.constants.TerminologyCodeSystemNameConstants;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.exception.ValidationException;
import com.zxplat.framework.core.application.util.StringUtils;
import com.zxplat.framework.core.infrastructure.multitenancy.TenantContext;
import com.zxplat.framework.core.infrastructure.multitenancy.TenantUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * 医保饮片目录异步导入：从 yb_national_catalog_item（list_type=102）灌入 med_medication_definition（category=4）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class YbHerbalMedicationCatalogImportAsyncWorkflow {

    public static final String DEFAULT_LIST_TYPE = "102";

    private final TenantContext tenantContext;
    private final InsuranceMedicationCatalogSourceExtension medicationCatalogSourceExtension;
    private final MedicationDefinitionQueryService medicationDefinitionQueryService;
    private final TerminologyOptionLoader terminologyOptionLoader;
    private final MedicationCatalogBusNoSequenceSync medicationCatalogBusNoSequenceSync;

    private final ConcurrentHashMap<String, YbHerbalMedicationCatalogImportJob> jobs = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Consumer<CreateMedicationCatalogRequest>> creators =
        new ConcurrentHashMap<>();

    private final ExecutorService importExecutor = Executors.newFixedThreadPool(1, r -> {
        Thread t = new Thread(r, "yb-herbal-catalog-import");
        t.setDaemon(true);
        return t;
    });

    /**
     * 启动异步导入。
     *
     * @param listType 医保 list_type；空则 102
     * @param orgId    医院机构
     * @param creator  单行创建回调（通常 AppService::createOneForImport）
     * @return jobId
     */
    public String startImport(
        String listType,
        Long orgId,
        Consumer<CreateMedicationCatalogRequest> creator
    ) {
        if (orgId == null) {
            throw new ValidationException("从医保导入饮片失败：未选择医院上下文");
        }
        if (creator == null) {
            throw new ValidationException("从医保导入饮片失败：缺少写入回调");
        }
        String type = StringUtils.isEmpty(listType) ? DEFAULT_LIST_TYPE : listType.trim();
        if (!medicationCatalogSourceExtension.isEnabled()) {
            throw new ValidationException(
                "从医保导入饮片失败：未启用医保模块，请先启用 CHS 并下载 1302 中药饮片目录");
        }
        String jobId = "YB-HERB-IMP-" + UUID.randomUUID().toString().replace("-", "");
        YbHerbalMedicationCatalogImportJob job = new YbHerbalMedicationCatalogImportJob();
        job.setJobId(jobId);
        job.setListType(type);
        job.setOrgId(orgId);
        job.setStatus(YbHerbalMedicationCatalogImportJob.STATUS_PENDING);
        job.setPercent(0);
        job.setMessage("排队中");
        job.setTenantId(TenantUtils.getCurrentTenantId());
        jobs.put(jobId, job);
        creators.put(jobId, creator);

        SecurityContext securityContext = SecurityContextHolder.getContext();
        importExecutor.execute(() -> this.runJob(jobId, securityContext));
        return jobId;
    }

    /**
     * 查询任务进度。
     *
     * @param jobId 任务 ID
     * @return 任务快照
     */
    public YbHerbalMedicationCatalogImportJob getJob(String jobId) {
        if (StringUtils.isEmpty(jobId)) {
            throw new BusinessException("YB_HERBAL_IMPORT_001", "查询导入进度失败：jobId 不能为空");
        }
        YbHerbalMedicationCatalogImportJob job = jobs.get(jobId.trim());
        if (job == null) {
            throw new BusinessException("YB_HERBAL_IMPORT_002", "查询导入进度失败：任务不存在或已过期");
        }
        return job;
    }

    private void runJob(String jobId, SecurityContext securityContext) {
        YbHerbalMedicationCatalogImportJob job = jobs.get(jobId);
        Consumer<CreateMedicationCatalogRequest> creator = creators.get(jobId);
        if (job == null || creator == null) {
            return;
        }
        SecurityContextHolder.setContext(securityContext);
        if (job.getTenantId() != null) {
            tenantContext.setCurrentTenantId(job.getTenantId());
        }
        String listType = job.getListType();
        try {
            job.setStatus(YbHerbalMedicationCatalogImportJob.STATUS_RUNNING);
            job.setStage(YbHerbalMedicationCatalogImportJob.STAGE_LOADING);
            job.setPercent(5);
            job.setMessage("正在读取医保中药饮片目录（list_type=" + listType + "）…");

            List<InsuranceMedicationCatalogRow> sourceRows =
                medicationCatalogSourceExtension.listActiveRows(listType);
            if (sourceRows == null || sourceRows.isEmpty()) {
                throw new ValidationException(
                    "从医保导入饮片失败：本地无 list_type=" + listType
                        + " 数据，请先在「导入医保目录」下载 1302 中药饮片");
            }
            job.setTotal(sourceRows.size());
            job.setStage(YbHerbalMedicationCatalogImportJob.STAGE_WRITING);
            job.setPercent(10);
            job.setMessage("正在写入药品目录…");

            medicationCatalogBusNoSequenceSync.syncFromExistingDefinitions();
            String unitCode = this.resolveDefaultUnitCode();
            // Pre：批量预取机构内已有医保码，避免 support 直连 Repository，也避免逐行 count
            Set<String> sourceYbNos = new HashSet<>();
            for (InsuranceMedicationCatalogRow source : sourceRows) {
                if (source == null) {
                    continue;
                }
                String code = StringUtils.trimToNull(source.getHilistCode());
                if (code != null) {
                    sourceYbNos.add(code);
                }
            }
            Set<String> existingYbNos = new HashSet<>(
                medicationDefinitionQueryService.findExistingYbNosByOrgId(job.getOrgId(), sourceYbNos));
            int created = 0;
            int skipped = 0;
            int processed = 0;
            for (InsuranceMedicationCatalogRow source : sourceRows) {
                processed++;
                job.setProcessed(processed);
                int percent = 10 + (int) Math.min(89, Math.floor(processed * 89.0 / sourceRows.size()));
                job.setPercent(percent);
                job.setMessage("正在写入 " + processed + "/" + sourceRows.size());
                if (source == null) {
                    continue;
                }
                String code = StringUtils.trimToNull(source.getHilistCode());
                String name = StringUtils.trimToNull(source.getHilistName());
                if (code == null || name == null) {
                    continue;
                }
                // 机构内同医保码已存在（含本批刚写入）则跳过，避免重复建档
                if (existingYbNos.contains(code)) {
                    skipped++;
                    job.setSkippedCount(skipped);
                    continue;
                }
                CreateMedicationCatalogRequest request =
                    this.toCreateRequest(source, job.getOrgId(), unitCode);
                creator.accept(request);
                existingYbNos.add(code);
                created++;
                job.setSuccessCount(created);
            }

            job.setSuccessCount(created);
            job.setSkippedCount(skipped);
            job.setProcessed(processed);
            job.setStatus(YbHerbalMedicationCatalogImportJob.STATUS_SUCCEEDED);
            job.setStage(YbHerbalMedicationCatalogImportJob.STAGE_DONE);
            job.setPercent(100);
            job.setMessage("导入完成：新建 " + created + " 条，已存在跳过 " + skipped + " 条");
            log.info("医保饮片目录导入完成 jobId={}, listType={}, created={}, skipped={}",
                jobId, listType, created, skipped);
        } catch (Exception ex) {
            log.error("医保饮片目录导入失败 jobId={}, listType={}", jobId, listType, ex);
            job.setStatus(YbHerbalMedicationCatalogImportJob.STATUS_FAILED);
            job.setStage(YbHerbalMedicationCatalogImportJob.STAGE_DONE);
            job.setPercent(100);
            String msg = ex.getMessage();
            if (StringUtils.isEmpty(msg)) {
                msg = ex.getClass().getSimpleName();
            }
            job.setMessage("导入失败：" + msg);
        } finally {
            creators.remove(jobId);
            SecurityContextHolder.clearContext();
        }
    }

    private CreateMedicationCatalogRequest toCreateRequest(
        InsuranceMedicationCatalogRow source,
        Long orgId,
        String unitCode
    ) {
        CreateMedicationCatalogRequest request = new CreateMedicationCatalogRequest();
        String name = source.getHilistName().trim();
        request.setOrgId(orgId);
        request.setName(name);
        request.setMerchandiseName(name);
        request.setPyStr(StringUtils.trimToNull(source.getPinyin()));
        request.setYbNo(source.getHilistCode().trim());
        request.setYbMatchFlag(Boolean.FALSE);
        request.setCategoryCode(DailySettlementSharedConstants.MEDICATION_CATEGORY_HERBAL_CODE);
        request.setTotalVolume(StringUtils.trimToNull(source.getSpec()));
        request.setApprovalNumber(StringUtils.trimToNull(source.getAprvno()));
        request.setChrgitmLv(normalizeChrgitmLv(source.getChrgitmLv()));
        request.setDefinition("医保饮片目录自动导入");

        request.setDoseUnitCode(unitCode);
        request.setPurchaseUnitCode(unitCode);
        request.setSplitUnitCode(unitCode);
        request.setPackageUnitCode(unitCode);
        request.setStockUnitCode(unitCode);
        request.setTraceUnitCode(unitCode);
        request.setPurchaseUnitRatio(BigDecimal.ONE);
        request.setPackageUnitRatio(BigDecimal.ONE);
        request.setStockUnitRatio(BigDecimal.ONE);
        request.setDoseUnitRatio(BigDecimal.ONE);
        request.setTraceUnitRatio(BigDecimal.ONE);
        request.setPartAttributeEnum("2");
        request.setDose(BigDecimal.ONE);
        request.setActiveFlag(Boolean.TRUE);
        return request;
    }

    private String resolveDefaultUnitCode() {
        List<OptionDto> unitOptions = terminologyOptionLoader.loadOptions(
            TerminologyCodeSystemNameConstants.UNIT_CODE);
        String hit = pickUnitCode(unitOptions);
        if (hit != null) {
            return hit;
        }
        List<OptionDto> doseOptions = terminologyOptionLoader.loadOptions(
            TerminologyCodeSystemNameConstants.DOSE_UNIT);
        hit = pickUnitCode(doseOptions);
        if (hit != null) {
            return hit;
        }
        throw new ValidationException("从医保导入饮片失败：术语中未找到「克」单位，请先维护计量单位");
    }

    private static String pickUnitCode(List<OptionDto> options) {
        if (options == null || options.isEmpty()) {
            return null;
        }
        for (OptionDto option : options) {
            if (option == null) {
                continue;
            }
            String label = option.getLabel() == null ? "" : option.getLabel().trim().toLowerCase(Locale.ROOT);
            String value = option.getValue() == null ? "" : option.getValue().trim();
            if (label.contains("克") || "g".equalsIgnoreCase(label) || "g".equalsIgnoreCase(value)
                || "gram".equalsIgnoreCase(label)) {
                return value.isEmpty() ? null : value;
            }
        }
        return null;
    }

    private static Integer normalizeChrgitmLv(String raw) {
        String text = StringUtils.trimToNull(raw);
        if (text == null) {
            return null;
        }
        if ("1".equals(text) || "01".equals(text) || text.contains("甲")) {
            return 1;
        }
        if ("2".equals(text) || "02".equals(text) || text.contains("乙")) {
            return 2;
        }
        if ("3".equals(text) || "03".equals(text) || text.contains("丙")) {
            return 3;
        }
        try {
            return Integer.valueOf(text.replaceFirst("^0+", ""));
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
