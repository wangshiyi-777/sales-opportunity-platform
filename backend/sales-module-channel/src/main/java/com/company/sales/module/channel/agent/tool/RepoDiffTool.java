package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.service.dev.ChannelDevBrowseService;
import com.company.sales.module.channel.service.dev.ChannelDevRepositoryService;
import org.springframework.stereotype.Component;

import java.util.Map;

/** 看某个文件在某个提交上的差异（做代码审查时用）。 */
@Component
public class RepoDiffTool extends AbstractChannelRepoTool {

    private final ChannelDevBrowseService browseService;

    public RepoDiffTool(ChannelDevRepositoryService repositoryService,
                        ChannelDevBrowseService browseService) {
        super("repo_diff", "看差异",
                "看当前仓库里某个文件在某个提交（sha）上的差异（新增/删除/上下文行）。做代码审查时用它。",
                "{\"type\":\"object\",\"properties\":{"
                        + "\"sha\":{\"type\":\"string\",\"description\":\"提交号\"},"
                        + "\"path\":{\"type\":\"string\",\"description\":\"文件路径\"}"
                        + "},\"required\":[\"sha\",\"path\"]}",
                repositoryService);
        this.browseService = browseService;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        DevRepositoryDO repository = requireRepository();
        String sha = input.getStr("sha");
        String path = input.getStr("path");
        if (sha == null || sha.isBlank() || path == null || path.isBlank()) {
            return error("缺少 sha 或 path");
        }
        Map<String, Object> diff = browseService.commitDiff(repository.getId(), sha, path);
        return ok("已取差异", diff);
    }
}
