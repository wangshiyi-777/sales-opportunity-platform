<template>
  <ContentWrap>
    <div class="mb-8px flex items-center gap-8px">
      <el-input
        v-model="keyword"
        placeholder="按问题或答案搜索"
        style="width: 260px"
        clearable
        @keyup.enter="getList"
      />
      <el-button type="primary" @click="getList">查询</el-button>
      <div class="flex-1"></div>
      <el-button type="primary" plain @click="openForm" v-hasPermi="['channel:debt:create']">
        <Icon icon="ep:plus" class="mr-5px" /> 记录问答
      </el-button>
    </div>

    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="list" :stripe="true">
      <el-table-column label="提问时间" prop="askedTime" min-width="170" />
      <el-table-column label="问题" prop="question" min-width="240" show-overflow-tooltip />
      <el-table-column label="回答" prop="answer" min-width="300" show-overflow-tooltip />
      <el-table-column label="当时的数" min-width="200">
        <template #default="{ row }">
          <span class="snapshot">{{ row.snapshot || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="提问人" prop="asker" min-width="110" />
      <template #empty>
        <el-empty description="还没有问答记录" :image-size="80" />
      </template>
    </el-table>
  </ContentWrap>

  <Drawer v-model="visible" title="记录问答" width="560px">
    <el-form :model="form" label-width="80px">
      <el-form-item label="问题" required>
        <el-input v-model="form.question" type="textarea" :rows="2" maxlength="1000" />
      </el-form-item>
      <el-form-item label="回答">
        <el-input v-model="form.answer" type="textarea" :rows="4" maxlength="20000" />
      </el-form-item>
      <el-form-item label="当时的数">
        <el-input
          v-model="form.snapshot"
          type="textarea"
          :rows="3"
          placeholder="JSON，如 {&quot;欠款&quot;: 123456}"
        />
      </el-form-item>
      <el-form-item label="提问人">
        <el-input v-model="form.asker" maxlength="64" placeholder="留空则为当前用户" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { QaLog, QaLogApi } from '@/api/channel/qalog'

defineOptions({ name: 'ChannelQaLog' })

const message = useMessage()
const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const saving = ref(false)
const list = ref<QaLog[]>([])
const keyword = ref('')
const visible = ref(false)
const form = reactive<QaLog>({ question: '', answer: '', snapshot: '', asker: '' })

const getList = async () => {
  loading.value = true
  try {
    list.value = await QaLogApi.list({ keyword: keyword.value || undefined, limit: 100 })
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

const openForm = () => {
  Object.assign(form, { question: '', answer: '', snapshot: '', asker: '' })
  visible.value = true
}

const submit = async () => {
  if (!form.question.trim()) {
    message.warning('请填写问题')
    return
  }
  saving.value = true
  try {
    await QaLogApi.create({ ...form })
    message.success('已保存')
    visible.value = false
    await getList()
  } finally {
    saving.value = false
  }
}

onMounted(getList)
</script>

<style scoped>
.snapshot {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  word-break: break-all;
}
</style>
