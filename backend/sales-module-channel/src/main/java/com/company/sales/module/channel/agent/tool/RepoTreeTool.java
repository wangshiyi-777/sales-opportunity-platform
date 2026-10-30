package com.company.sales.module.channel.agent.tool;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.service.dev.ChannelDevBrowseService;
import com.company.sales.module.channel.service.dev.ChannelDevMirrorService;
import com.company.sales.module.channel.service.dev.ChannelDevRepositoryService;
import com.company.sales.module.channel.service.dev.CodeupClient;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 列目录：看仓库某个目录下有哪些文件与子目录。 */
@Component
public class RepoTreeTool extends AbstractChannelRepoTool {

    /** 成本护栏：目录项也会进对话历史并每轮重发，见 {@link RepoReadTool} */
    private static final int MAX_ENTRIES = 200;

    private final ChannelDevBrowseService browseService;
    private final ChannelDevMirrorService mirrorService;

    public RepoTreeTool(ChannelDevRepositoryService repositoryService,
                        ChannelDevBrowseService browseService,
                        ChannelDevMirrorService mirrorService) {
        super("repo_tree", "列目录",
                "列出当前仓库某个目录下的文件与子目录（一级）。path 留空表示根目录。"
                        + "先看目录结构，再决定读哪些文件。",
                "{\"type\":\"object\",\"properties\":{"
                        + "\"path\":{\"type\":\"string\",\"description\":\"目录路径，留空表示根目录\"}"
                        + "}}",
                repositoryService);
        this.browseService = browseService;
        this.mirrorService = mirrorService;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        DevRepositoryDO repository = requireRepository();
        String path = StrUtil.blankToDefault(input.getStr("path"), "");
        String ref = mirrorService.resolveRef(repository);
        List<CodeupClient.TreeEntry> entries = browseService.tree(repository.getId(), ref, path);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (CodeupClient.TreeEntry entry : entries) {
            if (rows.size() >= MAX_ENTRIES) {
                break;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("path", entry.path());
            row.put("name", entry.name());
            row.put("directory", entry.directory());
            rows.add(row);
        }
        return ok("共 " + entries.size() + " 项" + (entries.size() > MAX_ENTRIES ? "（只列前 " + MAX_ENTRIES + "）" : ""),
                rows);
    }
}
