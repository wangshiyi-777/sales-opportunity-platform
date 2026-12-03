<template>
  <el-drawer
    v-model="visible"
    :with-header="false"
    :size="drawerSize"
    append-to-body
    @closed="onClosed"
  >
    <div v-if="repository" class="dev-detail dev-page">
      <!-- 头部：固定 -->
      <div class="dev-detail__header">
        <div class="dev-detail__title-row">
          <span class="dev-detail__name">{{ repository.name }}</span>
          <el-tag v-if="repository.role" size="small">{{ repository.role }}</el-tag>
          <el-tag size="small" :type="matchStatusTag(repository.matchStatus)">{{ matchStatusLabel(repository.matchStatus) }}</el-tag>
          <span class="dev-detail__spacer"></span>
          <el-button-group v-if="navList && navList.length">
            <el-button size="small" :disabled="!hasPrev" @click="goPrev">‹ 上一个</el-button>
            <span class="dev-detail__nav-idx">{{ navIndex + 1 }}/{{ navList.length }}</span>
            <el-button size="small" :disabled="!hasNext" @click="goNext">下一个 ›</el-button>
          </el-button-group>
          <el-button link @click="visible = false">关闭</el-button>
        </div>
        <div class="dev-detail__sub">
          {{ repository.pathWithNamespace }} · 默认分支 {{ repository.defaultBranch || '—' }} · 最近活动
          {{ relativeTime(repository.lastActivityAt) }}
          <el-link v-if="repository.webUrl" type="primary" :href="repository.webUrl" target="_blank" class="ml-5px"
            >在 Codeup 打开 ↗</el-link
          >
          <span class="ml-8px">
            本地副本：<el-tag size="small" :type="mirrorStatusTag(repository.mirrorStatus)">{{
              mirrorStatusLabel(repository.mirrorStatus)
            }}</el-tag>
            <span v-if="repository.mirrorStatus === 'ready'" class="dev-detail__muted">
              · {{ formatBytes(repository.mirrorSize) }} · {{ relativeTime(repository.mirrorSyncedAt) }}更新</span
            >
            <span v-else-if="repository.mirrorError" class="dev-detail__muted"> · {{ repository.mirrorError }}</span>
            <el-button
              v-if="canSetting"
              link
              type="primary"
              @click="reclone"
              >重新克隆</el-button
            >
          </span>
        </div>
        <!-- 归属 -->
        <div class="dev-detail__own">
          <template v-if="repository.projectName">
            <b>归属：</b>{{ repository.projectName }}
            <el-button v-if="canWrite" link type="primary" @click="tab = 'suggest'">更换</el-button>
            <el-button v-if="canWrite" link type="danger" @click="detach">解除</el-button>
          </template>
          <template v-else-if="topSuggestion">
            <b>归属：</b>未挂项目 · AI 推荐 <b>{{ topSuggestion.candidateName }}</b>
            <span v-if="topSuggestion.aiConfidence" class="dev-detail__muted"
              >（{{ (Number(topSuggestion.aiConfidence) * 100).toFixed(0) }}%）</span
            >
            <el-button v-if="canWrite" link type="primary" @click="confirmSuggestion(topSuggestion)">确认</el-button>
            <el-button link type="primary" @click="tab = 'suggest'">看全部推荐</el-button>
          </template>
          <template v-else>
            <b>归属：</b>未挂项目
            <el-button link type="primary" @click="tab = 'suggest'">去挂项目</el-button>
          </template>
          <span class="dev-detail__spacer"></span>
          <el-dropdown v-if="canWrite" @command="onMore">
            <el-button size="small">更多 ▾</el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="analyze">重新分析</el-dropdown-item>
                <el-dropdown-item command="suggest">重新推荐</el-dropdown-item>
                <el-dropdown-item command="shelved">搁置</el-dropdown-item>
                <el-dropdown-item command="ignored">忽略</el-dropdown-item>
                <el-dropdown-item command="internal">设为内部项目</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </div>

      <el-tabs v-model="tab" class="dev-detail__tabs">
        <!-- 概览 -->
        <el-tab-pane label="概览" name="overview">
          <div class="dev-detail__cols">
            <div class="dev-detail__main">
              <div class="dev-detail__status">
                <template v-if="repository.analysisStatus === 'queued'">排队中，稍后自动分析</template>
                <template v-else-if="repository.analysisStatus === 'running'">
                  正在读代码<template v-if="analysisProgress"> · 已读 {{ analysisProgress }}</template>
                  <template v-else> ◌</template>
                </template>
                <template v-else-if="repository.analysisStatus === 'failed'">
                  <span class="dev-detail__bad">分析失败</span>
                  <template v-if="trace?.failedAt"> · 卡在「{{ trace.failedAt }}」</template>
                  ：{{ analysis?.error || trace?.error || '未知原因' }}
                  <el-button v-if="canWrite" size="small" @click="onMore('analyze')">重试</el-button>
                </template>
                <template v-else-if="analysis">
                  分析于 {{ relativeTime(analysis.createTime) }}
                  <span v-if="activity?.headSha" class="dev-detail__muted"> · 基于提交 {{ String(activity.headSha).slice(0, 7) }}</span>
                  <el-tag v-if="activity?.commitsSince" size="small" type="warning" class="ml-5px"
                    >之后又有 {{ activity.commitsSince }} 次提交，结果可能过时</el-tag
                  >
                  <el-button v-if="canWrite" size="small" link type="primary" @click="onMore('analyze')">重新分析</el-button>
                </template>
                <template v-else>
                  还没分析
                  <el-button v-if="canWrite" size="small" @click="onMore('analyze')">立即分析</el-button>
                </template>
              </div>
              <div v-if="report.oneLine" class="dev-detail__oneline">{{ report.oneLine }}</div>
              <div class="dev-detail__tags">
                <el-tag v-if="report.projectType" size="small">类型：{{ report.projectType }}</el-tag>
                <el-tag v-if="report.businessDomain" size="small">领域：{{ report.businessDomain }}</el-tag>
                <el-tag v-if="report.maturity" size="small">成熟度：{{ report.maturity }}</el-tag>
                <el-tooltip v-if="report.confidence != null" :content="`${(report.confidence * 100).toFixed(0)}%`">
                  <el-tag size="small">把握度：{{ confidenceLabel(report.confidence) }}</el-tag>
                </el-tooltip>
              </div>
              <div v-if="report.features?.length" class="dev-detail__block">
                <div class="dev-detail__block-title">功能清单</div>
                <div v-for="(feature, index) in report.features" :key="index" class="dev-detail__feature">
                  <b v-if="featureModule(feature)">{{ featureModule(feature) }}：</b>{{ featureItems(feature) }}
                  <el-link
                    v-for="file in featureFiles(feature)"
                    :key="file"
                    type="primary"
                    class="ml-5px"
                    @click="openFile(file)"
                    >{{ file }}</el-link
                  >
                </div>
              </div>
              <div v-if="techStack.length" class="dev-detail__block">
                <div class="dev-detail__block-title">技术栈</div>
                <el-tag v-for="tech in techStack" :key="tech" size="small" class="mr-5px mb-5px">{{ tech }}</el-tag>
              </div>
              <div v-if="customerHints.length" class="dev-detail__block">
                <div class="dev-detail__block-title">客户线索</div>
                <span>{{ customerHints.join('、') }}</span>
              </div>
              <div v-if="report.uncertain?.length" class="dev-detail__block dev-detail__muted">
                <div class="dev-detail__block-title">不确定的地方</div>
                <div v-for="(item, index) in report.uncertain" :key="index">{{ item }}</div>
              </div>

              <!-- 硬事实：侦察结果（纯程序扫出来的） -->
              <div class="dev-card">
                <div class="dev-card__head">
                  <span class="dev-card__title">硬事实（侦察）</span>
                  <span class="dev-subtitle">程序扫出来的，不经过模型</span>
                  <span class="dev-detail__spacer"></span>
                  <el-button v-if="canWrite" link type="primary" :loading="scanning" @click="runScan">重新侦察</el-button>
                </div>
                <template v-if="scan">
                  <div class="dev-subtitle">
                    {{ scan.fileCount }} 个文件 · {{ scan.apiCount }} 个接口 · {{ scan.permissionCount }} 个权限点 ·
                    {{ scan.testFiles }} 个测试文件 · {{ scan.todoCount }} 处 TODO
                  </div>
                  <div class="dev-scan__grid">
                    <div>
                      <div class="dev-scan__title">模块</div>
                      <div v-for="item in scan.modules ?? []" :key="item.name" class="dev-subtitle">
                        {{ item.name }} · {{ item.files }} 个文件
                      </div>
                    </div>
                    <div>
                      <div class="dev-scan__title">外部依赖</div>
                      <div v-for="item in (scan.externalDomains ?? []).slice(0, 8)" :key="item" class="dev-subtitle">{{ item }}</div>
                      <div v-if="!(scan.externalDomains ?? []).length" class="dev-subtitle">—</div>
                    </div>
                  </div>
                  <el-collapse class="mt-8px">
                    <el-collapse-item :title="`接口清单（${scan.apiCount}）`">
                      <el-table :data="scan.apis ?? []" size="small" max-height="240">
                        <el-table-column label="方法" width="70" prop="method" />
                        <el-table-column label="路径" min-width="200" prop="path" show-overflow-tooltip />
                        <el-table-column label="权限" min-width="160" prop="permission" show-overflow-tooltip />
                        <el-table-column label="依据" min-width="200" prop="evidence" show-overflow-tooltip />
                      </el-table>
                    </el-collapse-item>
                    <el-collapse-item :title="`数据模型（${(scan.entities ?? []).length}）`">
                      <div v-for="item in scan.entities ?? []" :key="item.file" class="dev-subtitle">
                        <b>{{ item.file }}</b>：{{ (item.fields ?? []).join('、') }}
                      </div>
                    </el-collapse-item>
                    <el-collapse-item :title="`前端调了、后端没找到的接口（${(scan.frontendOnlyApis ?? []).length}）`">
                      <div v-for="item in scan.frontendOnlyApis ?? []" :key="item" class="dev-subtitle">{{ item }}</div>
                      <div v-if="!(scan.frontendOnlyApis ?? []).length" class="dev-subtitle">—</div>
                    </el-collapse-item>
                  </el-collapse>
                </template>
                <el-empty v-else description="还没有侦察结果 · 需要有本地副本，点「重新侦察」" :image-size="60" />
              </div>

              <!-- AI 是怎么分析的：四步（侦察 / 模块分析 / 汇总 / 校验） -->
              <div class="dev-card">
                <div class="dev-card__head">
                  <span class="dev-card__title">AI 是怎么分析的</span>
                  <span class="dev-subtitle">每一步读了什么、丢了什么，都在这里</span>
                  <span class="dev-detail__spacer"></span>
                  <el-button
                    v-if="canViewCode && analysis?.aiRunId"
                    link
                    type="primary"
                    @click="showAiInput"
                    >查看发给模型的完整内容（已打码）</el-button
                  >
                </div>

                <!-- 步骤 1 侦察 -->
                <div class="dev-step">
                  <div class="dev-step__no">1</div>
                  <div class="dev-step__full">
                    <div class="dev-step__title">侦察（纯程序，不花 token）</div>
                    <div v-if="scan" class="dev-subtitle">
                      {{ scan.fileCount }} 个文件 · {{ scan.apiCount }} 个接口 · {{ scan.permissionCount }} 个权限点 ·
                      {{ scan.testFiles }} 个测试文件 · {{ scan.todoCount }} 处 TODO · {{ (scan.modules ?? []).length }} 个模块
                    </div>
                    <div v-else class="dev-subtitle">还没侦察（需要有本地副本）</div>
                  </div>
                </div>

                <!-- 步骤 2 模块分析 -->
                <div class="dev-step">
                  <div class="dev-step__no">2</div>
                  <div class="dev-step__full">
                    <div class="dev-step__title">按模块读业务代码</div>
                    <template v-if="(deepReport.modules ?? []).length">
                      <div class="dev-subtitle">
                        共 {{ (deepReport.modules ?? []).length }} 个模块
                        <template v-if="trace?.input?.redacted"> · 打码 {{ trace.input.redacted }} 处</template>
                      </div>
                      <el-table :data="deepReport.modules" size="small" max-height="220" class="mt-5px">
                        <el-table-column label="模块" min-width="140" prop="module_name" />
                        <el-table-column label="涉及文件" width="90" align="right" prop="file_count" />
                        <el-table-column label="送了多少" width="100" align="right">
                          <template #default="{ row }">{{ row.input_chars }} 字</template>
                        </el-table-column>
                        <el-table-column label="用量" width="90" align="right">
                          <template #default="{ row }">{{ row.input_tokens }}</template>
                        </el-table-column>
                        <el-table-column label="状态" width="100">
                          <template #default="{ row }">
                            <span :class="row.status === 'completed' ? 'dev-dot dev-dot--success' : 'dev-dot dev-dot--danger'">
                              {{ row.status === 'completed' ? '已分析' : '失败' }}
                            </span>
                          </template>
                        </el-table-column>
                      </el-table>
                    </template>
                    <div v-else class="dev-subtitle">还没做深度分析 · 点「业务」页签里的「深度分析」</div>
                  </div>
                </div>

                <!-- 步骤 3 汇总 -->
                <div class="dev-step">
                  <div class="dev-step__no">3</div>
                  <div class="dev-step__full">
                    <div class="dev-step__title">汇总成系统报告</div>
                    <div v-if="deepSummary.positioning" class="dev-subtitle">{{ deepSummary.positioning }}</div>
                    <div v-else class="dev-subtitle">还没汇总</div>
                  </div>
                </div>

                <!-- 步骤 4 校验 -->
                <div class="dev-step">
                  <div class="dev-step__no">4</div>
                  <div class="dev-step__full">
                    <div class="dev-step__title">防编造校验</div>
                    <template v-if="trace?.verify">
                      <div class="dev-subtitle">
                        保留 {{ trace.verify.keptFeatures ?? 0 }} 条功能（依据文件都在文件树里）
                      </div>
                      <div v-for="(item, index) in trace.verify.droppedFeatures ?? []" :key="'df' + index" class="dev-subtitle">
                        <span class="dev-detail__bad">删掉功能：</span>{{ item.module }} —— {{ item.reason }}
                      </div>
                      <div v-for="(item, index) in trace.verify.droppedCustomers ?? []" :key="'dc' + index" class="dev-subtitle">
                        <span class="dev-detail__bad">删掉客户名：</span>{{ item.name }} —— {{ item.reason }}
                      </div>
                    </template>
                    <div v-else-if="deepConcerns.length" class="dev-subtitle">
                      深度分析已核到代码行：{{ deepConcerns.length }} 条疑点都带文件:行
                    </div>
                    <div v-else class="dev-subtitle">还没校验</div>
                  </div>
                </div>
              </div>

              <!-- 运行记录（原「记录」页签并入概览） -->
              <div class="dev-card">
                <div class="dev-card__head">
                  <span class="dev-card__title">运行记录</span>
                  <span v-if="hasFailedRun" class="dev-detail__bad">有失败</span>
                  <span class="dev-detail__spacer"></span>
                  <el-button link type="primary" @click="openRunLogPage">在运行记录页查看全部</el-button>
                </div>
                <div class="dev-detail__timeline">
                  <div v-for="log in runLogs" :key="log.id" class="dev-detail__log" :class="{ 'is-failed': log.status === 'failed' }">
                    <el-tag size="small" :type="runStatusTag(log.status)">{{ runTypeLabel(log.type) }}</el-tag>
                    <span class="dev-detail__log-summary">{{ log.summary || log.error || '—' }}</span>
                    <span class="dev-detail__muted">{{ runTriggerLabel(log.triggerType) }} · {{ fullTime(log.startedTime) }}</span>
                    <span v-if="log.inputTokens || log.outputTokens" class="dev-detail__muted"
                      >用量 {{ (log.inputTokens ?? 0) + (log.outputTokens ?? 0) }}</span
                    >
                    <span v-if="log.durationMs" class="dev-detail__muted">{{ Math.round(log.durationMs / 1000) }}s</span>
                  </div>
                  <el-empty v-if="!runLogs.length" description="还没有运行记录" :image-size="60" />
                </div>
              </div>
            </div>
            <div class="dev-detail__side">
              <div class="dev-detail__block">
                <div class="dev-detail__block-title">同组仓库</div>
                <div v-for="member in groupList" :key="member.id" class="dev-detail__group-item">
                  <el-link type="primary" @click="open(member)">{{ member.name }}</el-link>
                  <el-tag v-if="member.role" size="small" class="ml-5px">{{ member.role }}</el-tag>
                  <span class="dev-detail__muted">{{ member.projectName ? '已挂 ' + member.projectName : '未挂' }}</span>
                </div>
              </div>
              <div class="dev-detail__block">
                <div class="dev-detail__block-title">活跃度</div>
                <div>本周提交 <el-link type="primary" @click="tab = 'commit'">{{ activity?.weekCommits ?? 0 }}</el-link> 次</div>
                <div class="dev-detail__muted">
                  最近一次 {{ activity?.lastCommitter || '—' }} · {{ relativeTime(activity?.lastCommitAt) }}
                </div>
                <div>
                  打开的合并请求
                  <el-link type="primary" @click="tab = 'commit'">{{ activity?.openChangeRequests ?? 0 }}</el-link>
                </div>
                <div>
                  待处理问题
                  <el-link type="primary" @click="tab = 'commit'">{{ activity?.openIssues ?? 0 }}</el-link>
                  <span v-if="activity?.blockerIssues" class="dev-detail__bad">（严重 {{ activity.blockerIssues }}）</span>
                </div>
              </div>
            </div>
          </div>
        </el-tab-pane>

        <!-- 归属与推荐 -->
        <el-tab-pane name="suggest">
          <template #label>
            归属
            <el-badge v-if="pendingSuggestions.length" :value="pendingSuggestions.length" class="ml-5px" />
          </template>
          <!-- 这条推荐是怎么来的 -->
          <div v-if="suggestTrace" class="dev-card mb-12px">
            <div class="dev-card__head">
              <span class="dev-card__title">这条推荐是怎么来的</span>
              <span class="dev-subtitle">分析完成后自动推荐</span>
            </div>
            <div class="dev-flow">
              <div class="dev-flow__item">
                <div class="dev-flow__label">候选池</div>
                <div class="dev-flow__value">{{ (suggestTrace.pool?.project ?? 0) + (suggestTrace.pool?.opportunity ?? 0) }} 个</div>
                <div class="dev-subtitle">项目 {{ suggestTrace.pool?.project ?? 0 }} · 赢单待转项目 {{ suggestTrace.pool?.opportunity ?? 0 }}</div>
              </div>
              <div class="dev-flow__arrow">→</div>
              <div class="dev-flow__item">
                <div class="dev-flow__label">规则打分</div>
                <div class="dev-flow__value">{{ suggestTrace.scored ?? 0 }} 个得分</div>
                <div class="dev-subtitle">名称、拼音、客户、同组</div>
              </div>
              <div class="dev-flow__arrow">→</div>
              <div class="dev-flow__item">
                <div class="dev-flow__label">交给 AI</div>
                <div class="dev-flow__value">前 {{ suggestTrace.sentToAi ?? 0 }} 个</div>
                <div class="dev-subtitle">另有 {{ suggestTrace.zeroScore ?? 0 }} 个得 0 分，没交给 AI</div>
              </div>
              <div class="dev-flow__arrow">→</div>
              <div class="dev-flow__item">
                <div class="dev-flow__label">判定</div>
                <div class="dev-flow__value">
                  <template v-if="suggestTrace.ai?.verdict === 'picked'">选中 1 个 · {{ Math.round((suggestTrace.ai.confidence ?? 0) * 100) }}%</template>
                  <template v-else-if="suggestTrace.ai?.verdict === 'none'">AI 认为都不对</template>
                  <template v-else>没让 AI 判定</template>
                </div>
                <div class="dev-subtitle">
                  <template v-if="suggestTrace.ai?.verdict === 'picked'">
                    {{ suggestTrace.ai.agreesWithRuleTop ? '规则第 1 名，AI 同意' : 'AI 选了规则第 1 名以外的候选' }}
                  </template>
                  <template v-else>{{ suggestTrace.ai?.reason }}</template>
                </div>
              </div>
              <div class="dev-flow__arrow">→</div>
              <div class="dev-flow__item">
                <div class="dev-flow__label">等你确认</div>
                <div class="dev-flow__value">{{ suggestTrace.autoConfirmable ? '可批量确认' : '需逐个看' }}</div>
                <div class="dev-subtitle">{{ suggestTrace.autoConfirmRule }}</div>
              </div>
            </div>
          </div>

          <el-alert
            v-if="repository.aiJudgeReason && !pendingSuggestions.some((s) => s.aiPicked)"
            type="warning"
            :closable="false"
            class="mb-12px"
            :title="`AI 认为都不是：${repository.aiJudgeReason}`"
          />
          <div v-if="topSuggestion" class="dev-suggest__card">
            <div class="dev-suggest__head">
              <b>{{ topSuggestion.candidateName }}</b>
              <el-tag size="small" :type="topSuggestion.candidateType === 'opportunity' ? 'warning' : 'info'">{{
                topSuggestion.candidateType === 'opportunity' ? '商机 · 确认后自动转项目' : '项目'
              }}</el-tag>
              <span class="dev-detail__spacer"></span>
              <span>把握度 {{ topSuggestion.aiConfidence != null ? (Number(topSuggestion.aiConfidence) * 100).toFixed(0) + '%' : confidenceLabel(topSuggestion.ruleScore) }}</span>
            </div>
            <div class="dev-detail__muted">
              客户 {{ topSuggestion.customer || '—' }} · 渠道 {{ topSuggestion.channel || '—' }} · {{ topSuggestion.stage || '—' }}
              <template v-if="topSuggestion.amount"> · 合同额 {{ topSuggestion.amount }}</template>
              <template v-if="topSuggestion.signedDate"> · 签约 {{ topSuggestion.signedDate }}</template>
            </div>
            <div class="dev-detail__muted">已挂仓库：{{ topSuggestion.attachedRepos || '无' }}</div>
            <div v-if="topSuggestion.reason" class="dev-suggest__reason">AI 理由：{{ topSuggestion.reason }}</div>
            <div v-if="topSuggestion.breakdown?.length" class="dev-suggest__hits">
              <div class="dev-subtitle">每个分数都写明是哪段文字对上的：</div>
              <div v-for="(item, index) in topSuggestion.breakdown" :key="index" class="dev-subtitle">
                +{{ item.points }} {{ item.rule }}：<b>{{ item.text }}</b>（{{ item.where }}）
              </div>
            </div>
            <div v-if="topSuggestion.autoConfirmReason" class="dev-subtitle mt-5px">
              能否批量确认：{{ topSuggestion.autoConfirmReason }}
            </div>
            <div class="mt-8px">
              <el-button v-if="canWrite" type="primary" @click="confirmSuggestion(topSuggestion)">确认挂到这里</el-button>
              <el-button
                v-if="topSuggestion.candidateType === 'opportunity'"
                link
                type="primary"
                @click="openOpportunity(topSuggestion.candidateId)"
                >打开商机</el-button
              >
            </div>
          </div>

          <div class="dev-detail__block-title mt-12px">其他候选</div>
          <div v-for="item in otherSuggestions" :key="item.id" class="dev-suggest__row">
            <div>
              <b>{{ item.candidateName }}</b>
              <el-tag size="small" class="ml-5px" :type="item.candidateType === 'opportunity' ? 'warning' : 'info'">{{
                item.candidateType === 'opportunity' ? '商机' : '项目'
              }}</el-tag>
              <div class="dev-detail__muted">
                {{ item.customer || '—' }} · {{ item.stage || '—' }}
                <template v-if="item.attachedRepos"> · {{ item.attachedRepos }}</template>
              </div>
              <div v-if="item.aiVerdict === 'rejected' && item.reason" class="dev-subtitle">
                AI 没选它：{{ item.reason }}
              </div>
              <div v-if="item.autoConfirmReason" class="dev-subtitle">{{ item.autoConfirmReason }}</div>
              <div v-if="item.breakdown?.length" class="dev-subtitle">
                <span v-for="(hit, index) in item.breakdown" :key="index" class="mr-8px"
                  >+{{ hit.points }} {{ hit.rule }}：{{ hit.text }}（{{ hit.where }}）</span
                >
              </div>
            </div>
            <el-button v-if="canWrite" size="small" @click="confirmSuggestion(item)">挂到这里</el-button>
          </div>
          <el-empty v-if="!suggestions.length" description="没有推荐，手动挂到项目" :image-size="60" />

          <div class="dev-suggest__search">
            <span>都不对？</span>
            <el-input v-model="searchKeyword" placeholder="搜索项目或商机…" clearable class="!w-320px" @keyup.enter="searchCandidates" />
            <el-button @click="searchCandidates">搜索</el-button>
            <el-button v-if="canWrite" @click="onMore('shelved')">搁置</el-button>
            <el-button v-if="canWrite" @click="onMore('internal')">设为内部项目</el-button>
          </div>
          <div v-for="item in candidates" :key="item.candidateType + '#' + item.candidateId" class="dev-suggest__row">
            <div>
              <b>{{ item.candidateName }}</b>
              <el-tag size="small" class="ml-5px" :type="item.candidateType === 'opportunity' ? 'warning' : 'info'">{{
                item.candidateType === 'opportunity' ? '商机' : '项目'
              }}</el-tag>
              <div class="dev-detail__muted">{{ item.customer || '—' }} · {{ item.stage || '—' }}</div>
            </div>
            <el-button v-if="canWrite" size="small" @click="confirmCandidate(item)">挂到这里</el-button>
          </div>
        </el-tab-pane>

        <!-- 业务：深度分析结果 -->
        <el-tab-pane name="business">
          <template #label>
            业务
            <el-badge v-if="deepConcerns.length" :value="deepConcerns.length" class="ml-5px" />
          </template>
          <div class="dev-detail__deep-head">
            <span class="dev-subtitle">深度分析：分模块读业务代码，每条结论核到代码行</span>
            <span class="dev-detail__spacer"></span>
            <el-button v-if="canWrite" size="small" :loading="deepRunning" @click="runDeep(true)">估算成本</el-button>
            <el-button v-if="canWrite" size="small" type="primary" :loading="deepRunning" @click="runDeep(false)">深度分析</el-button>
            <el-button size="small" @click="loadDeep">刷新</el-button>
          </div>
          <!-- 融光深度分析：AI 是怎么分析的（每段读了哪些文件、花了多少） -->
          <div class="dev-card mb-12px">
            <div class="dev-card__head">
              <span class="dev-card__title">AI 是怎么分析的</span>
              <el-tag size="small" :type="agentStageTone">{{ agentStageLabel }}</el-tag>
              <span class="dev-subtitle">
                已看 {{ agentStatus.module_index ?? 0 }} / {{ agentModules.length }} 个模块 · 用量 {{ fmtTokens(agentTokens) }}
              </span>
              <span class="dev-detail__spacer"></span>
              <el-button size="small" @click="loadAgentDeep">刷新</el-button>
            </div>
            <div v-if="agentStatus.error" class="dev-subtitle">{{ agentStatus.error }}</div>
            <div v-if="agentModules.length" class="dev-subtitle">
              划出的模块：{{ agentModules.map((m: any) => m.name).join('、') }}
            </div>

            <el-collapse v-if="agentRuns.length" class="mt-5px" @change="onRunExpand">
              <el-collapse-item v-for="run in agentRuns" :key="run.run_id" :name="run.run_id">
                <template #title>
                  <span>{{ agentTypeLabel(run.agent_type) }}</span>
                  <span class="ml-5px dev-detail__muted">{{ agentRunStatusText(run.status) }}</span>
                  <span class="dev-subtitle ml-5px">
                    输入 {{ fmtTokens(run.inputTokens) }} · 输出 {{ fmtTokens(run.outputTokens) }}
                    <template v-if="run.duration_seconds != null"> · {{ run.duration_seconds }}s</template>
                  </span>
                </template>
                <div v-if="runSteps[run.run_id] === undefined" class="dev-subtitle">加载中…</div>
                <template v-else>
                  <div v-if="!runSteps[run.run_id].length" class="dev-subtitle">没有工具调用（一次交卷）</div>
                  <div
                    v-for="step in runSteps[run.run_id]"
                    :key="step.sequence"
                    class="dev-subtitle"
                    :class="{ 'dev-detail__muted': step.type === 'TOOL_RESULT' }"
                  >
                    {{ stepText(step) }}
                  </div>
                </template>
              </el-collapse-item>
            </el-collapse>
            <div v-else class="dev-subtitle">还没有深度分析。点上面的「深度分析」发起。</div>
          </div>
          <el-empty v-if="!deepReport.report && !(deepReport.modules ?? []).length" description="还没有深度分析结果" :image-size="60" />
          <template v-else>
            <div v-if="deepSummary.positioning" class="dev-card mb-12px">
              <div class="dev-card__title">系统定位</div>
              <div>{{ deepSummary.positioning }}</div>
              <div v-if="deepSummary.completeness" class="dev-subtitle mt-5px">
                完成度：有页面又有接口 {{ deepSummary.completeness.both ?? 0 }} · 只有页面 {{ deepSummary.completeness.pageOnly ?? 0 }}
                · 只有接口 {{ deepSummary.completeness.apiOnly ?? 0 }} · 被注释 {{ deepSummary.completeness.commented ?? 0 }}
                <template v-if="deepSummary.completeness.maturity"> · 成熟度：{{ deepSummary.completeness.maturity }}（{{ deepSummary.completeness.reason }}）</template>
              </div>
            </div>
            <div v-if="deepSummary.landscape" class="dev-card mb-12px">
              <div class="dev-card__title">业务全景</div>
              <div>{{ deepSummary.landscape }}</div>
            </div>
            <div v-if="(deepSummary.flows ?? []).length" class="dev-card mb-12px">
              <div class="dev-card__title">核心流程</div>
              <el-collapse>
                <el-collapse-item v-for="flow in deepSummary.flows" :key="flow.name" :title="flow.name">
                  <el-steps v-if="(flow.steps ?? []).length" :active="(flow.steps ?? []).length" simple>
                    <el-step v-for="(step, stepIndex) in flow.steps ?? []" :key="stepIndex" :title="String(step)" />
                  </el-steps>
                  <div v-else class="dev-subtitle">没有步骤</div>
                </el-collapse-item>
              </el-collapse>
            </div>
            <div v-if="scanEntities.length || scanTables.length" class="dev-card mb-12px">
              <div class="dev-card__title">数据模型</div>
              <div v-for="entity in scanEntities" :key="entity.file" class="dev-subtitle">
                <b>{{ entity.file }}</b>：
                <template v-if="entity.fields.length <= ENTITY_FIELD_LIMIT">{{ entity.fields.join('、') }}</template>
                <template v-else>
                  {{ (expandedEntities.has(entity.file) ? entity.fields : entity.fields.slice(0, ENTITY_FIELD_LIMIT)).join('、') }}
                  <el-link type="primary" class="ml-5px" @click="toggleEntity(entity.file)">
                    {{ expandedEntities.has(entity.file) ? '收起' : `展开全部（${entity.fields.length}）` }}
                  </el-link>
                </template>
              </div>
              <div v-if="scanTables.length" class="dev-subtitle mt-5px">
                <b>数据表</b>：{{ scanTables.join('、') }}
              </div>
            </div>
            <div v-if="noPermissionApis.length" class="dev-card mb-12px">
              <div class="dev-card__title">权限（没加权限的接口 {{ noPermissionApis.length }}）</div>
              <div v-for="api in noPermissionApis" :key="api.method + ' ' + api.path" class="dev-subtitle">
                <span class="dev-detail__bad">{{ api.method }} {{ api.path }}</span>
                <template v-if="api.name">（{{ api.name }}）</template>
                <span class="dev-detail__muted ml-5px">· {{ api.evidence }}</span>
              </div>
            </div>
            <div v-for="module in deepReport.modules ?? []" :key="module.id" class="dev-card mb-12px">
              <div class="dev-card__head">
                <span class="dev-card__title">{{ module.module_name }}</span>
                <el-tag size="small" :type="module.status === 'completed' ? 'success' : module.status === 'pending' ? 'info' : 'danger'">
                  {{ module.status === 'completed' ? '已分析' : module.status === 'pending' ? '未分析' : '失败' }}
                </el-tag>
                <span v-if="module.file_count" class="dev-subtitle">{{ module.file_count }} 个候选文件</span>
              </div>
              <template v-if="moduleParsed(module)">
                <div v-if="(moduleParsed(module).entities ?? []).length" class="dev-subtitle">
                  <b>实体</b>：<span v-for="(entity, index) in moduleParsed(module).entities" :key="index">{{ entity.name ?? entity.table ?? entity }} </span>
                </div>
                <div v-if="(moduleParsed(module).flows ?? []).length" class="dev-subtitle">
                  <b>流程</b>：<span v-for="flow in moduleParsed(module).flows" :key="flow.name">{{ flow.name }}（{{ (flow.steps ?? []).join(' → ') }}） </span>
                </div>
                <div v-if="(moduleParsed(module).rules ?? []).length" class="dev-subtitle">
                  <b>业务规则</b>：<div v-for="(rule, index) in moduleParsed(module).rules" :key="index">{{ rule.rule }} <el-link v-if="rule.evidence" type="primary" @click="openEvidence(rule.evidence)">{{ rule.evidence }}</el-link></div>
                </div>
                <div v-if="(moduleParsed(module).operations ?? []).length" class="dev-subtitle">
                  <b>操作</b>：<span v-for="(op, index) in moduleParsed(module).operations" :key="index">{{ op.action ?? op.name ?? op }}<template v-if="op.api">（{{ op.api }}）</template> </span>
                </div>
              </template>
            </div>
            <div v-if="deepConcerns.length" class="dev-card">
              <div class="dev-card__title">疑点（{{ deepConcerns.length }}）</div>
              <div v-for="concern in deepConcerns" :key="concern.id" class="dev-concern">
                <div>
                  <el-tag size="small" :type="concern.level === '高' ? 'danger' : concern.level === '中' ? 'warning' : 'info'">{{ concern.level }}</el-tag>
                  <span class="ml-5px">{{ concern.title }}</span>
                  <el-link v-if="concern.evidence" type="primary" class="ml-5px" @click="openEvidence(concern.evidence)">{{ concern.evidence }}</el-link>
                  <el-tag size="small" class="ml-5px" type="info">{{ concernStatusLabel(concern.status) }}</el-tag>
                </div>
                <pre v-if="concern.snippet" class="dev-concern__code">{{ concern.snippet }}</pre>
                <div v-if="canWrite" class="mt-5px">
                  <el-button size="small" @click="handleConcern(concern, 'confirmed')">确认是问题</el-button>
                  <el-button size="small" @click="handleConcern(concern, 'dismissed')">不是问题</el-button>
                  <el-button size="small" @click="handleConcern(concern, 'converted')">转待办</el-button>
                </div>
              </div>
            </div>
          </template>
        </el-tab-pane>

        <!-- 文件 / 提交（分支选择已并入文件、提交页签；合并请求与审查并入提交页签） -->
        <el-tab-pane label="文件" name="file">
          <DevCodeTabs
            v-if="canViewCode"
            ref="codeRef"
            :repository-id="repository.id"
            mode="file"
            :current-ref="currentRef"
            :branches="branches"
            :web-url="repository.webUrl"
            :open-path="pendingFile"
            @switch-ref="setRef"
            @switch-mode="tab = $event === 'commit' ? 'commit' : 'file'"
          />
          <el-empty v-else description="需要源码查看权限" :image-size="60" />
        </el-tab-pane>
        <el-tab-pane label="提交" name="commit">
          <DevCodeTabs
            v-if="canViewCode"
            :repository-id="repository.id"
            mode="commit"
            :current-ref="currentRef"
            :branches="branches"
            :web-url="repository.webUrl"
            @switch-ref="setRef"
          />
          <el-empty v-else description="需要源码查看权限" :image-size="60" />
          <div class="dev-detail__section">
            <div class="dev-detail__block-title">合并请求与审查</div>
            <DevChangeReview :repository-id="repository.id" @open-file="openIssueFile" />
          </div>
        </el-tab-pane>
      </el-tabs>
    </div>
  </el-drawer>

  <DevAttachConfirm ref="attachConfirmRef" @confirmed="onAttachConfirmed" />

  <!-- 发给模型的完整内容（已打码） -->
  <el-dialog v-model="aiInputVisible" title="发给模型的完整内容（已打码）" width="820px" append-to-body>
    <div class="dev-detail__muted mb-8px">显示与复制的都是打码后的内容；保留 30 天。</div>
    <el-input v-model="aiInputContent" type="textarea" :rows="22" readonly />
  </el-dialog>

  <!-- 设为内部项目：先选已有的，没有合适的再新建 -->
  <el-dialog v-model="internalVisible" title="设为内部项目" width="480px" append-to-body>
    <el-radio-group v-model="internalSelected" class="dev-internal__list">
      <el-radio v-for="item in internalProjects" :key="item.id" :value="item.id" class="dev-internal__item">{{
        item.name
      }}</el-radio>
    </el-radio-group>
    <el-empty v-if="!internalProjects.length" description="还没有内部项目，下面直接新建" :image-size="60" />
    <div class="dev-internal__new">
      <el-input v-model="internalNewName" placeholder="新建内部项目（选了上面的就不填）" clearable />
    </div>
    <template #footer>
      <el-button @click="internalVisible = false">取消</el-button>
      <el-button type="primary" @click="submitInternal">确定</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { DevRepositoryApi, type DevRepository, type DevRepoMatch, type DevCandidate } from '@/api/channel/devrepository'
