<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'

import { ApiError } from '@/api/http'
import { getMyBenefits } from '@/api/benefit'
import type { BenefitVO } from '@/types/api'
import { formatDateTime } from '@/utils/activity'

const loading = ref(false)
const benefits = ref<BenefitVO[]>([])

async function loadBenefits(): Promise<void> {
  loading.value = true
  try {
    const result = await getMyBenefits()
    benefits.value = result.data ?? []
  } catch (error) {
    ElMessage.error(error instanceof ApiError ? error.message : '权益加载失败')
  } finally {
    loading.value = false
  }
}

async function copyCode(code: string): Promise<void> {
  try {
    await navigator.clipboard.writeText(code)
    ElMessage.success('入场码已复制')
  } catch {
    ElMessage.error('复制失败，请手动选择')
  }
}

onMounted(() => {
  void loadBenefits()
})
</script>

<template>
  <main class="benefits-page">
    <header class="page-heading">
      <div>
        <h1>我的权益</h1>
        <p>报名成功或候补转正后发放的入场凭证</p>
      </div>
    </header>

    <el-card v-loading="loading" shadow="never">
      <el-empty v-if="!loading && benefits.length === 0" description="暂无有效权益" />
      <div v-else class="benefit-grid">
        <article v-for="benefit in benefits" :key="benefit.grantId" class="benefit-card">
          <div class="benefit-head">
            <el-tag type="success" size="small">有效</el-tag>
            <span class="benefit-type">入场凭证</span>
          </div>
          <h2>{{ benefit.activityName ?? `活动 ${benefit.activityId}` }}</h2>
          <div class="code-row">
            <code>{{ benefit.benefitCode }}</code>
            <el-button size="small" @click="copyCode(benefit.benefitCode)">复制</el-button>
          </div>
          <time>发放于 {{ formatDateTime(benefit.grantTime) }}</time>
        </article>
      </div>
    </el-card>
  </main>
</template>

<style scoped>
.benefits-page {
  max-width: 900px;
  margin: 0 auto;
  padding: 32px 5vw 60px;
}

.page-heading {
  margin-bottom: 20px;
}

.page-heading h1 {
  margin: 0 0 6px;
  color: #17213a;
  font-size: 24px;
}

.page-heading p {
  margin: 0;
  color: #667085;
  font-size: 13px;
}

.benefit-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: 16px;
}

.benefit-card {
  padding: 18px;
  border: 1px solid #e7ebf2;
  border-radius: 12px;
  background: #fbfcff;
}

.benefit-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.benefit-type {
  color: #98a2b3;
  font-size: 12px;
}

.benefit-card h2 {
  margin: 0 0 14px;
  color: #17213a;
  font-size: 15px;
  font-weight: 500;
}

.code-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 10px 12px;
  border-radius: 8px;
  background: #eef3ff;
}

.code-row code {
  color: #315bd9;
  font-size: 16px;
  letter-spacing: 2px;
}

.benefit-card time {
  display: block;
  margin-top: 12px;
  color: #98a2b3;
  font-size: 12px;
}
</style>
