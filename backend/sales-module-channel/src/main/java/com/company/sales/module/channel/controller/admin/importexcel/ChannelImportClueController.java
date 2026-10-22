package com.company.sales.module.channel.controller.admin.importexcel;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.importexcel.vo.ImportClueAdoptReqVO;
import com.company.sales.module.channel.controller.admin.importexcel.vo.ImportClueRespVO;
import com.company.sales.module.channel.service.importexcel.ChannelImportClueService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 备注待确认线索")
@RestController
@RequestMapping("/channel/import/clue")
@Validated
public class ChannelImportClueController {

    @Resource
    private ChannelImportClueService clueService;

    @GetMapping("/list")
    @Operation(summary = "获得备注待确认线索")
    @Parameter(name = "opportunityId", description = "商机编号")
    @Parameter(name = "status", description = "pending 待确认、adopted 已采纳、ignored 已忽略")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:query')")
    public CommonResult<List<ImportClueRespVO>> list(@RequestParam(value = "opportunityId", required = false) Long opportunityId,
                                                     @RequestParam(value = "status", required = false) String status) {
        return success(clueService.list(opportunityId, status));
    }

    @PostMapping("/adopt")
    @Operation(summary = "采纳备注线索")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<String> adopt(@Valid @RequestBody ImportClueAdoptReqVO request) {
        return success(clueService.adopt(request));
    }

    @PostMapping("/ignore")
    @Operation(summary = "忽略备注线索")
    @Parameter(name = "id", description = "线索编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<Boolean> ignore(@RequestParam("id") Long id) {
        clueService.ignore(id);
        return success(true);
    }

    @PostMapping("/reopen")
    @Operation(summary = "恢复备注线索")
    @Parameter(name = "id", description = "线索编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<Boolean> reopen(@RequestParam("id") Long id) {
        clueService.reopen(id);
        return success(true);
    }

}
