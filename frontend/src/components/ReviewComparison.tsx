import { Link } from 'react-router-dom'
import { compareFindings } from '../services/reviewComparison'
import type { Detail, Finding } from '../types/api'

const severities = ['ERROR', 'WARNING', 'INFO']

function change(before: number, after: number) {
  const delta = after - before
  return delta > 0 ? '+' + delta : String(delta)
}

function FindingList({ findings, empty }: { findings: Finding[]; empty: string }) {
  return findings.length === 0 ? <p>{empty}</p> : <ul className="comparison-findings">
    {findings.map((finding, index) => <li key={index}>
      <strong>{finding.issue}</strong> <span className={'severity ' + finding.severity.toLowerCase()}>{finding.severity}</span>
      <p>{finding.analyzer} <code>{finding.fileName}{finding.lineNumber === null ? '' : ':' + finding.lineNumber}</code></p>
      <p>{finding.explanation}</p>
    </li>)}
  </ul>
}

export default function ReviewComparison({ before, after }: { before: Detail; after: Detail }) {
  const { resolved, added, unchanged } = compareFindings(before.findings, after.findings)
  const beforeMetrics = before.analysis?.metrics
  const afterMetrics = after.analysis?.metrics
  const javaMetrics = beforeMetrics && afterMetrics ? [
    { label: 'Cyclomatic complexity', before: beforeMetrics.cyclomaticComplexity, after: afterMetrics.cyclomaticComplexity },
    { label: 'Nonblank lines', before: beforeMetrics.linesOfCode, after: afterMetrics.linesOfCode },
    { label: 'Maintainability index', before: beforeMetrics.maintainabilityIndex, after: afterMetrics.maintainabilityIndex },
  ] : []
  const settingsDiffer = before.analysis?.aiStatus !== after.analysis?.aiStatus
    || before.analysis?.spotbugsStatus !== after.analysis?.spotbugsStatus
    || beforeMetrics?.totalFiles !== afterMetrics?.totalFiles

  return <>
    <h1>Compare reviews</h1>
    <section className="panel report-section" aria-label="Reviews being compared">
      <dl className="metrics">
        <div><dt>Before</dt><dd><Link to={'/reviews/' + before.review.id}>{before.review.projectName}</Link></dd>
          <dd><small>{new Date(before.review.createdAt).toLocaleString()}</small></dd></div>
        <div><dt>After</dt><dd><Link to={'/reviews/' + after.review.id}>{after.review.projectName}</Link></dd>
          <dd><small>{new Date(after.review.createdAt).toLocaleString()}</small></dd></div>
      </dl>
      <div className="row">
        <Link to={`/reviews?before=${before.review.id}`}>Choose a different review</Link>
        <Link to={`/reviews?before=${after.review.id}&after=${before.review.id}`}>Swap order</Link>
      </div>
    </section>
    {settingsDiffer && <p role="status">Analyzer status or Java file coverage differs between these reviews. Check both reports before attributing changes to code fixes.</p>}
    <p>Compare submissions of the same files. Findings are matched by file, analyzer, rule, and severity, even when line numbers move.</p>
    <section className="panel report-section">
      <h2>Severity counts</h2>
      <table className="comparison-table">
        <thead><tr><th scope="col">Severity</th><th scope="col">Before</th><th scope="col">After</th><th scope="col">Change</th></tr></thead>
        <tbody>{severities.map(severity => {
          const previous = before.findings.filter(finding => finding.severity === severity).length
          const current = after.findings.filter(finding => finding.severity === severity).length
          return <tr key={severity}><th scope="row">{severity}</th><td>{previous}</td><td>{current}</td><td>{change(previous, current)}</td></tr>
        })}
        {before.review.qualityScore != null && after.review.qualityScore != null && <tr>
          <th scope="row">Quality score</th><td>{before.review.qualityScore}/100</td><td>{after.review.qualityScore}/100</td>
          <td>{change(before.review.qualityScore, after.review.qualityScore)}</td>
        </tr>}</tbody>
      </table>
    </section>
    {javaMetrics.length > 0 && <section className="panel report-section">
      <h2>Java complexity metrics</h2>
      <table className="comparison-table">
        <thead><tr><th scope="col">Metric</th><th scope="col">Before</th><th scope="col">After</th><th scope="col">Change</th></tr></thead>
        <tbody>{javaMetrics.map(metric => <tr key={metric.label}>
          <th scope="row">{metric.label}</th><td>{metric.before ?? 'Unavailable'}</td><td>{metric.after ?? 'Unavailable'}</td>
          <td>{metric.before === null || metric.after === null ? 'Unavailable' : change(metric.before, metric.after)}</td>
        </tr>)}</tbody>
      </table>
    </section>}
    <section className="panel report-section"><h2>Resolved ({resolved.length})</h2>
      <FindingList findings={resolved} empty="No findings disappeared." />
    </section>
    <section className="panel report-section"><h2>New ({added.length})</h2>
      <FindingList findings={added} empty="No new findings." />
    </section>
    <details className="panel report-section"><summary>Still reported ({unchanged.length})</summary>
      <FindingList findings={unchanged} empty="No findings in common." />
    </details>
  </>
}
