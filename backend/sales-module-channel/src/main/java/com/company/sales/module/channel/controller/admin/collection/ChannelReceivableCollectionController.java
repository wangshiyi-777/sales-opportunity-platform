package com.company.sales.module.channel.controller.admin.collection;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.service.collection.ChannelReceivableCollectionService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/channel/receivable-collection")
public class ChannelReceivableCollectionController {

    @Resource private ChannelReceivableCollectionService collectionService;

    @GetMapping("/list")
    public CommonResult<List<Map<String, Object>>> list(@RequestParam("planId") Long planId) {
        return success(collectionService.list(planId));
    }

    @PostMapping("/create")
    public CommonResult<Long> create(@Valid @RequestBody ChannelReceivableCollectionService.SaveRequest request) {
        return success(collectionService.create(request));
    }

    @GetMapping("/pack")
    public void pack(@RequestParam("opportunityId") Long opportunityId, HttpServletResponse response) throws IOException {
        response.setContentType("application/zip");
        response.setHeader("Content-Disposition", "attachment; filename=receivable-collection-" + opportunityId + ".zip");
        collectionService.writePack(opportunityId, response.getOutputStream());
    }
}
