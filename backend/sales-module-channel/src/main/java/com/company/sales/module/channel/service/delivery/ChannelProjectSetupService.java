package com.company.sales.module.channel.service.delivery;

import com.company.sales.module.channel.controller.admin.project.vo.ProjectSetupReqVO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

@Service
public class ChannelProjectSetupService {

    @Resource private ChannelDeliveryService deliveryService;

    public Long setup(ProjectSetupReqVO request) {
        return deliveryService.setupProject(request);
    }
}
