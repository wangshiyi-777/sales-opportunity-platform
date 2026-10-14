package com.company.sales.module.channel.controller.admin.mobile.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "移动端 - AI 对话响应")
@Data
public class ChannelMobileChatRespVO {

    @Schema(description = "识别到的意图")
    private String intent;

    @Schema(description = "回复文本")
    private String reply;

    @Schema(description = "结构化结果（项目列表/金额汇总等，视意图而定）")
    private Object data;

    @Schema(description = "建议的后续快捷指令")
    private List<String> suggestions;

    @Schema(description = "待用户确认的写操作；为空表示本次没有写操作")
    private PendingAction pendingAction;

    @Schema(description = "移动端 - 待确认写操作预览")
    @Data
    public static class PendingAction {

        @Schema(description = "待确认操作编号（确认/取消时回传）")
        private Long actionId;

        @Schema(description = "操作类型")
        private String actionType;

        @Schema(description = "预览标题")
        private String title;

        @Schema(description = "预览明细")
        private List<String> lines;

        @Schema(description = "过期时间，过期后需重新发起")
        private LocalDateTime expireTime;

    }

}
