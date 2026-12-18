package com.company.sales.module.channel.controller.admin.partyrule;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.partyrule.vo.PartyRuleRespVO;
import com.company.sales.module.channel.controller.admin.partyrule.vo.PartyRuleSaveReqVO;
import com.company.sales.module.channel.service.partyrule.ChannelPartyRuleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 合作底线规则")
@RestController
@RequestMapping("/channel/party-rule")
@Validated
public class ChannelPartyRuleController {

    @Resource
    private ChannelPartyRuleService ruleService;

    @GetMapping("/list")
    @Operation(summary = "合作底线规则列表（含全局规则）")
    @PreAuthorize("@ss.hasPermission('channel:party-rule:query')")
    public CommonResult<List<PartyRuleRespVO>> list(@RequestParam(value = "channelPartyId", required = false) Long channelPartyId) {
        return success(ruleService.list(channelPartyId));
    }

    @PostMapping("/create")
    @Operation(summary = "新增合作底线规则")
    @PreAuthorize("@ss.hasPermission('channel:party-rule:create')")
    public CommonResult<Long> create(@Valid @RequestBody PartyRuleSaveReqVO request) {
        return success(ruleService.create(request));
    }

    @PutMapping("/update")
    @Operation(summary = "修改合作底线规则")
    @PreAuthorize("@ss.hasPermission('channel:party-rule:update')")
    public CommonResult<Boolean> update(@Valid @RequestBody PartyRuleSaveReqVO request) {
        ruleService.update(request);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除合作底线规则")
    @PreAuthorize("@ss.hasPermission('channel:party-rule:delete')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        ruleService.delete(id);
        return success(true);
    }
}
