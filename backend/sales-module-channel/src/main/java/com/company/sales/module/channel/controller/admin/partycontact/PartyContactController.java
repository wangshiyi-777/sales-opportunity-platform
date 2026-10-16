package com.company.sales.module.channel.controller.admin.partycontact;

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

import com.company.sales.module.channel.controller.admin.partycontact.vo.*;
import com.company.sales.module.channel.dal.dataobject.partycontact.PartyContactDO;
import com.company.sales.module.channel.service.partycontact.PartyContactService;
import com.company.sales.module.channel.service.debt.ChannelDebtCollectionService;

@Tag(name = "管理后台 - 主体联系人")
@RestController
@RequestMapping("/channel/party-contact")
@Validated
public class PartyContactController {

    @Resource
    private PartyContactService partyContactService;

    @Resource
    private ChannelDebtCollectionService collectionService;

    @GetMapping("/profile")
    @Operation(summary = "对接人档案：联系人与价格凭证、还款承诺、催款记录的关联")
    @Parameter(name = "id", description = "联系人编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:party-contact:query')")
    public CommonResult<PartyContactProfileRespVO> getPartyContactProfile(@RequestParam("id") Long id) {
        return success(collectionService.contactProfile(id));
    }

    @PostMapping("/create")
    @Operation(summary = "创建主体联系人")
    @PreAuthorize("@ss.hasPermission('channel:party-contact:create')")
    public CommonResult<Long> createPartyContact(@Valid @RequestBody PartyContactSaveReqVO createReqVO) {
        createReqVO.setId(null);
        return success(partyContactService.createPartyContact(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新主体联系人")
    @PreAuthorize("@ss.hasPermission('channel:party-contact:update')")
    public CommonResult<Boolean> updatePartyContact(@Valid @RequestBody PartyContactSaveReqVO updateReqVO) {
        if (updateReqVO.getId() == null) {
            throw com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.UPDATE_ID_REQUIRED);
        }
        partyContactService.updatePartyContact(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除主体联系人")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:party-contact:delete')")
    public CommonResult<Boolean> deletePartyContact(@RequestParam("id") Long id) {
        partyContactService.deletePartyContact(id);
        return success(true);
    }


    @GetMapping("/get")
    @Operation(summary = "获得主体联系人")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:party-contact:query')")
    public CommonResult<PartyContactRespVO> getPartyContact(@RequestParam("id") Long id) {
        PartyContactDO partyContact = partyContactService.getPartyContact(id);
        return success(BeanUtils.toBean(partyContact, PartyContactRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得主体联系人分页")
    @PreAuthorize("@ss.hasPermission('channel:party-contact:query')")
    public CommonResult<PageResult<PartyContactRespVO>> getPartyContactPage(@Valid PartyContactPageReqVO pageReqVO) {
        PageResult<PartyContactDO> pageResult = partyContactService.getPartyContactPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, PartyContactRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出主体联系人 Excel")
    @PreAuthorize("@ss.hasPermission('channel:party-contact:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportPartyContactExcel(@Valid PartyContactPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<PartyContactDO> list = partyContactService.getPartyContactPage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "主体联系人.xls", "数据", PartyContactRespVO.class,
                        BeanUtils.toBean(list, PartyContactRespVO.class));
    }

}
