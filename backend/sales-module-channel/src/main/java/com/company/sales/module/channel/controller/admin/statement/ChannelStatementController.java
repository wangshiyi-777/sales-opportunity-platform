package com.company.sales.module.channel.controller.admin.statement;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.statement.vo.StatementCreateReqVO;
import com.company.sales.module.channel.controller.admin.statement.vo.StatementRespVO;
import com.company.sales.module.channel.controller.admin.statement.vo.StatementStatusReqVO;
import com.company.sales.module.channel.service.statement.ChannelStatementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 渠道对账单")
@RestController
@RequestMapping("/channel/debt/statement")
@Validated
public class ChannelStatementController {

    @Resource
    private ChannelStatementService statementService;

    @PostMapping("/preview")
    @Operation(summary = "预览对账单（不保存）")
    @PreAuthorize("@ss.hasPermission('channel:debt:query') && @ss.hasPermission('channel:finance:secret')")
    public CommonResult<Map<String, Object>> preview(@Valid @RequestBody StatementCreateReqVO request) {
        return success(statementService.preview(request));
    }

    @PostMapping("/create")
    @Operation(summary = "生成对账单（冻结快照）")
    @PreAuthorize("@ss.hasPermission('channel:debt:create') && @ss.hasPermission('channel:finance:secret')")
    public CommonResult<Long> create(@Valid @RequestBody StatementCreateReqVO request) {
        return success(statementService.create(request));
    }

    @GetMapping("/list")
    @Operation(summary = "对账记录")
    @PreAuthorize("@ss.hasPermission('channel:debt:query') && @ss.hasPermission('channel:finance:secret')")
    public CommonResult<List<StatementRespVO>> list(@RequestParam(value = "channelPartyId", required = false) Long channelPartyId) {
        return success(statementService.list(channelPartyId));
    }

    @GetMapping("/get")
    @Operation(summary = "对账单详情（含快照）")
    @PreAuthorize("@ss.hasPermission('channel:debt:query') && @ss.hasPermission('channel:finance:secret')")
    public CommonResult<StatementRespVO> get(@RequestParam("id") Long id) {
        return success(statementService.get(id));
    }

    @PutMapping("/status")
    @Operation(summary = "对账单状态：发出、对方确认、有异议、作废")
    @PreAuthorize("@ss.hasPermission('channel:debt:create') && @ss.hasPermission('channel:finance:secret')")
    public CommonResult<Boolean> status(@Valid @RequestBody StatementStatusReqVO request) {
        statementService.changeStatus(request);
        return success(true);
    }
}
