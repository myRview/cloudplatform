<script setup>
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import * as echarts from 'echarts/core'
import { BarChart } from 'echarts/charts'
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

echarts.use([
  BarChart,
  GridComponent,
  TooltipComponent,
  LegendComponent,
  CanvasRenderer,
])

const props = defineProps({
  days: { type: Array, default: () => [] },
  month: { type: String, default: '' },
  loading: { type: Boolean, default: false },
})

const chartRef = ref(null)
let chart = null
let resizeObserver = null

const list = computed(() =>
  (Array.isArray(props.days) ? props.days : []).map((item) => ({
    date: item?.date || '',
    day: Number(item?.day || 0),
    inputTokens: Number(item?.inputTokens || 0),
    outputTokens: Number(item?.outputTokens || 0),
    totalTokens: Number(item?.totalTokens || 0),
    requests: Number(item?.requests || 0),
  })),
)

const hasData = computed(() => list.value.some((item) => item.totalTokens > 0 || item.inputTokens > 0 || item.outputTokens > 0))

function formatNumber(value) {
  return Number(value || 0).toLocaleString('zh-CN')
}

function buildOption() {
  const days = list.value
  return {
    animationDuration: 450,
    grid: {
      top: 36,
      right: 20,
      bottom: 28,
      left: 56,
      containLabel: false,
    },
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      backgroundColor: '#ffffff',
      borderColor: '#e9edf5',
      textStyle: { color: '#1f2430', fontSize: 12 },
      formatter: (params) => {
        const item = days[params[0]?.dataIndex]
        if (!item) return ''
        return [
          `<div style="font-weight:600;margin-bottom:6px">${item.date}</div>`,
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
      type: 'category',
      data: days.map((item) => `${item.day}日`),
      axisLine: { lineStyle: { color: '#e9edf5' } },
      axisTick: { show: false },
      axisLabel: {
        color: '#8a90a0',
        fontSize: 11,
        interval: 'auto',
        hideOverlap: true,
      },
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: '#f0f2f6' } },
      axisLabel: {
        color: '#8a90a0',
        fontSize: 11,
        formatter: (value) => (value >= 1000 ? `${(value / 1000).toFixed(value >= 10000 ? 0 : 1)}k` : `${value}`),
      },
    },
    series: [
      {
        name: '输入 Token',
        type: 'bar',
        stack: 'tokens',
        barMaxWidth: 22,
        itemStyle: { color: '#4d6bfe' },
        emphasis: { focus: 'series' },
        data: days.map((item) => item.inputTokens),
      },
      {
        name: '输出 Token',
        type: 'bar',
        stack: 'tokens',
        barMaxWidth: 22,
        itemStyle: { color: '#22c3a8', borderRadius: [3, 3, 0, 0] },
        emphasis: { focus: 'series' },
        data: days.map((item) => item.outputTokens),
      },
    ],
  }
}

function resizeChart() {
  chart?.resize()
}

async function renderChart() {
  if (!hasData.value) return
  await nextTick()
  if (!chartRef.value) return
  if (!chart) {
    chart = echarts.init(chartRef.value)
    if (typeof ResizeObserver !== 'undefined') {
      resizeObserver = new ResizeObserver(resizeChart)
      resizeObserver.observe(chartRef.value)
    } else {
      // 兼容不支持 ResizeObserver 的 WebView / 旧浏览器
      window.addEventListener('resize', resizeChart)
    }
  }
  chart.resize()
  chart.setOption(buildOption(), true)
}

watch([list, hasData], () => {
  renderChart()
}, { deep: true })

onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  resizeObserver = null
  window.removeEventListener('resize', resizeChart)
  chart?.dispose()
  chart = null
})
</script>

<template>
  <div v-loading="loading" class="daily-chart">
    <div v-if="!hasData && !loading" class="chart-empty">
      <el-empty :description="`${month || '当前月份'}暂无 Token 消耗数据`" :image-size="80" />
    </div>
    <div v-show="hasData" ref="chartRef" class="chart-canvas" />
  </div>
</template>

<style scoped>
.daily-chart {
  min-height: 260px;
}

.chart-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 260px;
}

.chart-canvas {
  width: 100%;
  height: 300px;
}
</style>