import { AiRunApi } from '@/api/channel/airun'
import { DevRunLogApi, type DevRunLog } from '@/api/channel/devrunlog'
import { ProjectApi } from '@/api/channel/project'
import { checkPermi } from '@/utils/permission'
import { useUserStore } from '@/store/modules/user'
import {
  confidenceLabel,
  fullTime,
  matchStatusLabel,
  matchStatusTag,
  relativeTime,
  runStatusTag,
  runTriggerLabel,
  runTypeLabel,
  mirrorStatusLabel,
  mirrorStatusTag,
  formatBytes
} from '../dev/devLabels'
import DevCodeTabs from './DevCodeTabs.vue'
import DevChangeReview from './DevChangeReview.vue'
import DevAttachConfirm from './DevAttachConfirm.vue'
import { usePoll } from '../dev/usePoll'

defineOptions({ name: 'DevRepositoryDrawer' })

const props = defineProps<{ navList?: DevRepository[] }>()
const emit = defineEmits(['changed', 'openOpportunity', 'next'])

const message = useMessage()
const router = useRouter()
const visible = ref(false)
const repository = ref<DevRepository>()
const analysis = ref<any>()
const suggestions = ref<DevRepoMatch[]>([])
const activity = ref<Record<string, any> | undefined>()
const suggestTrace = ref<Record<string, any> | undefined>()
const analysisProgress = ref('')
const groupList = ref<DevRepository[]>([])
const runLogs = ref<DevRunLog[]>([])
const tab = ref('overview')
const candidates = ref<DevCandidate[]>([])
const searchKeyword = ref('')
const attachConfirmRef = ref()
const analysisPoll = usePoll()
const internalVisible = ref(false)
const internalProjects = ref<{ id: number; name: string }[]>([])
const internalSelected = ref<number>()
const internalNewName = ref('')

