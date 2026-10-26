package com.company.sales.module.channel.controller.admin.dev;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.module.channel.controller.admin.dev.vo.DevRepositoryPageReqVO;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.service.dev.ChannelDevRepositoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 代码仓库")
@RestController
@RequestMapping("/channel/dev-repository")
@Validated
public class ChannelDevRepositoryController {

    @Resource
    private ChannelDevRepositoryService repositoryService;

    @GetMapping("/page")
    @Operation(summary = "代码仓库分页")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<PageResult<DevRepositoryDO>> page(@Validated DevRepositoryPageReqVO request) {
        return success(repositoryService.page(request));
    }

    @GetMapping("/counts")
    @Operation(summary = "各匹配状态的仓库数量")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<Map<String, Long>> counts() {
        return success(repositoryService.counts());
    }

    @PostMapping("/sync")
    @Operation(summary = "同步全部仓库（首次全量，之后可增量）")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<ChannelDevRepositoryService.SyncResult> sync() {
        return success(repositoryService.syncCatalog());
    }

}
