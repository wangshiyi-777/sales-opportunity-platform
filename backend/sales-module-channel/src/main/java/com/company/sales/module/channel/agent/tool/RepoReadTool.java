package com.company.sales.module.channel.agent.tool;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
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

/** 读文件：一次读一个或几个文件，可只取某几行。 */
@Component
public class RepoReadTool extends AbstractChannelRepoTool {

    /**
     * 一次最多读几个文件。
     *
     * <p>这几个上限是**成本护栏**：工具回填会进入对话历史，而智能体每一轮都会把整段历史重发一次，
     * 所以单次回填越大，后面的每一轮都越贵（近似平方增长）。整文件读取（原上限 1 万行）正是试点里
     * 单模块烧掉 42 万输入 token 的主因，这里收到只够看清一个函数的量级，逼智能体先用 repo_grep 定位。
     */
    private static final int MAX_FILES = 4;
    /** 一次最多读多少行（含行号，约 6~8k token） */
    private static final int MAX_LINES = 700;

    private final ChannelDevBrowseService browseService;
    private final ChannelDevMirrorService mirrorService;

    public RepoReadTool(ChannelDevRepositoryService repositoryService,
                        ChannelDevBrowseService browseService,
                        ChannelDevMirrorService mirrorService) {
        super("repo_read", "读文件",
                "读当前仓库里一个或几个文件的内容；可用 startLine/endLine 只取某几段行（从 1 开始，含两端）。"
                        + "敏感文件会被打码。一次最多 " + MAX_FILES + " 个文件、合计 " + MAX_LINES + " 行。",
                "{\"type\":\"object\",\"properties\":{"
                        + "\"paths\":{\"type\":\"array\",\"items\":{\"type\":\"string\"},\"description\":\"要读的文件路径列表\"},"
                        + "\"startLine\":{\"type\":\"integer\",\"description\":\"起始行（从 1 开始），可空\"},"
                        + "\"endLine\":{\"type\":\"integer\",\"description\":\"结束行（含），可空\"}"
                        + "},\"required\":[\"paths\"]}",
                repositoryService);
        this.browseService = browseService;
        this.mirrorService = mirrorService;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        DevRepositoryDO repository = requireRepository();
        JSONArray paths = input.getJSONArray("paths");
        if (paths == null || paths.isEmpty()) {
            return error("缺少 paths");
        }
        if (paths.size() > MAX_FILES) {
            return error("一次最多读 " + MAX_FILES + " 个文件，请分批");
        }
        Integer startLine = input.getInt("startLine");
        Integer endLine = input.getInt("endLine");
        String ref = mirrorService.resolveRef(repository);

        List<Map<String, Object>> files = new ArrayList<>();
        int usedLines = 0;
        for (Object raw : paths) {
            String path = String.valueOf(raw);
            Map<String, Object> file = browseService.file(repository.getId(), ref, path, false);
            Object content = file.get("content");
            if (content != null) {
                String sliced = slice(String.valueOf(content), startLine, endLine, MAX_LINES - usedLines);
                usedLines += sliced.split("\n", -1).length;
                file.put("content", sliced);
            }
            files.add(file);
            if (usedLines >= MAX_LINES) {
                break;
            }
        }
        return ok("已读 " + files.size() + " 个文件", files);
    }

    /** 取行区间（1 基、含两端），并按剩余行数截断 */
    private static String slice(String content, Integer startLine, Integer endLine, int remaining) {
        String[] lines = content.split("\n", -1);
        int from = startLine == null || startLine < 1 ? 1 : startLine;
        int to = endLine == null || endLine > lines.length ? lines.length : endLine;
        StringBuilder builder = new StringBuilder();
        int count = 0;
        for (int index = from; index <= to && index <= lines.length; index++) {
            if (count >= remaining) {
                builder.append("…（已到行数上限）");
                break;
            }
            builder.append(index).append(": ").append(lines[index - 1]).append('\n');
            count++;
        }
        return StrUtil.isBlank(builder) ? content : builder.toString();
    }
}