/** 抽屉至少 960px，避免右侧内容被裁掉；上限 1280px */
const drawerSize = 'min(1280px, max(960px, 85vw))'
const canWrite = computed(() => checkPermi(['channel:project-dev:update']))
const canViewCode = computed(() => checkPermi(['channel:dev-code:view']))
const canSetting = computed(() => checkPermi(['channel:dev-setting:update']))

const report = computed(() => {
  if (!analysis.value?.report) return {}
  try {
    return JSON.parse(analysis.value.report)
  } catch {
    return {}
  }
})
const trace = computed(() => {
  if (!analysis.value?.traceJson) return undefined
  try {
    return JSON.parse(analysis.value.traceJson)
  } catch {
    return undefined
  }
})
const aiInputVisible = ref(false)
const aiInputContent = ref('')
const showAiInput = async () => {
  const result = await DevRepositoryApi.aiInput(analysis.value.aiRunId!)
  aiInputContent.value = result?.content ? sanitizeText(result.content) : '（没有记录）'
  aiInputVisible.value = true
}
const scanning = ref(false)
const scan = computed(() => {
  if (!analysis.value?.scanJson) return undefined
  try {
    return JSON.parse(analysis.value.scanJson)
  } catch {
    return undefined
  }
})
const runScan = async () => {
  scanning.value = true
  try {
    const result = await DevRepositoryApi.scan(repository.value!.id)
    if (result) {
      message.success('侦察完成')
      await open(repository.value!)
    } else {
      message.warning('还没有本地副本，先等副本克隆完成')
    }
  } finally {
    scanning.value = false
  }
}
const deepReport = ref<Record<string, any>>({})
const deepRunning = ref(false)
const deepSummary = computed(() => {
  if (!deepReport.value.report) return {}
  try {
    return JSON.parse(deepReport.value.report)
  } catch {
    return {}
  }
})
const deepConcerns = computed(() => deepReport.value.concerns ?? [])

