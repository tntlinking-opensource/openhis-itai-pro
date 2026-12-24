/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.patient.command;

import com.zxplat.domain.share.command.BatchCommand;
import lombok.Getter;
import lombok.Setter;

/**
 * 更新患者姓名命令（挂号复用纠偏等窄写路径，同步刷新拼音/五笔检索码）。
 */
@Getter
@Setter
public class UpdatePatientNameCommand extends BatchCommand<UpdatePatientNameCommand.UpdatePatientNameItemCommand> {

    /**
     * 更新患者姓名子命令。
     */
    @Getter
    @Setter
    public static class UpdatePatientNameItemCommand {

        /**
         * 患者标识。
         */
        private Long patientId;

        /**
         * 新姓名（须非空）。
         */
        private String name;
    }
}
