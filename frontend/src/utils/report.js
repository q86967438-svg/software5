export function publishBlocker(report, input) {
  if (!input.trim()) return '请填写健康建议'
  if (input !== report.advice) return '建议尚未保存，请先保存草稿再发布'
  if (!Number.isInteger(report.version)) return '缺少报告版本，请刷新后重试'
  return ''
}