// ---- 融光深度分析（智能体版）：AI 是怎么分析的 ----
const agentStatus = ref<Record<string, any>>({})
const agentRuns = ref<Record<string, any>[]>([])
/** 每段运行的步骤，展开时才拉（key = runId） */
const runSteps = ref<Record<string, any[]>>({})

const parseJson = (raw: any, fallback: any) => {
  if (raw === null || raw === undefined || raw === '') return fallback
  try {
    return JSON.parse(raw)
  } catch {
    return fallback
  }
}
const agentModules = computed(() => parseJson(agentStatus.value.modules_json, []))
const agentTokens = computed(
  () => (agentStatus.value.input_tokens ?? 0) + (agentStatus.value.output_tokens ?? 0)
)
const AGENT_STAGE_LABEL: Record<string, string> = {
  planning: '划模块',
  modules: '读模块',
  summary: '汇总',
  done: '已完成'
}
const agentStageLabel = computed(() => {
  const status = agentStatus.value.status
  if (status === 'failed') return '失败'
  if (status === 'completed') return '已完成'
  if (!status) return '未开始'
  return AGENT_STAGE_LABEL[agentStatus.value.stage] ?? agentStatus.value.stage ?? '进行中'
})
const agentStageTone = computed(() => {
  const status = agentStatus.value.status
  if (status === 'failed') return 'danger'
  if (status === 'completed') return 'success'
  return 'warning'
})
const agentTypeLabel = (type: string) =>
  ({ repo_deep_planner: '划模块', repo_deep_module: '读模块', repo_deep_summary: '汇总' })[type] ?? type
