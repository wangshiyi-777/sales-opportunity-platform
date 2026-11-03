package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.service.dev.ChannelDevBrowseService;
import com.company.sales.module.channel.service.dev.ChannelDevMirrorService;
import com.company.sales.module.channel.service.dev.ChannelDevRepositoryService;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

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
                        + "找某个字段/规则写在哪里时用它。命中行中的敏感信息会被打码。最多 " + MAX_HITS + " 条命中。",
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
        // 命中行里可能直接就是配置里的密码 / 密钥（application.yml、.env…）。
        // git grep 只负责取，打码统一走 ChannelDevBrowseService.maskLine，与 repo_read 同一套规则。
        List<Map<String, Object>> masked = new ArrayList<>(hits.size());
        for (Map<String, Object> hit : hits) {
            Map<String, Object> item = new LinkedHashMap<>(hit);
            String path = item.get("path") == null ? "" : String.valueOf(item.get("path"));
            String text = item.get("text") == null ? null : String.valueOf(item.get("text"));
            String safe = ChannelDevBrowseService.maskLine(path, text);
            item.put("text", safe);
            item.put("redacted", !Objects.equals(text, safe));
            masked.add(item);
        }
        return ok("命中 " + masked.size() + " 条", masked);
    }
}
