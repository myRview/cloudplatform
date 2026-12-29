<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts/core'
import { BarChart, PieChart } from 'echarts/charts'
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

echarts.use([
  BarChart,
  PieChart,
  GridComponent,
  TooltipComponent,
  LegendComponent,
  CanvasRenderer,
])

const props = defineProps({
  byModel: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
})

const PALETTE = [
  '#4d6bfe', '#22c3a8', '#f5a623', '#a86bff',
  '#ef6c8a', '#5b8ff9', '#8d9db6', '#f0b429',
]

const barRef = ref(null)
const pieRef = ref(null)
let barChart = null
let pieChart = null
let resizeObserver = null

const models = computed(() =>
  (Array.isArray(props.byModel) ? props.byModel : [])
    .map((item) => ({
      modelName: item.modelName || '未知模型',
      requests: Number(item.requests || 0),
      inputTokens: Number(item.inputTokens || 0),
      outputTokens: Number(item.outputTokens || 0),
      totalTokens: Number(item.totalTokens || 0),
    }))
    .sort((a, b) => b.totalTokens - a.totalTokens),
)

const hasData = computed(() => models.value.length > 0)

function formatNumber(value) {
  return Number(value || 0).toLocaleString('zh-CN')
}

function buildBarOption() {
  const list = models.value
  const maxNameLength = Math.max(...list.map((item) => item.modelName.length), 6)
  return {
    color: PALETTE,
    animationDuration: 450,
    grid: {
      top: 36,
      right: 24,
      bottom: 8,
      left: Math.min(Math.max(maxNameLength * 8 + 20, 96), 180),
      containLabel: false,
    },
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      backgroundColor: '#ffffff',
      borderColor: '#e9edf5',
      textStyle: { color: '#1f2430', fontSize: 12 },
      formatter: (params) => {
        const item = list[params[0]?.dataIndex]
        if (!item) return ''
        return [
          `<div style="font-weight:600;margin-bottom:6px">${item.modelName}</div>`,
          `输入 Token：${formatNumber(item.inputTokens)}`,
          `输出 Token：${formatNumber(item.outputTokens)}`,
          `合计 Token：${formatNumber(item.totalTokens)}`,
          `问答次数：${formatNumber(item.requests)}`,
        ].join('<br/>')
      },
    },
    legend: {
      top: 0,
      right: 8,
      itemWidth: 10,
      itemHeight: 10,
      textStyle: { color: '#8a90a0', fontSize: 12 },
    },
    xAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: '#f0f2f6' } },
      axisLabel: {
        color: '#8a90a0',
        fontSize: 11,
        formatter: (value) => (value >= 1000 ? `${(value / 1000).toFixed(value >= 10000 ? 0 : 1)}k` : `${value}`),
      },
    },
    yAxis: {
      type: 'category',
      inverse: true,
      data: list.map((item) => item.modelName),
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { color: '#4d5568', fontSize: 12 },
    },
    series: [
      {
        name: '输入 Token',
        type: 'bar',
        stack: 'tokens',
        barMaxWidth: 22,
        itemStyle: { color: '#4d6bfe', borderRadius: [0, 0, 0, 0] },
        emphasis: { focus: 'series' },
        data: list.map((item) => item.inputTokens),
      },
      {
        name: '输出 Token',
        type: 'bar',
        stack: 'tokens',
        barMaxWidth: 22,
        itemStyle: { color: '#22c3a8', borderRadius: [0, 4, 4, 0] },
        emphasis: { focus: 'series' },
        data: list.map((item) => item.outputTokens),
      },
    ],
  }
}

function buildPieOption() {
  const list = models.value
  return {
    color: PALETTE,
    animationDuration: 450,
    tooltip: {
      trigger: 'item',
      backgroundColor: '#ffffff',
      borderColor: '#e9edf5',
      textStyle: { color: '#1f2430', fontSize: 12 },
      formatter: (params) =>
        `${params.name}<br/>合计 Token：${formatNumber(params.value)}（${params.percent}%）`,
    },
    legend: {
      bottom: 0,
      left: 'center',
      itemWidth: 10,
      itemHeight: 10,
      textStyle: { color: '#8a90a0', fontSize: 11 },
      type: 'scroll',
    },
    series: [
      {
        name: '模型 Token 占比',
        type: 'pie',
        radius: ['48%', '70%'],
        center: ['50%', '46%'],
        avoidLabelOverlap: true,
        itemStyle: { borderColor: '#ffffff', borderWidth: 2, borderRadius: 4 },
        label: { show: false },
        emphasis: { scale: true },
        data: list.map((item) => ({ name: item.modelName, value: item.totalTokens })),
      },
    ],
  }
}

function renderCharts() {
  if (!barRef.value || !pieRef.value) return
  barChart = barChart || echarts.init(barRef.value)
  pieChart = pieChart || echarts.init(pieRef.value)
  barChart.setOption(buildBarOption(), true)
  pieChart.setOption(buildPieOption(), true)
}

function resizeCharts() {
  barChart?.resize()
  pieChart?.resize()
}

function init() {
  renderCharts()
  if (typeof ResizeObserver !== 'undefined') {
    resizeObserver = new ResizeObserver(resizeCharts)
    if (barRef.value) resizeObserver.observe(barRef.value)
    if (pieRef.value) resizeObserver.observe(pieRef.value)
  } else {
    window.addEventListener('resize', resizeCharts)
  }
}

watch(
  models,
  async () => {
    await nextTick()
    if (hasData.value) renderCharts()
  },
  { deep: true },
)

onMounted(init)

onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  window.removeEventListener('resize', resizeCharts)
  barChart?.dispose()
  pieChart?.dispose()
  barChart = null
  pieChart = null
})
</script>

<template>
  <div v-loading="loading" class="token-chart">
    <div v-if="!hasData && !loading" class="chart-empty">
      <el-empty description="暂无模型 Token 消耗数据" :image-size="80" />
    </div>
    <div v-show="hasData" class="chart-grid">
      <div class="chart-block">
        <div class="chart-title">输入 / 输出 Token 分布</div>
        <div ref="barRef" class="chart-canvas chart-canvas-bar" />
      </div>
      <div class="chart-block">
        <div class="chart-title">模型消耗占比</div>
        <div ref="pieRef" class="chart-canvas chart-canvas-pie" />
      </div>
    </div>
  </div>
</template>

<style scoped>
.token-chart {
  min-height: 260px;
}

.chart-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 260px;
}

.chart-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.65fr) minmax(0, 1fr);
  gap: 20px;
  align-items: start;
}

.chart-block {
  min-width: 0;
}

.chart-title {
  font-size: 13px;
  font-weight: 500;
  color: #4d5568;
  margin-bottom: 8px;
}

.chart-canvas {
  width: 100%;
}

.chart-canvas-bar {
  height: 300px;
}

.chart-canvas-pie {
  height: 300px;
}

@media (max-width: 960px) {
  .chart-grid {
    grid-template-columns: minmax(0, 1fr);
    gap: 24px;
  }
}
</style>