/** 运行状态：英文码一律翻成中文（FAILED → 失败） */
const AGENT_RUN_STATUS: Record<string, string> = {
  COMPLETED: '完成',
  FAILED: '失败',
  RUNNING: '进行中',
  PENDING: '排队中',
  CANCELED: '已取消',
  CANCELLED: '已取消',
  TIMEOUT: '超时',
  STOPPED: '已停止'
}
const agentRunStatusText = (status?: string | null) =>
  status ? AGENT_RUN_STATUS[status.toUpperCase()] ?? status : '—'
/** token 用千分位（规则：token 这类数字不用「万」/「k」） */
const fmtTokens = (value: number | undefined | null) => Number(value ?? 0).toLocaleString('zh-CN')
/** 打码占位符不给人看：换成中文说明 */
const sanitizeText = (text?: string | null) =>
  String(text ?? '').replace(/\[FILE_PATH_REDACTED\]/g, '（路径已打码）')
const parseStepArgs = (payload?: string | null): Record<string, any> => {
  if (!payload) return {}
  try {
    const parsed = JSON.parse(payload)
    return parsed && typeof parsed === 'object' ? parsed : {}
  } catch {
    return {}
  }
}
/** 工具调用 / 结果翻成人话（例如「读了 ContractController.java 第 1–80 行」），不甩原始 JSON */
const stepText = (step: any): string => {
  if (step?.type === 'TOOL_RESULT') {
    const result = parseStepArgs(step.payload)
    if (result.message || result.status) {
      const message = sanitizeText(result.message) || '已返回结果'
      return result.status === 'error' ? `↳ 出错：${message}` : `↳ ${message}`
    }
    const first = sanitizeText(step.payload)
      .split('\n')
      .map((line) => line.trim())
      .find((line) => line)
    return first ? `↳ ${first.slice(0, 80)}` : '↳ 已返回结果'
  }
  const name = String(step?.toolName ?? '')
  const args = parseStepArgs(step?.payload)
  if (name === 'repo_read') {
    const paths: string[] = Array.isArray(args.paths) ? args.paths.map((item: any) => sanitizeText(item)) : []
    const start = args.startLine
    const end = args.endLine
    const range = start || end ? `第 ${start ?? 1}–${end ?? '末'} 行` : ''
    const head = paths.length > 1 ? `读了 ${paths[0]} 等 ${paths.length} 个文件` : `读了 ${paths[0] || '文件'}`
    return range ? `${head} ${range}` : head
  }
  if (name === 'repo_grep') return `搜了「${sanitizeText(args.pattern)}」`
  if (name === 'repo_tree') return args.path ? `看了目录 ${sanitizeText(args.path)}` : '看了根目录'
  if (name === 'repo_commits') return '看了最近提交'
  if (name === 'repo_scan') return '取了侦察结果'
  return name ? `调用了 ${name}` : '工具调用'
}

