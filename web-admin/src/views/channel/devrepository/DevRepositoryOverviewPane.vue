<template>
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
            ：{{ analysis?.errorReason || devErrorReason(analysis?.error || trace?.error) }}
            <el-button v-if="canWrite" size="small" @click="emit('more', 'analyze')"
              >重试</el-button
            >
            <!-- 原始异常只在折叠里看，不在标题行直出 -->
            <el-collapse v-if="analysis?.error || trace?.error" class="mt-5px">
              <el-collapse-item title="技术详情（原始错误）">
                <pre class="dev-detail__raw">{{ analysis?.error || trace?.error }}</pre>
              </el-collapse-item>
            </el-collapse>
          </template>
          <template v-else-if="analysis">
            分析于 {{ relativeTime(analysis.createTime) }}
            <span v-if="activity?.headSha" class="dev-detail__muted">
              · 基于提交 {{ String(activity.headSha).slice(0, 7) }}</span
            >
            <el-tag v-if="activity?.commitsSince" size="small" type="warning" class="ml-5px"
              >之后又有 {{ activity.commitsSince }} 次提交，结果可能过时</el-tag
            >
            <el-button
              v-if="canWrite"
              size="small"
              link
              type="primary"
              @click="emit('more', 'analyze')"
              >重新分析</el-button
            >
          </template>
          <template v-else>
            还没分析
            <el-button v-if="canWrite" size="small" @click="emit('more', 'analyze')"
              >立即分析</el-button
            >
          </template>
        </div>
        <div v-if="report.oneLine" class="dev-detail__oneline">{{ report.oneLine }}</div>
        <div class="dev-detail__tags">
          <el-tag v-if="report.projectType" size="small">类型：{{ report.projectType }}</el-tag>
          <el-tag v-if="report.businessDomain" size="small"
            >领域：{{ report.businessDomain }}</el-tag
          >
          <el-tag v-if="report.maturity" size="small">成熟度：{{ report.maturity }}</el-tag>
          <el-tooltip
            v-if="report.confidence != null"
            :content="`${(report.confidence * 100).toFixed(0)}%`"
          >
            <el-tag size="small">把握度：{{ confidenceLabel(report.confidence) }}</el-tag>
          </el-tooltip>
        </div>
        <div v-if="report.features?.length" class="dev-detail__block">
          <div class="dev-detail__block-title">功能清单</div>
          <div v-for="(feature, index) in report.features" :key="index" class="dev-detail__feature">
            <b v-if="featureModule(feature)">{{ featureModule(feature) }}：</b
            >{{ featureItems(feature) }}
            <el-link
              v-for="file in featureFiles(feature)"
              :key="file"
              type="primary"
              class="ml-5px"
              @click="emit('openFile', file)"
              >{{ file }}</el-link
            >
          </div>
        </div>
        <div v-if="techStack.length" class="dev-detail__block">
          <div class="dev-detail__block-title">技术栈</div>
          <el-tag v-for="tech in techStack" :key="tech" size="small" class="mr-5px mb-5px">{{
            tech
          }}</el-tag>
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
            <el-button
              v-if="canWrite"
              link
              type="primary"
              :loading="scanning"
              @click="emit('runScan')"
              >重新侦察</el-button
            >
          </div>
          <template v-if="scan">
            <div class="dev-subtitle">
              {{ scan.fileCount }} 个文件 · {{ scan.apiCount }} 个接口 ·
              {{ scan.permissionCount }} 个权限点 · {{ scan.testFiles }} 个测试文件 ·
              {{ scan.todoCount }} 处 TODO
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
                <div
                  v-for="item in (scan.externalDomains ?? []).slice(0, 8)"
                  :key="item"
                  class="dev-subtitle"
                  >{{ item }}</div
                >
                <div v-if="!(scan.externalDomains ?? []).length" class="dev-subtitle">—</div>
              </div>
            </div>
            <el-collapse class="mt-8px">
              <el-collapse-item :title="`接口清单（${scan.apiCount}）`">
                <el-table :data="scan.apis ?? []" size="small" max-height="240">
                  <el-table-column label="方法" width="70" prop="method" />
                  <el-table-column label="路径" min-width="200" prop="path" show-overflow-tooltip />
                  <el-table-column
                    label="权限"
                    min-width="160"
                    prop="permission"
                    show-overflow-tooltip
                  />
                  <el-table-column
                    label="依据"
                    min-width="200"
                    prop="evidence"
                    show-overflow-tooltip
                  />
                </el-table>
              </el-collapse-item>
              <el-collapse-item :title="`数据模型（${(scan.entities ?? []).length}）`">
                <div v-for="item in scan.entities ?? []" :key="item.file" class="dev-subtitle">
                  <b>{{ item.file }}</b
                  >：{{ (item.fields ?? []).join('、') }}
                </div>
              </el-collapse-item>
              <el-collapse-item
                :title="`前端调了、后端没找到的接口（${(scan.frontendOnlyApis ?? []).length}）`"
              >
                <div v-for="item in scan.frontendOnlyApis ?? []" :key="item" class="dev-subtitle">{{
                  item
                }}</div>
                <div v-if="!(scan.frontendOnlyApis ?? []).length" class="dev-subtitle">—</div>
              </el-collapse-item>
            </el-collapse>
          </template>
          <el-empty
            v-else
            description="还没有侦察结果 · 需要有本地副本，点「重新侦察」"
            :image-size="60"
          />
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
              @click="emit('showAiInput')"
              >查看发给模型的完整内容（已打码）</el-button
            >
          </div>

          <!-- 步骤 1 侦察 -->
          <div class="dev-step">
            <div class="dev-step__no">1</div>
            <div class="dev-step__full">
              <div class="dev-step__title">侦察（纯程序，不花 token）</div>
              <div v-if="scan" class="dev-subtitle">
                {{ scan.fileCount }} 个文件 · {{ scan.apiCount }} 个接口 ·
                {{ scan.permissionCount }} 个权限点 · {{ scan.testFiles }} 个测试文件 ·
                {{ scan.todoCount }} 处 TODO · {{ (scan.modules ?? []).length }} 个模块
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
                  <template v-if="trace?.input?.redacted">
                    · 打码 {{ trace.input.redacted }} 处</template
                  >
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
                      <span
                        :class="
                          row.status === 'completed'
                            ? 'dev-dot dev-dot--success'
                            : 'dev-dot dev-dot--danger'
                        "
                      >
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
              <div v-if="deepSummary.positioning" class="dev-subtitle">{{
                deepSummary.positioning
              }}</div>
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
                <div
                  v-for="(item, index) in trace.verify.droppedFeatures ?? []"
                  :key="'df' + index"
                  class="dev-subtitle"
                >
                  <span class="dev-detail__bad">删掉功能：</span>{{ item.module }} ——
                  {{ item.reason }}
                </div>
                <div
                  v-for="(item, index) in trace.verify.droppedCustomers ?? []"
                  :key="'dc' + index"
                  class="dev-subtitle"
                >
                  <span class="dev-detail__bad">删掉客户名：</span>{{ item.name }} ——
                  {{ item.reason }}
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
            <el-button link type="primary" @click="emit('openRunLogPage')"
              >在运行记录页查看全部</el-button
            >
          </div>
          <div class="dev-detail__timeline">
            <div
              v-for="log in runLogs"
              :key="log.id"
              class="dev-detail__log"
              :class="{ 'is-failed': log.status === 'failed' }"
            >
              <el-tag size="small" :type="runStatusTag(log.status)">{{
                runTypeLabel(log.type)
              }}</el-tag>
              <span class="dev-detail__log-summary">{{ log.summary || log.error || '—' }}</span>
              <span class="dev-detail__muted"
                >{{ runTriggerLabel(log.triggerType) }} · {{ fullTime(log.startedTime) }}</span
              >
              <span v-if="log.inputTokens || log.outputTokens" class="dev-detail__muted"
                >用量 {{ (log.inputTokens ?? 0) + (log.outputTokens ?? 0) }}</span
              >
              <span v-if="log.durationMs" class="dev-detail__muted"
                >{{ Math.round(log.durationMs / 1000) }}s</span
              >
            </div>
            <el-empty v-if="!runLogs.length" description="还没有运行记录" :image-size="60" />
          </div>
        </div>
      </div>
      <div class="dev-detail__side">
        <div class="dev-detail__block">
          <div class="dev-detail__block-title">同组仓库</div>
          <div v-for="member in groupList" :key="member.id" class="dev-detail__group-item">
            <el-link type="primary" @click="emit('open', member)">{{ member.name }}</el-link>
            <el-tag v-if="member.role" size="small" class="ml-5px">{{ member.role }}</el-tag>
            <span class="dev-detail__muted">{{
              member.projectName ? '已挂 ' + member.projectName : '未挂'
            }}</span>
          </div>
        </div>
        <div class="dev-detail__block">
          <div class="dev-detail__block-title">活跃度</div>
          <div
            >本周提交
            <el-link type="primary" @click="emit('switchTab', 'commit')">{{
              activity?.weekCommits ?? 0
            }}</el-link>
            次</div
          >
          <div class="dev-detail__muted">
            最近一次 {{ activity?.lastCommitter || '—' }} ·
            {{ relativeTime(activity?.lastCommitAt) }}
          </div>
          <div>
            打开的合并请求
            <el-link type="primary" @click="emit('switchTab', 'commit')">{{
              activity?.openChangeRequests ?? 0
            }}</el-link>
          </div>
          <div>
            待处理问题
            <el-link type="primary" @click="emit('switchTab', 'commit')">{{
              activity?.openIssues ?? 0
            }}</el-link>
            <span v-if="activity?.blockerIssues" class="dev-detail__bad"
              >（严重 {{ activity.blockerIssues }}）</span
            >
          </div>
        </div>
      </div>
    </div>
  </el-tab-pane>

  <DevRepositorySuggestPane
    v-model="model"
    :repository="repository"
    :suggest-trace="suggestTrace"
    :suggestions="suggestions"
    :candidates="candidates"
    :can-write="canWrite"
    @confirm-suggestion="(i) => emit('confirmSuggestion', i)"
    @confirm-candidate="(i) => emit('confirmCandidate', i)"
    @more="(c) => emit('more', c)"
    @search-candidates="emit('searchCandidates')"
    @open-opportunity="(p) => emit('openOpportunity', p)"
  />
