/** 商机列表列可选项（列显隐设置用；欠款 / 卡了几天 / 风险三列仅在具备欠款权限时出现）。 */
export const buildOpportunityColumns = (hasDebtPermi: boolean) => [
  { key: 'id', label: '编号' },
  { key: 'code', label: '商机编码' },
  { key: 'name', label: '商机名称' },
  { key: 'owner', label: '商机负责人' },
  { key: 'stage', label: '阶段' },
  { key: 'chain', label: '业务链路' },
  ...(hasDebtPermi
    ? [
        { key: 'owed', label: '欠款' },
        { key: 'stuck', label: '卡了几天' },
        { key: 'risk', label: '风险' }
      ]
    : []),
  { key: 'clue', label: '线索' },
  { key: 'primaryChannelParty', label: '主渠道主体' },
  { key: 'customerBudget', label: '客户预算' },
  { key: 'awardedAmount', label: '中标金额' },
  { key: 'currency', label: '币种' },
  { key: 'lastFollowUpTime', label: '最后跟进时间' },
  { key: 'nextFollowUpTime', label: '下次跟进时间' },
  { key: 'nextAction', label: '下一步动作' },
  { key: 'expectedSignDate', label: '预计签约日期' },
  { key: 'createTime', label: '创建时间' }
]
