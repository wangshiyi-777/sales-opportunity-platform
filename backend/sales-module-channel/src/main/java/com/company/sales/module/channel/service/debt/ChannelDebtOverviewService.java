package com.company.sales.module.channel.service.debt;

import com.company.sales.module.channel.controller.admin.debt.vo.DebtOverviewRespVO;
import com.company.sales.module.channel.service.partyhealth.ChannelPartyHealthService;
import com.company.sales.module.channel.service.partyprofile.ChannelPartyProfileService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 电信欠款页一次取齐：原来切换一次渠道要发 14 个请求，服务端把全部项目的欠款明细重算七八遍；
 * 现在一个请求、明细只算一次（{@link ChannelDebtService#withProjectCache}），各块数字天然一致。
 */
@Slf4j
@Service
public class ChannelDebtOverviewService {

    @Resource
    private ChannelDebtService debtService;
    @Resource
    private ChannelDebtCollectionService collectionService;
    @Resource
    private ChannelDebtForecastService forecastService;
    @Resource
    private ChannelPartyProfileService profileService;
    @Resource
    private ChannelPartyHealthService healthService;

    /**
     * @param channelPartyId 空为全部渠道；0 为「未指定渠道」
     */
    public DebtOverviewRespVO get(Long channelPartyId) {
        return debtService.withProjectCache(() -> {
            DebtOverviewRespVO vo = new DebtOverviewRespVO();
            vo.setTotal(debtService.summary());
            vo.setSummary(channelPartyId == null ? vo.getTotal() : debtService.summary(channelPartyId));
            vo.setChannels(debtService.byChannel());
            vo.setProjects(channelPartyId == null ? debtService.projects() : debtService.projects(channelPartyId));
            vo.setRepayments(debtService.repayments());
            vo.setCollectionChannels(debtService.collectionChannels());
            vo.setFees(debtService.fees(null, null));
            vo.setStuckDeals(collectionService.stuckDeals(channelPartyId));
            vo.setAging(collectionService.aging(channelPartyId));
            vo.setCollectionLogs(collectionService.logs(channelPartyId, null, 50));
            vo.setWriteoffs(collectionService.writeoffs());
            vo.setForecast(forecastService.forecast(3, channelPartyId));
            if (channelPartyId != null && channelPartyId != 0L) {
                vo.setProfile(profileService.get(channelPartyId));
                try {
                    vo.setHealth(healthService.get(channelPartyId));
                } catch (RuntimeException ex) {
                    // 健康度只是画像行的附加信息，算不出来不影响整页
                    log.warn("[get][渠道({}) 健康度计算失败]", channelPartyId, ex);
                }
            }
            return vo;
        });
    }
}
