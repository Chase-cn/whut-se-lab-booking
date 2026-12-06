// 后端 LocalDateTime 序列化为 ISO 字符串（如 2026-12-11T12:24:20），
// 页面展示时统一把 T 换成空格，并去掉可能的小数秒。
export function fmtTime(value) {
  if (!value) return ''
  return String(value).replace('T', ' ').replace(/\.\d+$/, '')
}

// LocalDate / date 字符串：只保证没有 T，null 显示为空
export function fmtDate(value) {
  if (!value) return ''
  return String(value).replace('T', ' ').slice(0, 10)
}
