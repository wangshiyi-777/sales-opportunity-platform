package com.company.sales.module.channel.controller.admin.quoteversion;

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

import com.company.sales.module.channel.controller.admin.quoteversion.vo.*;
import com.company.sales.module.channel.dal.dataobject.quoteversion.QuoteVersionDO;
import com.company.sales.module.channel.service.quoteversion.QuoteVersionService;

@Tag(name = "管理后台 - 分层报价版本")
@RestController
@RequestMapping("/channel/quote-version")
@Validated
public class QuoteVersionController {

    @Resource
    private com.company.sales.module.channel.service.permission.ChannelPriceMasker priceMasker;

    @Resource
    private QuoteVersionService quoteVersionService;

    @Resource
    private com.company.sales.module.channel.service.proposal.ChannelProposalService proposalService;

    @PostMapping("/save-draft")
    @PreAuthorize("@ss.hasAnyPermissions('channel:quote-version:create', 'channel:quote-version:update')")
    public CommonResult<Long> saveDraft(@Valid @RequestBody QuoteDraftReqVO request) {
        return success(proposalService.saveQuoteDraft(request));
    }

    @PostMapping("/change-status")
    @PreAuthorize("@ss.hasPermission('channel:quote-version:change-status')")
    public CommonResult<Boolean> changeStatus(@Valid @RequestBody com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO request) {
        proposalService.changeQuoteStatus(request);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得分层报价版本")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:quote-version:query')")
    public CommonResult<QuoteVersionRespVO> getQuoteVersion(@RequestParam("id") Long id) {
        QuoteVersionDO quoteVersion = quoteVersionService.getQuoteVersion(id);
        return success(priceMasker.mask(BeanUtils.toBean(quoteVersion, QuoteVersionRespVO.class)));
    }

    @GetMapping("/page")
    @Operation(summary = "获得分层报价版本分页")
    @PreAuthorize("@ss.hasPermission('channel:quote-version:query')")
    public CommonResult<PageResult<QuoteVersionRespVO>> getQuoteVersionPage(@Valid QuoteVersionPageReqVO pageReqVO) {
        PageResult<QuoteVersionDO> pageResult = quoteVersionService.getQuoteVersionPage(pageReqVO);
        PageResult<QuoteVersionRespVO> result = BeanUtils.toBean(pageResult, QuoteVersionRespVO.class);
        result.getList().forEach(priceMasker::mask);
        return success(result);
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出分层报价版本 Excel")
    @PreAuthorize("@ss.hasPermission('channel:quote-version:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportQuoteVersionExcel(@Valid QuoteVersionPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<QuoteVersionDO> list = quoteVersionService.getQuoteVersionPage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "分层报价版本.xls", "数据", QuoteVersionRespVO.class,
                        BeanUtils.toBean(list, QuoteVersionRespVO.class).stream().map(priceMasker::mask).toList());
    }

}
