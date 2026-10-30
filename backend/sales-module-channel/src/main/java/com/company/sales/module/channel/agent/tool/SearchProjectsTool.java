package com.company.sales.module.channel.agent.tool;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.service.dev.ChannelDevRepositoryService;
import com.company.sales.module.channel.service.mobile.ChannelMobileQueryService;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 按名称 / 客户 / 渠道找商机和项目。
 *
 * <p>匹配推荐、对照合同范围这类任务先用它把「候选商机/项目」找出来，再去核代码。
 */
@Component
public class SearchProjectsTool extends AbstractChannelTool {

    private final ChannelMobileQueryService queryService;
    private final ChannelDevRepositoryService repositoryService;

    public SearchProjectsTool(ChannelMobileQueryService queryService,
                              ChannelDevRepositoryService repositoryService) {
        super("search_projects", "找商机与项目",
                "按名称/客户/渠道关键字找商机和内部项目，返回编号、名称、阶段。"
                        + "需要把某段代码对到某个商机/项目时用它。",
                "{\"type\":\"object\",\"properties\":{"
                        + "\"keyword\":{\"type\":\"string\",\"description\":\"名称/客户/渠道关键字，可空\"},"
                        + "\"limit\":{\"type\":\"integer\",\"description\":\"返回条数，默认 10，最多 30\"}"
                        + "}}",
                true);
        this.queryService = queryService;
        this.repositoryService = repositoryService;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        String keyword = input.getStr("keyword");
        Integer limit = input.getInt("limit");
        int max = limit == null ? 10 : Math.min(limit, 30);

        List<Map<String, Object>> opportunities =
                queryService.opportunities(keyword, false, max);

        List<Map<String, Object>> projects = new ArrayList<>();
        for (Map<String, Object> project : repositoryService.internalProjects()) {
            if (projects.size() >= max) {
                break;
            }
            if (StrUtil.isBlank(keyword) || matches(project, keyword)) {
                Map<String, Object> row = new LinkedHashMap<>(project);
                row.put("kind", "project");
                projects.add(row);
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("opportunities", opportunities);
        result.put("projects", projects);
        return ok("找到 " + opportunities.size() + " 个商机、" + projects.size() + " 个项目", result);
    }

    private static boolean matches(Map<String, Object> row, String keyword) {
        for (Object value : row.values()) {
            if (value != null && String.valueOf(value).contains(keyword)) {
                return true;
            }
        }
        return false;
    }
}
