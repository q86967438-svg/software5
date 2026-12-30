export function abnormalRate(result) {
  const total = result?.detail?.total
  return total > 0 ? (result.abnormalRecords?.length || 0) / total : null
}

export function trendAxis(trends) {
  const labels = new Map()
  for (const trend of trends) {
    for (const point of trend.points || []) labels.set(point.bucketStart, point.label)
  }
  const dates = [...labels.keys()].sort()
  return { dates, labels: dates.map((date) => labels.get(date)) }
}