</template>

<script setup lang="ts">
import { computed } from 'vue'
import DevRepositorySuggestPane from './DevRepositorySuggestPane.vue'
import {
  confidenceLabel,
  fullTime,
  relativeTime,
  runStatusTag,
  runTriggerLabel,
  runTypeLabel,
  devErrorReason
} from '../dev/devLabels'

/**
 * 仓库抽屉「概览 / 归属」两个页签（从 DevRepositoryDrawer.vue 机械抽出，结构与类名原样搬）：
 * 概况、系统分析、运行记录、推荐来源与候选。数据由父组件算好传入，勾选 / 打开动作通过 emit 交回。
 */
defineOptions({ name: 'DevRepositoryOverviewPane' })

const emit = defineEmits<{
  open: [item: any]
  openRunLogPage: []
  confirmSuggestion: [item: any]
  confirmCandidate: [item: any]
  more: [command: string]
  openFile: [path: string]
  openOpportunity: [opportunity: any]
  switchTab: [tab: string]
  runScan: []
  showAiInput: []
  handleConcern: [concern: any, status: string]
  runDeep: [dryRun: boolean]
  searchCandidates: []
}>()

const model = defineModel<{ searchKeyword: string }>({ default: () => ({ searchKeyword: '' }) })
const props = defineProps<{
  repository: any
  canViewCode: boolean
  analysisProgress: string
  runLogs: any[]
  analysis: any
  activity: any
  scan: any
  trace: any
  report: any
  techStack: any[]
  customerHints: any[]
  suggestTrace: any
  suggestions: any[]
  candidates: any[]
  deepReport: any
  deepSummary: any
  deepConcerns: any[]
  canWrite: boolean
  scanning: boolean
  moduleParsed: (module: any) => any
  concernStatusLabel: (status: string) => string
  hasFailedRun: boolean
  groupList: any[]
  deepRunning: boolean
}>()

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
const featureItems = (feature: any) =>
  (feature?.items ?? feature?.names ?? feature?.features ?? []) as any[]
</script>

<style scoped lang="scss">
@use './drawer.scss';
</style>
