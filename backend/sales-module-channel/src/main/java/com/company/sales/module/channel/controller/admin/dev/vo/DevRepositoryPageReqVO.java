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

    @Schema(description = "分析状态：none/queued/running/done/failed")
    private String analysisStatus;

    @Schema(description = "角色：前端/后端/小程序/管理后台/接口服务/组件库/脚手架")
    private String role;

    @Schema(description = "按同组折叠：一组算一行（分页在后端按组算，避免被分页切开）")
    private Boolean groupCollapse;

    @Schema(description = "只看某个同组（点「展开」时用）")
    private String groupKey;

    @Schema(description = "推荐把握度：confident 有把握 / weak 没把握 / none 无推荐")
    private String suggestion;

    @Schema(description = "代码组路径（path_with_namespace 的前缀）")
    private String codeGroup;

    @Schema(description = "匹配状态（多个，搁置·忽略页签用）")
    private java.util.List<String> matchStatusList;

    @Schema(description = "排序：activity 最近活动（默认）/ name 仓库名 / confidence 推荐把握度 / analysis 分析状态（失败在前）/ newest 最近加入")
    private String sort;

}
