<template>
  <ContentWrap>
    <div class="mb-8px text-13px text-[var(--el-text-color-secondary)]">
      给价格凭证的内容哈希加时间戳存证，随时可重算校验是否一致。
    </div>
    <div class="flex flex-wrap items-center gap-8px">
      <el-input
        v-model="evidenceId"
        placeholder="价格凭证编号"
        style="width: 200px"
        @keyup.enter="verify"
      />
      <el-button
        type="primary"
        :loading="stamping"
        @click="stamp"
        v-hasPermi="['channel:debt:create']"
      >
        存证
      </el-button>
      <el-button :loading="verifying" @click="verify" v-hasPermi="['channel:debt:query']">
        校验
      </el-button>
      <el-input v-model="remark" placeholder="存证说明（可选）" style="width: 240px" />
    </div>
  </ContentWrap>

  <ContentWrap v-if="proof">
    <el-descriptions title="存证结果" :column="1" border>
      <el-descriptions-item label="凭证编号">{{ proof.evidenceId }}</el-descriptions-item>
      <el-descriptions-item label="内容哈希">{{ proof.contentHash }}</el-descriptions-item>
      <el-descriptions-item label="存证哈希">{{ proof.proofHash }}</el-descriptions-item>
      <el-descriptions-item label="存证时间">{{
        formatDateTime(proof.stampedTime)
      }}</el-descriptions-item>
    </el-descriptions>
  </ContentWrap>

  <ContentWrap v-if="verifyResult">
    <el-descriptions title="校验结果" :column="1" border>
      <el-descriptions-item label="是否已存证">
        <el-tag size="small" :type="verifyResult.stamped ? 'success' : 'info'">
          {{ verifyResult.stamped ? '已存证' : '未存证' }}
        </el-tag>
      </el-descriptions-item>
      <el-descriptions-item
        v-if="verifyResult.stamped && verifyResult.stampedTime"
        label="存证时间"
      >
        {{ formatDateTime(verifyResult.stampedTime) }}
      </el-descriptions-item>
      <el-descriptions-item v-if="verifyResult.stamped" label="校验结论">
        <el-tag size="small" :type="verifyResult.matched ? 'success' : 'danger'">
          {{ verifyResult.matched ? '一致' : '不一致' }}
        </el-tag>
      </el-descriptions-item>
      <el-descriptions-item v-if="verifyResult.stamped" label="当前内容哈希">
        {{ verifyResult.contentHash }}
      </el-descriptions-item>
      <el-descriptions-item v-if="verifyResult.stamped" label="存证哈希">
        {{ verifyResult.proofHash }}
      </el-descriptions-item>
      <el-descriptions-item v-if="verifyResult.stamped" label="重算哈希">
        {{ verifyResult.recomputedHash }}
      </el-descriptions-item>
    </el-descriptions>
  </ContentWrap>
</template>

<script setup lang="ts">
import { EvidenceProof, EvidenceProofApi, EvidenceProofVerify } from '@/api/channel/evidenceproof'
import { formatDateTime } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelEvidenceProof' })

const message = useMessage()
const evidenceId = ref('')
const remark = ref('')
const stamping = ref(false)
const verifying = ref(false)
const proof = ref<EvidenceProof>()
const verifyResult = ref<EvidenceProofVerify>()

const parseId = () => {
  const id = Number(evidenceId.value)
  if (!id) {
    message.warning('请填写价格凭证编号')
    return null
  }
  return id
}

const stamp = async () => {
  const id = parseId()
  if (!id) return
  stamping.value = true
  try {
    proof.value = await EvidenceProofApi.stamp(id, remark.value || undefined)
    verifyResult.value = undefined
    message.success('已存证')
  } finally {
    stamping.value = false
  }
}

const verify = async () => {
  const id = parseId()
  if (!id) return
  verifying.value = true
  try {
    verifyResult.value = await EvidenceProofApi.verify(id)
    if (verifyResult.value.stamped && !verifyResult.value.matched) {
      message.warning('存证哈希与当前内容不一致')
    }
  } finally {
    verifying.value = false
  }
}
</script>