const loadAgentDeep = async () => {
  if (!repository.value) return
  agentStatus.value = (await DevRepositoryApi.deepAgentStatus(repository.value.id).catch(() => ({}))) ?? {}
  agentRuns.value = (await DevRepositoryApi.deepAgentRuns(repository.value.id).catch(() => [])) ?? []
}
/** 展开某一段运行时才拉它的步骤（读了哪个文件的哪几行） */
const onRunExpand = async (names: any) => {
  const ids = Array.isArray(names) ? names : [names]
  for (const id of ids) {
    if (id === undefined || id === null || runSteps.value[id] !== undefined) continue
    const detail = await AiRunApi.agentRunSteps(String(id)).catch(() => null)
    runSteps.value[id] = detail?.steps ?? []
  }
}

interface ScanEntity {
  file: string
  fields: string[]
}
interface ScanApi {
  method: string
  path: string
  name: string
  permission: string
  evidence: string
}

const ENTITY_FIELD_LIMIT = 8
const expandedEntities = ref<Set<string>>(new Set())
const toggleEntity = (file: string) => {
  const next = new Set(expandedEntities.value)
  if (next.has(file)) {
    next.delete(file)
  } else {
    next.add(file)
  }
  expandedEntities.value = next
}
const scanEntities = computed<ScanEntity[]>(() => (scan.value?.entities ?? []) as ScanEntity[])
const scanTables = computed<string[]>(() => (scan.value?.tableDdl ?? []) as string[])
const noPermissionApis = computed<ScanApi[]>(() =>
  ((scan.value?.apis ?? []) as ScanApi[]).filter((api) => !api.permission)
)
/** evidence 形如「文件:行号」，取最后一个冒号前的路径 */
const evidencePath = (evidence?: string): string => {
  const value = evidence ?? ''
  const index = value.lastIndexOf(':')
  return index > 0 ? value.slice(0, index) : value
}
const openEvidence = (evidence?: string) => {
  const path = evidencePath(evidence)
  if (path) openFile(path)
}

