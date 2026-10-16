package com.company.sales.module.channel.controller.admin.nlquery.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 一句话问数据 Response VO（只读，口径透明）")
@Data
public class NlQueryRespVO {

    @Schema(description = "命中的意图，未命中为空")
    private String matchedIntent;

    @Schema(description = "意图名称")
    private String intentLabel;

    @Schema(description = "自然语言回答")
    private String answer;

    @Schema(description = "实际执行的固定 SQL（口径透明）")
    private String sql;

    @Schema(description = "查询结果（列名为中文）")
    private List<Map<String, Object>> rows = new ArrayList<>();

    @Schema(description = "支持的问题类型")
    private List<IntentOption> supportedIntents = new ArrayList<>();

    @Schema(description = "支持的问题类型")
    @Data
    public static class IntentOption {

        @Schema(description = "标识")
        private String key;

        @Schema(description = "名称")
        private String label;

        @Schema(description = "示例")
        private String example;
    }
}
