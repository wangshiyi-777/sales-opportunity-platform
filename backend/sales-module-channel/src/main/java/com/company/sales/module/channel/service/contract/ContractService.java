package com.company.sales.module.channel.service.contract;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.contract.vo.*;
import com.company.sales.module.channel.dal.dataobject.contract.ContractDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 上游与本方合同 Service 接口
 *
 * @author 渠道经营平台
 */
public interface ContractService {

    Long createContract(ContractSaveReqVO reqVO);

    void updateContract(ContractSaveReqVO reqVO);

    void deleteContract(Long id);

    /** 设为/取消按年合同（不改金额，任何状态可设） */
    void updateAnnual(Long id, Boolean annual, java.math.BigDecimal annualAmount, java.time.LocalDate endDate);

    void changeStatus(com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO request);

    /** E-27：合同列表行内「补签日期并转已签」（草稿会先过待签再走已签硬校验） */
    void quickSign(Long id, Integer lockVersion, java.time.LocalDate signedDate);

    void linkParty(ContractPartyLinkReqVO request);

    void unlinkParty(ContractPartyLinkReqVO request);

    void linkRelation(ContractRelationLinkReqVO request);

    /**
     * 获得上游与本方合同
     *
     * @param id 编号
     * @return 上游与本方合同
     */
    ContractDO getContract(Long id);

    /**
     * 获得上游与本方合同分页
     *
     * @param pageReqVO 分页查询
     * @return 上游与本方合同分页
     */
    PageResult<ContractDO> getContractPage(ContractPageReqVO pageReqVO);

}
