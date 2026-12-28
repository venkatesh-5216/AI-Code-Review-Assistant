import type { Finding } from '../types/api'

export function compareFindings(before: Finding[], after: Finding[]) {
  const matchedBefore = new Set<number>()
  const matchedAfter = new Set<number>()

  function match(includeLine: boolean) {
    const key = (finding: Finding) => JSON.stringify([
      finding.fileName, finding.analyzer, finding.issue, finding.severity,
      ...(includeLine ? [finding.lineNumber] : []),
    ])
    const available = new Map<string, number[]>()
    // Reverse input order so each pop selects the earliest remaining occurrence.
    for (let index = after.length - 1; index >= 0; index--) {
      if (matchedAfter.has(index)) continue
      const identity = key(after[index])
      const positions = available.get(identity)
      if (positions) positions.push(index)
      else available.set(identity, [index])
    }
    before.forEach((finding, index) => {
      if (matchedBefore.has(index)) return
      const counterpart = available.get(key(finding))?.pop()
      if (counterpart === undefined) return
      matchedBefore.add(index)
      matchedAfter.add(counterpart)
    })
  }

  match(true)
  match(false)
  return {
    resolved: before.filter((_, index) => !matchedBefore.has(index)),
    added: after.filter((_, index) => !matchedAfter.has(index)),
    unchanged: after.filter((_, index) => matchedAfter.has(index)),
  }
}
