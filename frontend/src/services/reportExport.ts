import type { Detail } from '../types/api'

function reportSections({ review, findings, analysis }: Detail) {
  const sections = [{
    heading: 'Overview',
    lines: [
      `Created: ${review.createdAt}`,
      `Submission type: ${review.uploadType}`,
      review.summary,
      ...(review.qualityScore == null ? [] : [
        `Code quality score: ${review.qualityScore}/100 (12 points per error, 5 per warning, 1 per info finding)`,
      ]),
    ],
  }]
  const metrics = analysis?.metrics
  if (metrics) {
    sections.push({
      heading: 'Java complexity metrics',
      lines: [
        `Types: ${metrics.classes}`,
        `Methods: ${metrics.methods}`,
        `Cyclomatic complexity: ${metrics.cyclomaticComplexity}`,
        `Nonblank lines: ${metrics.linesOfCode}`,
        `Average method length: ${metrics.averageMethodLength.toFixed(1)} lines`,
        `Maintainability index: ${metrics.maintainabilityIndex === null ? 'Unavailable' : metrics.maintainabilityIndex + '/100'}`,
        `Parsed files: ${metrics.parsedFiles} of ${metrics.totalFiles}`,
      ],
    })
  }
  if (analysis?.spotbugsStatus) {
    sections.push({ heading: 'SpotBugs', lines: [analysis.spotbugsStatus] })
  }
  if (analysis?.aiStatus) {
    sections.push({
      heading: 'AI review',
      lines: [analysis.aiStatus, ...(analysis.aiSummary ? [analysis.aiSummary] : [])],
    })
  }
  if (analysis?.documentation) {
    sections.push({ heading: 'Generated source documentation', lines: [analysis.documentation] })
  }
  sections.push({ heading: `Findings (${findings.length})`, lines: findings.length ? [] : ['No findings.'] })
  return sections
}

function escapeHtml(text: string) {
  return text.replace(/[&<>]/g, character => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;' })[character]!)
}

function escapeMarkdown(text: string) {
  return text.replace(/[!"#$%&'()*+,\-./:;<=>?@[\\\]^_`{|}~]/g, '\\$&')
}

function findingLocation(finding: Detail['findings'][number]) {
  return finding.fileName + (finding.lineNumber === null ? '' : ':' + finding.lineNumber)
}

export function markdownReport(detail: Detail) {
  const sections = reportSections(detail).map(({ heading, lines }) =>
    [`## ${heading}`, ...lines.map(escapeMarkdown)].join('\n\n'))
  const findings = detail.findings.map(finding => [
    `### ${escapeMarkdown(`${finding.severity} · ${finding.analyzer} · ${finding.issue}`)}`,
    escapeMarkdown(findingLocation(finding)),
    escapeMarkdown(finding.explanation),
    escapeMarkdown(finding.suggestion),
  ].join('\n\n'))
  return [`# ${escapeMarkdown(detail.review.projectName).replace(/\s*\n\s*/g, ' ')}`, ...sections, ...findings].join('\n\n') + '\n'
}

export function htmlReport(detail: Detail) {
  const title = escapeHtml(detail.review.projectName)
  const sections = reportSections(detail).map(({ heading, lines }) =>
    `<section><h2>${heading}</h2>${lines.map(line => `<p>${escapeHtml(line)}</p>`).join('')}</section>`)
  const findings = detail.findings.map(finding => `<article>
    <h3>${escapeHtml(`${finding.severity} · ${finding.analyzer} · ${finding.issue}`)}</h3>
    <p><code>${escapeHtml(findingLocation(finding))}</code></p>
    <p>${escapeHtml(finding.explanation)}</p>
    <p>${escapeHtml(finding.suggestion)}</p>
  </article>`)
  return `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${title}</title>
<style>
  body { max-width: 52rem; margin: 2rem auto; padding: 0 1rem; color: #182033; font: 16px/1.5 system-ui, sans-serif; overflow-wrap: anywhere; }
  h2 { margin-top: 1.75rem; }
  h2, h3 { break-after: avoid; }
  p { white-space: pre-wrap; margin: .5rem 0; }
  article { border-top: 1px solid #ccd4df; margin-top: 1rem; padding-top: .5rem; }
  @media print { body { margin: 0; padding: 0; font-size: 11pt; } }
</style>
</head>
<body><main><h1>${title}</h1>${sections.join('')}${findings.join('')}</main></body>
</html>`
}

export function readmeSummary({ review, findings }: Detail) {
  const name = escapeMarkdown(review.projectName).replace(/\s*\n\s*/g, ' ')
  const lines = ['# ' + name, '## Code review summary', escapeMarkdown(review.summary)]
  if (review.qualityScore != null) lines.push(`Code quality score: ${review.qualityScore}/100`)
  lines.push('## Findings by severity', ...['ERROR', 'WARNING', 'INFO'].map(severity =>
    `- ${severity}: ${findings.filter(finding => finding.severity === severity).length}`))
  const priorities = ['ERROR', 'WARNING', 'INFO'].flatMap(severity =>
    findings.filter(finding => finding.severity === severity)).slice(0, 5)
  if (priorities.length) lines.push('## Suggested next steps', ...priorities.map(finding =>
    '- ' + escapeMarkdown(`${finding.issue} (${findingLocation(finding)})`).replace(/\s*\n\s*/g, ' ')))
  return lines.join('\n\n') + '\n'
}

export function downloadReport(detail: Detail, format: 'html' | 'md' | 'readme') {
  const content = format === 'html' ? htmlReport(detail) : format === 'readme' ? readmeSummary(detail) : markdownReport(detail)
  const type = format === 'html' ? 'text/html' : 'text/markdown'
  const url = URL.createObjectURL(new Blob([content], { type: type + ';charset=utf-8' }))
  const link = document.createElement('a')
  link.href = url
  link.download = format === 'readme' ? 'README.md' : `review-${detail.review.id}.${format}`
  document.body.append(link)
  link.click()
  link.remove()
  window.setTimeout(() => URL.revokeObjectURL(url), 1000)
}

export function printReport(detail: Detail) {
  const preview = window.open('', '_blank')
  if (!preview) return false
  preview.opener = null
  preview.document.open()
  preview.document.write(htmlReport(detail))
  preview.document.close()
  preview.print()
  return true
}
