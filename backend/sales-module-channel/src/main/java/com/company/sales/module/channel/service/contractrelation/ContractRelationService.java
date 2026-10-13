package com.company.sales.module.channel.service.contractrelation;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.contractrelation.vo.*;
import com.company.sales.module.channel.dal.dataobject.contractrelation.ContractRelationDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 上游合同与本方合同对应关系 Service 接口
 *
 * @author 渠道经营平台
 */
public interface ContractRelationService {

    /**
     * 获得上游合同与本方合同对应关系
     *
     * @param id 编号
     * @return 上游合同与本方合同对应关系
     */
    ContractRelationDO getContractRelation(Long id);

    /**
     * 获得上游合同与本方合同对应关系分页
     *
     * @param pageReqVO 分页查询
     * @return 上游合同与本方合同对应关系分页
     */
    PageResult<ContractRelationDO> getContractRelationPage(ContractRelationPageReqVO pageReqVO);

}
