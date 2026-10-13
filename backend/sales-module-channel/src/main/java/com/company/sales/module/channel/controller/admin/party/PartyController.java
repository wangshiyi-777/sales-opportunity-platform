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
        return success(BeanUtils.toBean(party, PartyRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得参与主体（个人或组织）分页")
    @PreAuthorize("@ss.hasPermission('channel:party:query')")
    public CommonResult<PageResult<PartyRespVO>> getPartyPage(@Valid PartyPageReqVO pageReqVO) {
        PageResult<PartyDO> pageResult = partyService.getPartyPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, PartyRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出参与主体（个人或组织） Excel")
    @PreAuthorize("@ss.hasPermission('channel:party:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportPartyExcel(@Valid PartyPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<PartyDO> list = partyService.getPartyPage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "参与主体（个人或组织）.xls", "数据", PartyRespVO.class,
                        BeanUtils.toBean(list, PartyRespVO.class));
    }

}
