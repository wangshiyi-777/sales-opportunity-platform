package com.company.sales.module.channel.dal.mysql.inbox;

import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.channel.dal.dataobject.inbox.InboxTokenDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 个人随手记入站令牌 Mapper。
 *
 * <p>跨租户按 hash 反查（入站接口尚无租户上下文）时不能用这里，必须走 JdbcTemplate 显式带租户条件，
 * 否则会被租户拦截器拼上一个还未知的 tenant_id。
 */
@Mapper
public interface InboxTokenMapper extends BaseMapperX<InboxTokenDO> {

    default InboxTokenDO selectByUserId(Long userId) {
        return selectOne(new LambdaQueryWrapperX<InboxTokenDO>()
                .eq(InboxTokenDO::getUserId, userId)
                .last("LIMIT 1"));
    }

    default InboxTokenDO selectByTokenHash(String tokenHash) {
        return selectOne(new LambdaQueryWrapperX<InboxTokenDO>()
                .eq(InboxTokenDO::getTokenHash, tokenHash)
                .last("LIMIT 1"));
    }
}
