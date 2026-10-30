package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.service.dev.ChannelRepoDeepAgentService;
import com.company.sales.module.channel.service.dev.ChannelDevRepositoryService;
import org.springframework.stereotype.Component;

import java.util.Map;

/** 读一个仓库已有的深度报告（做对照合同范围时用）。 */
@Component
public class DeepReportTool extends AbstractChannelRepoTool {

    private final ChannelRepoDeepAgentService deepService;

    /**
     * 深度分析服务要**懒加载**：它依赖融光运行时（发起运行/推进编排），
     * 而运行时又反向依赖「工具」bean——直接注入会成环（启动即失败）。
     * 这个工具只在真的被调用时才需要它。
     */
    public DeepReportTool(ChannelDevRepositoryService repositoryService,
                          @org.springframework.context.annotation.Lazy ChannelRepoDeepAgentService deepService) {
        super("deep_report", "读深度报告",
                "读当前仓库已有的深度分析报告（模块、实体、操作、疑点）。"
                        + "对照合同范围这类任务先看它，再决定去代码里核什么。",
                "{\"type\":\"object\",\"properties\":{}}",
                repositoryService);
        this.deepService = deepService;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        DevRepositoryDO repository = requireRepository();
        Map<String, Object> report = deepService.report(repository.getId());
        if (report == null || report.isEmpty()) {
            return ok("该仓库还没有深度报告", null);
        }
        return ok("已取深度报告", report);
    }
}
