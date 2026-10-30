package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.service.dev.ChannelDevMirrorService;
import com.company.sales.module.channel.service.dev.ChannelDevRepositoryService;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/** 搜代码：在仓库里搜关键字或正则。 */
@Component
public class RepoGrepTool extends AbstractChannelRepoTool {

    /** 成本护栏：单次命中的行会进对话历史，且每轮重发，见 {@link RepoReadTool} */
    private static final int MAX_HITS = 40;

    private final ChannelDevMirrorService mirrorService;

    public RepoGrepTool(ChannelDevRepositoryService repositoryService,
                        ChannelDevMirrorService mirrorService) {
        super("repo_grep", "搜代码",
                "在当前仓库里搜关键字或正则（git grep，区分大小写，扩展正则）。返回命中的 文件:行:内容。"
                        + "找某个字段/规则写在哪里时用它。最多 " + MAX_HITS + " 条命中。",
                "{\"type\":\"object\",\"properties\":{"
                        + "\"pattern\":{\"type\":\"string\",\"description\":\"关键字或正则\"},"
                        + "\"limit\":{\"type\":\"integer\",\"description\":\"最多返回多少条，默认 100\"}"
                        + "},\"required\":[\"pattern\"]}",
                repositoryService);
        this.mirrorService = mirrorService;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        DevRepositoryDO repository = requireRepository();
        String pattern = input.getStr("pattern");
        if (pattern == null || pattern.isBlank()) {
            return error("缺少 pattern");
        }
        Integer limit = input.getInt("limit");
        String ref = mirrorService.resolveRef(repository);
        List<Map<String, Object>> hits = mirrorService.grep(
                repository, ref, pattern, limit == null ? MAX_HITS : Math.min(limit, MAX_HITS));
        return ok("命中 " + hits.size() + " 条", hits);
    }
}
