package com.company.sales.module.channel.controller.admin.importexcel.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - Excel 导入记录")
@Data
public class ImportBatchRespVO {
    private Long id;
    private String fileName;
    @Schema(description = "applied 已应用、reverted 已撤回、partial 部分撤回")
    private String status;
    private Integer rowCount;
    private Integer changeCount;
    @Schema(description = "新建、更新、跳过、失败及各类变化计数")
    private Map<String, Object> stats;
    private Map<String, Object> debtBefore;
    private Map<String, Object> debtAfter;
    private LocalDateTime appliedTime;
    private LocalDateTime revertedTime;
    private String creator;
    @Schema(description = "是否可以撤回（只能撤回最近一次）")
    private Boolean revertible;
    private List<Change> changes = new ArrayList<>();

    @Data
    public static class Change {
        private Integer seq;
        private Long opportunityId;
        private String opportunityName;
        private String changeType;
        private String message;
        private Boolean reverted;
    }

    @Schema(description = "撤回检查")
    @Data
    public static class RevertCheck {
        private boolean allowed;
        private String reason;
        private Integer opportunityCount = 0;
        private Integer changeCount = 0;
        @Schema(description = "导入后又改过的商机，整批撤回时会冲突")
        private List<Conflict> conflicts = new ArrayList<>();
    }

    @Data
    public static class Conflict {
        private Long opportunityId;
        private String opportunityName;
        @Schema(description = "导入后发生的改动（最多 3 条）")
        private List<String> laterChanges;
    }

    @Schema(description = "撤回结果")
    @Data
    public static class RevertResult {
        private String status;
        private Integer reverted = 0;
        private Integer skipped = 0;
        private Integer failed = 0;
        private List<String> errors = new ArrayList<>();
    }
}
