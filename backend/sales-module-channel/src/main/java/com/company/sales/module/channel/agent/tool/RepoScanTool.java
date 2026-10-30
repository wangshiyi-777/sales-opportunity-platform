package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.service.dev.ChannelDevRepositoryService;
import com.company.sales.module.channel.service.dev.ChannelDevScanService;
import org.springframework.stereotype.Component;

/** 取侦察结果：接口、实体、权限、前后端对应等硬事实（不调模型）。 */
@Component
public class RepoScanTool extends AbstractChannelRepoTool {

    private final ChannelDevScanService scanService;

    public RepoScanTool(ChannelDevRepositoryService repositoryService,
                        ChannelDevScanService scanService) {
        super("repo_scan", "取侦察结果",
                "取当前仓库的侦察结果（纯程序扫出来的硬事实：接口、实体、权限、前后端对应等）。"
                        + "开始分析前先看它，据此划分业务模块。",
                "{\"type\":\"object\",\"properties\":{}}",
                repositoryService);
        this.scanService = scanService;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        DevRepositoryDO repository = requireRepository();
        java.util.Map<String, Object> scan = scanService.runScan(repository);
        if (scan == null) {
            return error("读不到本地副本，侦察结果不可用");
        }
        return ok("已取侦察结果", scan);
    }
}
