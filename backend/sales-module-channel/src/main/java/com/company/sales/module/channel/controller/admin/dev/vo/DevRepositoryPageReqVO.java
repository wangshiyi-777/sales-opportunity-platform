package com.company.sales.module.channel.controller.admin.dev.vo;

import com.company.sales.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 代码仓库分页查询")
@Data
@EqualsAndHashCode(callSuper = true)
public class DevRepositoryPageReqVO extends PageParam {

    @Schema(description = "仓库名或路径关键词")
    private String keyword;

    @Schema(description = "匹配状态：unanalyzed/pending/matched/shelved/ignored/internal")
    private String matchStatus;

    @Schema(description = "是否已归档")
    private Boolean archived;

    @Schema(description = "Codeup 上是否已删除")
    private Boolean remoteDeleted;

}
