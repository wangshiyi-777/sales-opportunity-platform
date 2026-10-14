package com.company.sales.module.channel.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Schema(description = "管理后台 - 业务助手对话响应")
@Data
public class AgentChatRespVO {

    @Schema(description = "助手回复文本")
    private String reply;

    @Schema(description = "结构化卡片：查询结果、商机信息、待确认操作")
    private List<Card> cards = new ArrayList<>();

    @Schema(description = "本次运行编号（留痕）")
    private Long runId;

    @Schema(description = "是否由大模型生成；false 表示未配置模型或调用失败，按规则处理")
    private Boolean llm;

    @Schema(description = "助手卡片")
    @Data
    public static class Card {
        @Schema(description = "pipeline 链路查询、opportunities 商机列表、opportunity 商机详情、summary 经营汇总、pending 待确认操作")
        private String type;
        @Schema(description = "卡片数据")
        private Object data;
        @Schema(description = "待确认操作（type=pending 时）")
        private PendingCard pending;
    }

    @Schema(description = "待确认操作卡片：字段可在确认前修改")
    @Data
    public static class PendingCard {
        private Long actionId;
        private String actionType;
        private String title;
        /** 提示，如「华东渠道 将作为新主体创建」 */
        private List<String> notes;
        private List<Field> fields;
        private LocalDateTime expireTime;
    }

    @Schema(description = "可编辑字段")
    @Data
    public static class Field {
        private String key;
        private String label;
        /** text、textarea、number、date、select */
        private String type;
        private Object value;
        private Boolean required;
        private List<Option> options;

        public static Field of(String key, String label, String type, Object value, boolean required) {
            Field field = new Field();
            field.setKey(key);
            field.setLabel(label);
            field.setType(type);
            field.setValue(value);
            field.setRequired(required);
            return field;
        }

        public Field options(List<Option> options) {
            this.options = options;
            return this;
        }
    }

    @Schema(description = "下拉选项")
    @Data
    public static class Option {
        private String value;
        private String label;

        public static Option of(String value, String label) {
            Option option = new Option();
            option.setValue(value);
            option.setLabel(label);
            return option;
        }
    }
}
