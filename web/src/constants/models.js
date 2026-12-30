/**
 * 对话模型选项，与后端 ModelEnum 的 modeCode 保持一致。
 * /agent/chat 要求 model 必填；/agent/usage/model 的 model 可选（不传返回全部模型）。
 */
export const MODEL_OPTIONS = [
  { value: 'deepseek-v4.1-flash-1017', label: 'deepseek-v4.1-flash-1017', supportsTemperature: true },
  { value: 'qwen4-max', label: 'Qwen4 Max', supportsTemperature: true },
  { value: 'glm-5.4', label: 'GLM 5.4', supportsTemperature: true },
  { value: 'kimi-k3.1-pro', label: 'Kimi K3.1 Pro', supportsTemperature: false },
]

export function getModelLabel(code) {
  return MODEL_OPTIONS.find((item) => item.value === code)?.label || code || ''
}
