package com.company.sales.module.channel.service.tax;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.controller.admin.tax.vo.TaxConfigRespVO;
import com.company.sales.module.channel.controller.admin.tax.vo.TaxConfigSaveReqVO;
import com.company.sales.module.channel.controller.admin.tax.vo.TaxConvertRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;

/**
 * 含税/不含税口径：全局税率配置（channel_config，键 tax.rate，默认 6%）与换算。
 *
 * <p>税率以百分数存储与展示（6 表示 6%）。换算只读、不落库，便于对比两种口径。
 */
@Service
public class ChannelTaxService {

    /** 配置键 */
    public static final String KEY_TAX_RATE = "tax.rate";
    /** 默认税率：6% */
    public static final BigDecimal DEFAULT_TAX_RATE = new BigDecimal("6");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public TaxConfigRespVO getConfig() {
        businessGuard.requirePermission("channel:tax:query");
        Long tenant = ChannelTenantContext.tenantId();
        List<String> values = jdbcTemplate.queryForList("SELECT config_value FROM channel_config WHERE tenant_id=? AND config_key=? AND deleted=0",
                String.class, tenant, KEY_TAX_RATE);
        TaxConfigRespVO vo = new TaxConfigRespVO();
        vo.setTaxRate(values.isEmpty() ? DEFAULT_TAX_RATE : parse(values.get(0)));
        vo.setRemark("增值税率（百分数），默认 6%");
        return vo;
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateConfig(TaxConfigSaveReqVO request) {
        businessGuard.requirePermission("channel:tax:update");
        Long tenant = ChannelTenantContext.tenantId();
        String actor = businessGuard.actor().toString();
        String value = request.getTaxRate().stripTrailingZeros().toPlainString();
        String remark = StrUtil.maxLength(StrUtil.trimToNull(request.getRemark()), 490);
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_config WHERE tenant_id=? AND config_key=?",
                Integer.class, tenant, KEY_TAX_RATE);
        if (count == null || count == 0) {
            jdbcTemplate.update("INSERT INTO channel_config(config_key, config_value, remark, creator, updater, tenant_id) VALUES(?,?,?,?,?,?)",
                    KEY_TAX_RATE, value, remark, actor, actor, tenant);
        } else {
            jdbcTemplate.update("UPDATE channel_config SET config_value=?, remark=?, updater=? WHERE tenant_id=? AND config_key=? AND deleted=0",
                    value, remark, actor, tenant, KEY_TAX_RATE);
        }
    }

    /**
     * 含税/不含税换算。
     *
     * @param amount 输入金额
     * @param mode   incl 输入为含税价、excl 输入为不含税价
     */
    public TaxConvertRespVO convert(BigDecimal amount, String mode) {
        businessGuard.requirePermission("channel:tax:query");
        if (amount == null || amount.signum() < 0) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "金额应为大于等于 0 的数字");
        }
        if (!"incl".equals(mode) && !"excl".equals(mode)) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "mode 只能是 incl（含税）或 excl（不含税）");
        }
        BigDecimal rate = getConfig().getTaxRate().divide(HUNDRED, 8, RoundingMode.HALF_UP);
        BigDecimal exclusive;
        BigDecimal inclusive;
        if ("incl".equals(mode)) {
            inclusive = amount;
            exclusive = amount.divide(BigDecimal.ONE.add(rate), 2, RoundingMode.HALF_UP);
        } else {
            exclusive = amount;
            inclusive = amount.multiply(BigDecimal.ONE.add(rate)).setScale(2, RoundingMode.HALF_UP);
        }
        TaxConvertRespVO vo = new TaxConvertRespVO();
        vo.setMode(mode);
        vo.setTaxRate(getConfig().getTaxRate());
        vo.setAmount(amount);
        vo.setExclusiveAmount(exclusive);
        vo.setInclusiveAmount(inclusive);
        vo.setTaxAmount(inclusive.subtract(exclusive));
        return vo;
    }

    private static BigDecimal parse(String value) {
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException error) {
            return DEFAULT_TAX_RATE;
        }
    }
}
