package com.company.sales.module.channel.controller.admin.party;

import org.springframework.web.bind.annotation.*;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.security.access.prepost.PreAuthorize;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Operation;

import jakarta.validation.constraints.*;
import jakarta.validation.*;
import jakarta.servlet.http.*;
import java.util.*;
import java.io.IOException;

import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.framework.common.util.object.BeanUtils;
import static com.company.sales.framework.common.pojo.CommonResult.success;

import com.company.sales.framework.excel.core.util.ExcelUtils;

import com.company.sales.framework.apilog.core.annotation.ApiAccessLog;
import static com.company.sales.framework.apilog.core.enums.OperateTypeEnum.*;

import com.company.sales.module.channel.controller.admin.party.vo.*;
import com.company.sales.module.channel.dal.dataobject.party.PartyDO;
import com.company.sales.module.channel.service.party.PartyService;

@Tag(name = "管理后台 - 参与主体（个人或组织）")
@RestController
@RequestMapping("/channel/party")
@Validated
public class PartyController {

    @Resource
    private PartyService partyService;

    @Resource
    private com.company.sales.module.channel.service.common.ChannelNameService channelNameService;

    @Resource
    private com.company.sales.module.channel.service.party.ChannelPartyOverviewService overviewService;

    @GetMapping("/overview")
    @Operation(summary = "渠道与客户列表（项目数/合同额/已收/还欠/承诺兑现率/最近联系/主要联系人）")
    @Parameter(name = "type", description = "channel 渠道、customer 客户、collection 回款通道、all 全部")
    @PreAuthorize("@ss.hasPermission('channel:party:query')")
    public CommonResult<List<PartyOverviewRespVO>> overview(
            @RequestParam(value = "type", required = false) String type) {
        return success(overviewService.overview(type));
    }

    @GetMapping("/opportunities")
    @Operation(summary = "主体参与的商机（阶段/合同额/还欠）")
    @Parameter(name = "partyId", description = "主体编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:party:query')")
    public CommonResult<List<PartyOpportunityRespVO>> opportunities(@RequestParam("partyId") Long partyId) {
        return success(overviewService.opportunities(partyId));
    }

    @GetMapping("/alias/list")
    @Operation(summary = "主体的 Excel 别名")
    @Parameter(name = "partyId", description = "主体编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:party:query')")
    public CommonResult<List<PartyAliasRespVO>> aliasList(@RequestParam("partyId") Long partyId) {
        return success(overviewService.aliases(partyId));
    }

    @DeleteMapping("/alias/delete")
    @Operation(summary = "删除 Excel 别名（下次导入该写法会重新询问）")
    @Parameter(name = "id", description = "别名编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:party:update')")
    public CommonResult<Boolean> aliasDelete(@RequestParam("id") Long id) {
        overviewService.deleteAlias(id);
        return success(true);
    }

    @PostMapping("/create")
    @Operation(summary = "创建参与主体（个人或组织）")
    @PreAuthorize("@ss.hasPermission('channel:party:create')")
    public CommonResult<Long> createParty(@Valid @RequestBody PartySaveReqVO createReqVO) {
        createReqVO.setId(null);
        return success(partyService.createParty(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新参与主体（个人或组织）")
    @PreAuthorize("@ss.hasPermission('channel:party:update')")
    public CommonResult<Boolean> updateParty(@Valid @RequestBody PartySaveReqVO updateReqVO) {
        if (updateReqVO.getId() == null) {
            throw com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.UPDATE_ID_REQUIRED);
        }
        partyService.updateParty(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除参与主体（个人或组织）")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:party:delete')")
    public CommonResult<Boolean> deleteParty(@RequestParam("id") Long id) {
        partyService.deleteParty(id);
        return success(true);
    }


    @GetMapping("/get")
    @Operation(summary = "获得参与主体（个人或组织）")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:party:query')")
    public CommonResult<PartyRespVO> getParty(@RequestParam("id") Long id) {
        PartyDO party = partyService.getParty(id);
        PartyRespVO response = BeanUtils.toBean(party, PartyRespVO.class);
        // F-01：渠道类主体按本单关系脱敏（impl 持 party:query 也不能绕过渠道名保护）
        if (response != null) {
            response.setName(channelNameService.maskedPartyNames(List.of(id)).getOrDefault(id, response.getName()));
        }
        return success(response);
    }

    @GetMapping("/page")
    @Operation(summary = "获得参与主体（个人或组织）分页")
    @PreAuthorize("@ss.hasPermission('channel:party:query')")
    public CommonResult<PageResult<PartyRespVO>> getPartyPage(@Valid PartyPageReqVO pageReqVO) {
        PageResult<PartyDO> pageResult = partyService.getPartyPage(pageReqVO);
        PageResult<PartyRespVO> result = BeanUtils.toBean(pageResult, PartyRespVO.class);
        maskPartyNames(result.getList());
        return success(result);
    }

    /** 渠道类主体按本单关系脱敏；分页/导出共用 */
    private void maskPartyNames(List<PartyRespVO> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        Map<Long, String> masked = channelNameService.maskedPartyNames(
                rows.stream().map(PartyRespVO::getId).toList());
        rows.forEach(row -> {
            String name = masked.get(row.getId());
            if (name != null) {
                row.setName(name);
            }
        });
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出参与主体（个人或组织） Excel")
    @PreAuthorize("@ss.hasPermission('channel:party:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportPartyExcel(@Valid PartyPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(com.company.sales.module.channel.util.ChannelExportLimiter.cap());
        List<PartyDO> list = partyService.getPartyPage(pageReqVO).getList();
        com.company.sales.module.channel.util.ChannelExportLimiter.assertWithinLimit(list, "渠道 / 主体形态 / 状态");
        List<PartyRespVO> rows = BeanUtils.toBean(list, PartyRespVO.class);
        // F-01：导出同样脱敏渠道类主体名
        maskPartyNames(rows);
        ExcelUtils.write(response, "参与主体（个人或组织）.xls", "数据", PartyRespVO.class, rows);
    }

}
