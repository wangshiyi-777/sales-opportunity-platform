package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.service.dev.ChannelDevMirrorService;
import com.company.sales.module.channel.service.dev.ChannelDevRepositoryService;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/** 最近提交：看仓库最近改了什么。 */
@Component
public class RepoCommitsTool extends AbstractChannelRepoTool {

    private final ChannelDevMirrorService mirrorService;

    public RepoCommitsTool(ChannelDevRepositoryService repositoryService,
                           ChannelDevMirrorService mirrorService) {
        super("repo_commits", "最近提交",
                "看当前仓库最近的提交（提交号、作者、时间、说明）。想了解「最近改了什么」时用它。",
                "{\"type\":\"object\",\"properties\":{"
                        + "\"limit\":{\"type\":\"integer\",\"description\":\"返回条数，默认 20，最多 100\"},"
                        + "\"skip\":{\"type\":\"integer\",\"description\":\"跳过多少条，默认 0\"}"
                        + "}}",
                repositoryService);
        this.mirrorService = mirrorService;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        DevRepositoryDO repository = requireRepository();
        Integer limit = input.getInt("limit");
        Integer skip = input.getInt("skip");
        String ref = mirrorService.resolveRef(repository);
        List<Map<String, Object>> commits = mirrorService.commits(
                repository, ref, limit == null ? 20 : Math.min(limit, 100), skip == null ? 0 : skip);
        return ok("共 " + commits.size() + " 条提交", commits);
    }
}