const moduleParsed = (module: any) => {
  if (!module.report) return null
  try {
    return JSON.parse(module.report)
  } catch {
    return null
  }
}
const concernStatusLabel = (status: string) =>
  ({ open: '待处理', confirmed: '确认是问题', dismissed: '不是问题', converted: '已转待办' })[status] ?? status
const loadDeep = async () => {
  if (!repository.value) return
  deepReport.value = (await DevRepositoryApi.deepReport(repository.value.id).catch(() => ({}))) ?? {}
}
const runDeep = async (dryRun: boolean) => {
  if (!repository.value) return
  deepRunning.value = true
  try {
    if (dryRun) {
      const estimate = await DevRepositoryApi.deepEstimate(repository.value.id)
      const names = (estimate.moduleNames ?? []).join('、')
      await message.alert(
        `约 ${estimate.modules} 个模块、${estimate.estimatedTokens} token、${estimate.estimatedMinutes} 分钟（单仓库上限 ${estimate.tokenLimit}）\n` +
          (names
            ? `模块：${names}`
            : '还没划过模块，这里按经验值估；实际以跑完的用量为准。')
      )
    } else {
      await DevRepositoryApi.deepAnalyze(repository.value.id)
      message.success('已入队，按「研发设置」里的并发跑，完成后点刷新查看')
    }
  } finally {
    deepRunning.value = false
  }
}
const handleConcern = async (concern: any, status: string) => {
  await DevRepositoryApi.handleConcern(concern.id, status)
  message.success('已处理')
  await loadDeep()
}
const techStack = computed(() => report.value.techStack ?? [])
const customerHints = computed(() => report.value.customerHints ?? [])
/** 功能清单：后端字段是 module / items / evidence，兼容旧的 moduleName / name / evidenceFiles，避免「模块：模块：」重复 */
const featureModule = (feature: any) =>
  String(feature?.module ?? feature?.moduleName ?? '')
    .trim()
    .replace(/[:：\s]+$/, '')
const featureFiles = (feature: any): string[] =>
  Array.isArray(feature?.evidence)
    ? feature.evidence
    : Array.isArray(feature?.evidenceFiles)
      ? feature.evidenceFiles
      : []
const featureItems = (feature: any) => {
  if (Array.isArray(feature?.items) && feature.items.length) return feature.items.join('；')
  return String(feature?.name ?? '').trim() || '—'
}
const pendingSuggestions = computed(() => suggestions.value.filter((item) => !item.confirmed))
const topSuggestion = computed(() => pendingSuggestions.value.find((item) => item.aiPicked) ?? pendingSuggestions.value[0])
const otherSuggestions = computed(() => pendingSuggestions.value.filter((item) => item !== topSuggestion.value).slice(0, 5))
const hasFailedRun = computed(() => runLogs.value.some((log) => log.status === 'failed'))

// 分支共享状态
const currentRef = ref<string>()
const branches = ref<any[]>([])
const loadRefs = async (id: number) => {
  branches.value = (await DevRepositoryApi.branches(id)) ?? []
  currentRef.value =
    repository.value?.defaultBranch || branches.value.find((item) => item.defaultBranch)?.name || branches.value[0]?.name
}
const setRef = async (value: string) => {
  currentRef.value = value
}

const navIndex = computed(() => props.navList?.findIndex((item) => item.id === repository.value?.id) ?? -1)
const hasPrev = computed(() => navIndex.value > 0)
const hasNext = computed(() => navIndex.value >= 0 && navIndex.value < (props.navList?.length ?? 0) - 1)
const goPrev = () => props.navList && open(props.navList[navIndex.value - 1])
const goNext = () => {
  if (hasNext.value) {
    open(props.navList![navIndex.value + 1])
  } else {
    emit('next', repository.value?.id)
  }
}

const open = async (row: DevRepository) => {
  visible.value = true
  repository.value = row
  analysis.value = undefined
  suggestions.value = []
  activity.value = undefined
  groupList.value = []
  runLogs.value = []
  candidates.value = []
  const id = row.id
  // 待确认默认打开「归属与推荐」
  tab.value = row.matchStatus === 'pending' ? 'suggest' : 'overview'
  const [detail, group, logs] = await Promise.all([
    DevRepositoryApi.detail(id).catch(() => undefined),
    DevRepositoryApi.group(id).catch(() => []),
    DevRunLogApi.page({ pageNo: 1, pageSize: 20, repositoryId: id }).catch(() => undefined)
  ])
  if (detail) {
    repository.value = detail.repository ?? row
    analysis.value = detail.analysis
    suggestions.value = detail.suggestions ?? []
    activity.value = detail.activity ?? undefined
    suggestTrace.value = detail.suggestTrace ?? undefined
  }
  analysisProgress.value = (row as any).analysisProgress ?? ''
  groupList.value = ((group ?? []) as DevRepository[]).filter((item) => item.id !== id)
  runLogs.value = logs?.list ?? []
  await loadRefs(id)
  loadDeep()
  loadAgentDeep()
  pollAnalysis(id)
}

/** 分析排队/进行中时轮询状态，完成后自动刷新（不用关了再开） */
const pollAnalysis = (id: number) => {
  const status = repository.value?.analysisStatus
  if (status !== 'queued' && status !== 'running') {
    analysisPoll.stop()
    return
  }
  analysisPoll.start({
    interval: 3000,
    run: async () => {
      const state = await DevRepositoryApi.analysisStatus(id).catch(() => undefined)
      if (!state) return false
      analysisProgress.value = state.progress ?? ''
      if (state.status === 'done' || state.status === 'failed') {
        const detail = await DevRepositoryApi.detail(id).catch(() => undefined)
        if (detail) {
          repository.value = detail.repository
          analysis.value = detail.analysis
          activity.value = detail.activity ?? undefined
        }
        emit('changed')
        return false
      }
      return true
    }
  })
}

/** 设为内部项目：选已有的，或就地新建 */
const submitInternal = async () => {
  const id = repository.value?.id
  if (!id) return
  let projectId = internalSelected.value
  if (!projectId) {
    if (!internalNewName.value) {
      message.warning('请选择已有内部项目，或填写新名称')
      return
    }
    const userStore = useUserStore()
    projectId = await ProjectApi.createInternalProject(internalNewName.value, Number(userStore.getUser.id))
  }
  await DevRepositoryApi.mark(id, 'internal', projectId)
  message.success('已设为内部项目')
  internalVisible.value = false
  emit('changed')
  await open(repository.value!)
}
const onClosed = () => {
  repository.value = undefined
  analysisPoll.stop()
}

