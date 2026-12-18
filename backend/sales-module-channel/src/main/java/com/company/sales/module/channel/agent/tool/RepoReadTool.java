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
                String rawText = String.valueOf(content);
                String sliced = slice(rawText, startLine, endLine, MAX_LINES - usedLines);
                // R6-03：startLine 超过文件总行数 / startLine > endLine 时，slice 会退化成整份文件，
                // 既不符合参数语义又可能撑爆回填；这里明确拦下，返回空内容而不是整份文件。
                if (sliced == null) {
                    int total = totalLines(rawText);
                    file.put("content", "");
                    file.put("note", "请求的行区间不在文件范围内（文件共 " + total + " 行，或 startLine > endLine），未返回内容");
                } else {
                    file.put("content", sliced);
                    usedLines += sliced.split("\n", -1).length;
                }
            }
            files.add(file);
            if (usedLines >= MAX_LINES) {
                break;
            }
        }
        return ok("已读 " + files.size() + " 个文件", files);
    }

    private static int totalLines(String content) {
        return content.split("\n", -1).length;
    }

    /**
     * 取行区间（1 基、含两端），并按剩余行数截断。
     *
     * @return 行区间不合法（startLine 越界或 startLine &gt; endLine）时返回 {@code null}，
     *         由调用方明确告知而不是回退成整份文件；正常返回切片文本（可能含截断提示）。
     */
    private static String slice(String content, Integer startLine, Integer endLine, int remaining) {
        String[] lines = content.split("\n", -1);
        int from = startLine == null || startLine < 1 ? 1 : startLine;
        // R6-03：起始行已经超过文件总行数 → 不再默认回退到整份文件，返回 null 让调用方按空内容处理
        if (from > lines.length) {
            return null;
        }
        int to = endLine == null || endLine > lines.length ? lines.length : endLine;
        // R6-03：startLine > endLine 属于参数矛盾，同样不返回整份文件
        if (to < from) {
            return null;
        }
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
        return StrUtil.isBlank(builder) ? null : builder.toString();
    }
}
