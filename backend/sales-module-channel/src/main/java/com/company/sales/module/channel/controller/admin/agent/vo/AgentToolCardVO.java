package com.company.sales.module.channel.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Schema(description = "管理后台 - 业务助手待确认操作卡片（字段可编辑）")
@Data
public class AgentToolCardVO {

    @Schema(description = "工具调用编号（确认时回传）")
    private String toolCallId;

    @Schema(description = "工具名")
    private String toolName;

    @Schema(description = "业务动作类型，如 opportunity.create")
    private String actionType;

    @Schema(description = "卡片标题")
    private String title;

    @Schema(description = "提示说明，如「渠道 XX 不存在，确认后新建」")
    private List<String> notes = new ArrayList<>();

    @Schema(description = "字段：hidden/readonly 不可修改")
    private List<Field> fields = new ArrayList<>();

    @Schema(description = "无法执行的原因（如没有权限、商机不可见）；有值时前端只允许拒绝")
    private String error;

    @Schema(description = "卡片字段")
    @Data
    public static class Field {
        private String key;
        private String label;
        /** text、textarea、number、date、select、readonly、hidden */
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

        public boolean editable() {
            return !"hidden".equals(type) && !"readonly".equals(type);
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