const onMore = async (command: string) => {
  const id = repository.value?.id
  if (!id) return
  if (command === 'analyze') {
    await DevRepositoryApi.analyze(id)
    message.success('已加入分析队列')
  } else if (command === 'suggest') {
    await DevRepositoryApi.suggest(id)
    message.success('已重新推荐')
  } else if (command === 'shelved' || command === 'ignored') {
    await DevRepositoryApi.mark(id, command)
    message.success(command === 'shelved' ? '已搁置' : '已忽略')
    visible.value = false
  } else if (command === 'internal') {
    internalProjects.value = (await DevRepositoryApi.internalProjects().catch(() => [])) ?? []
    internalSelected.value = undefined
    internalNewName.value = ''
    internalVisible.value = true
    return
  }
  emit('changed')
  await open(repository.value!)
}

const confirmSuggestion = (item: DevRepoMatch) => {
  attachConfirmRef.value?.open(repository.value, {
    type: item.candidateType,
    id: item.candidateId,
    name: item.candidateName ?? '',
    desc: item.customer ? `客户 ${item.customer}` : undefined
  })
}
const confirmCandidate = (item: DevCandidate) => {
  attachConfirmRef.value?.open(repository.value, {
    type: item.candidateType,
    id: item.candidateId,
    name: item.candidateName ?? '',
    desc: item.customer ? `客户 ${item.customer}` : undefined
  })
}
const onAttachConfirmed = async () => {
  message.success('已挂上')
  emit('changed')
  goNext()
}
const searchCandidates = async () => {
  candidates.value = (await DevRepositoryApi.candidateSearch(searchKeyword.value)) ?? []
}
const detach = async () => {
  await message.dangerConfirm('解除后这个仓库会回到「待匹配」，与项目的关联被清空。这个操作会记进系统日志。', {
    title: '解除这个仓库与项目的关联？',
    action: '解除'
  })
  await DevRepositoryApi.detach(repository.value!.id)
  message.success('已解除')
  emit('changed')
  await open(repository.value!)
}
const openOpportunity = async (id: number) => {
  const opportunity = await (await import('@/api/channel/opportunity')).OpportunityApi.getOpportunity(id)
  visible.value = false
  emit('openOpportunity', opportunity)
}
const pendingFile = ref<string>()
const openFile = (path: string) => {
  pendingFile.value = undefined
  tab.value = 'file'
  nextTick(() => {
    pendingFile.value = path
  })
}
const openIssueFile = async (issue: any) => {
  // 用合并请求的源分支，否则行号可能对不上
  if (issue.sourceBranch) {
    await setRef(issue.sourceBranch)
  }
  openFile(issue.filePath)
}
const reclone = async () => {
  await message.dangerConfirm('会先删掉现有的本地代码副本，再重新克隆一份（只拉最近 6 个月）。克隆在后台进行，稍后刷新查看。', {
    title: '重新克隆这个仓库？',
    action: '重新克隆'
  })
  await DevRepositoryApi.mirrorClone(repository.value!.id)
  message.success('已开始克隆，稍后刷新查看')
  await open(repository.value!)
}
const openRunLogPage = () => {
  visible.value = false
  router.push({ path: '/channel/dev-center/dev-run-log', query: { repositoryId: String(repository.value?.id) } })
}

defineExpose({ open, close: () => (visible.value = false) })
</script>

<style lang="scss" scoped>
.dev-detail__deep-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}

.dev-concern {
  padding: 8px 0;
  border-top: 1px dashed var(--el-border-color-lighter);
}

.dev-concern__code {
  background: var(--el-fill-color-light);
  padding: 8px;
  border-radius: 4px;
  font-size: 12px;
  max-height: 220px;
  overflow: auto;
  margin-top: 4px;
  white-space: pre-wrap;
}

.dev-scan__grid {
  display: flex;
  gap: 24px;
  margin-top: 8px;
}

.dev-scan__grid > div {
  flex: 1;
  min-width: 0;
}

.dev-scan__title {
  font-weight: 600;
  margin-bottom: 4px;
}

.dev-flow {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.dev-flow__item {
  flex: 1;
  min-width: 120px;
}

.dev-flow__label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.dev-flow__value {
  font-size: 14px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.dev-flow__arrow {
  color: var(--el-text-color-secondary);
}

.dev-step {
  display: flex;
  gap: 10px;
  padding: 8px 0;
  border-top: 1px dashed var(--el-border-color-lighter);
}

.dev-step__no {
  width: 20px;
  height: 20px;
  flex-shrink: 0;
  border-radius: 50%;
  background: var(--el-color-primary);
  color: var(--el-color-white);
  font-size: 12px;
  line-height: 20px;
  text-align: center;
}

.dev-step__full {
  flex: 1;
  min-width: 0;
}

.dev-step__title {
  font-size: 14px;
  font-weight: 500;
  color: var(--el-text-color-primary);
}

.dev-internal__list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  max-height: 300px;
  overflow: auto;
}

.dev-internal__item {
  margin-right: 0;
}

.dev-internal__new {
  margin-top: 12px;
}

.dev-detail {
  display: flex;
  flex-direction: column;
  height: 100%;
}

.dev-detail__header {
  padding-bottom: 8px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.dev-detail__title-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.dev-detail__name {
  font-size: 16px;
  font-weight: 600;
}

.dev-detail__spacer {
  flex: 1;
}

.dev-detail__nav-idx {
  padding: 0 8px;
  font-size: 12px;
  line-height: 24px;
  color: var(--el-text-color-secondary);
}

.dev-detail__sub {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-top: 4px;
}

.dev-detail__own {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 6px;
  font-size: 13px;
}

.dev-detail__muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.dev-detail__bad {
  color: var(--el-color-danger);
}

.dev-detail__tabs {
  flex: 1;
  /* flex 子项默认 min-height: auto，会被内容撑高，滚动就落不到这里 */
  min-height: 0;
  overflow: hidden;
  margin-top: 8px;
}

/* el-tabs 的内容区默认 overflow: hidden：内容一高就被裁掉，整页滚不动。
   让内容区自己滚（页签栏固定，只滚下面）。 */
.dev-detail__tabs :deep(.el-tabs__content) {
  overflow: auto;
}

.dev-detail__cols {
  display: flex;
  gap: 16px;
}

.dev-detail__main {
  flex: 1;
  min-width: 0;
}

.dev-detail__side {
  width: 240px;
  flex-shrink: 0;
}

.dev-detail__status {
  padding: 6px 10px;
  background: var(--el-fill-color-light);
  border-radius: 4px;
  font-size: 13px;
  margin-bottom: 8px;
}

.dev-detail__oneline {
  font-size: 16px;
  font-weight: 500;
  margin-bottom: 8px;
}

.dev-detail__tags {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}

.dev-detail__block {
  margin-bottom: 12px;
}

.dev-detail__section {
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px solid var(--el-border-color-lighter);
}

.dev-detail__block-title {
  font-weight: 600;
  margin-bottom: 4px;
}

.dev-detail__feature {
  font-size: 13px;
  margin-bottom: 2px;
}

.dev-detail__group-item {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  margin-bottom: 4px;
}

.dev-suggest__card {
  padding: 12px;
  border: 1px solid var(--el-color-primary-light-7);
  border-radius: 6px;
  background: var(--el-color-primary-light-9);
}

.dev-suggest__head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 4px;
}

.dev-suggest__reason {
  margin-top: 4px;
  font-size: 13px;
}

.dev-suggest__hits {
  margin-top: 4px;
  font-size: 12px;
}

.dev-suggest__row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 8px 0;
  border-bottom: 1px dashed var(--el-border-color-lighter);
}

.dev-suggest__search {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 12px;
  flex-wrap: wrap;
}

.dev-detail__timeline {
  font-size: 13px;
}

.dev-detail__log {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 0;
  border-bottom: 1px dashed var(--el-border-color-lighter);
}

.dev-detail__log.is-failed {
  background: var(--el-color-danger-light-9);
}

.dev-detail__log-summary {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
