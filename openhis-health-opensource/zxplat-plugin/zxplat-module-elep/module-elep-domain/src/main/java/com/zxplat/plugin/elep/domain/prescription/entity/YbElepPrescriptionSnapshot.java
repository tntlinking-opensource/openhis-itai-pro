/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.prescription.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;
import org.springframework.data.domain.Persistable;

import java.time.LocalDateTime;

/**
 * 电子处方快照：再开真源。
 * <p>主键与处方共用（{@code prescription_id} / FK as PK）。不继承 {@code BaseAuditedEntity}，
 * 避免雪花 {@code @SnowflakeId} + 手写 id 触发 {@code detached entity} / merge 误 UPDATE。
 * 审计字段由调用方写入；勿挂 {@code AuditingEntityListener}。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "yb_elep_prescription_snapshot")
/** 复用 AuditedEntityBase 已注册的 deletedFilter，勿再声明 @FilterDef。 */
@Filter(name = "deletedFilter", condition = "is_deleted = :isDeleted")
public class YbElepPrescriptionSnapshot implements Persistable<Long> {

    /** 处方主键（PK/FK）。 */
    @Id
    @Column(name = "prescription_id", nullable = false)
    private Long id;

    @Column(name = "upload_request_json", columnDefinition = "TEXT")
    private String uploadRequestJson;

    @Column(name = "upload_response_json", columnDefinition = "TEXT")
    private String uploadResponseJson;

    @Column(name = "sign_response_json", columnDefinition = "TEXT")
    private String signResponseJson;

    @Column(name = "upload_confirm_json", columnDefinition = "TEXT")
    private String uploadConfirmJson;

    @Column(name = "pdf_file_path", length = 512)
    private String pdfFilePath;

    @Column(name = "pdf_file_hash", length = 128)
    private String pdfFileHash;

    @Column(name = "tenant_id")
    private Long tenantId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "updated_by")
    private Long updatedBy;

    @Column(name = "is_deleted", nullable = false)
    private Boolean isDeleted = false;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @Column(name = "deleted_by")
    private Long deletedBy;

    @Transient
    private boolean newEntity = true;

    @Override
    public boolean isNew() {
        return newEntity;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        this.newEntity = false;
    }

    /**
     * 手动设共享主键后标记为新建（{@code save} 走 persist）。
     */
    public void markNew() {
        this.newEntity = true;
    }
}
