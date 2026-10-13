# 渠道经营业务模块

首期采用单个 Maven 模块，根包 `com.company.sales.module.channel`，表前缀 `channel_`。
本模块已完成 SQL-first 基础代码生成，并补齐商机、跟进、需求、合同、应收计划、到账和核销的首期业务闭环。

| 业务域 | Java 子包 | 职责 |
| --- | --- | --- |
| 参与方 | party | 个人、组织、联系人及商机中的参与角色 |
| 商机 | opportunity | 阶段、跟进、需求、团队权限、完整时间线 |
| 方案报价 | proposal | 方案与功能清单版本、分层报价、确认留痕 |
| 合同 | contract | 上游合同、本方合同、签署关系与金额调整 |
| 交付变更 | delivery | 项目范围、变更评估确认、验收 |
| 应收回款 | finance | 分期应收、实际到账、到账核销 |
| 待办提醒 | reminder | 风险规则、去重待办、人工确认的外部消息草稿 |
| 业务助手 | assistant | AI 调用、受限工具、人工采纳与执行留痕 |

Java 层按 `controller.admin.<业务域>`、`service.<业务域>`、`dal.dataobject.<业务域>`、
`dal.mysql.<业务域>`、`enums.<业务域>`、`api.<业务域>` 组织；任务处理放 `job`。
前端后续对应 `src/api/channel/<资源>` 与 `src/views/channel/<资源>`。

完整设计见 `../../docs/architecture/业务模块与数据模型.md`。
DDL 见 `../sql/mysql/channel-business.sql`，先导入基础 SQL，再导入该文件。

基础文件通过已有代码生成器生成，模块名为 `channel`，前端类型为 Vue3 Element Plus（20）。
状态迁移、金额规则、租户隔离、幂等、乐观并发和事务均在 Service 层实现；合同、回款、变更和 AI 不按普通 CRUD 放开。
菜单、字典和初始化数据分别由 `backend/sql/mysql/channel-business-menu.sql`、`channel-business-dict.sql`、`channel-business-init.sql` 导入。
