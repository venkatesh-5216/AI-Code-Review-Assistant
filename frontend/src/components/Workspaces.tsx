import { useState, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { api, errorMessage } from '../services/api'
import { useResource } from '../services/useResource'
import { downloadReport } from '../services/reportExport'
import type { Detail, Review } from '../types/api'

type Workspace = { id: number; name: string; owner: boolean }
type SharedReview = { id: number; name: string; score: number | null }

export default function Workspaces({ userId }: { userId: number }) {
  const [params, setParams] = useSearchParams()
  const [revision, refresh] = useState(0)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const teams = useResource<Workspace[]>('/workspaces?refresh=' + revision)
  const selected = teams.data?.find(team => String(team.id) === params.get('id'))

  async function submit(event: FormEvent<HTMLFormElement>, mode: 'create' | 'join') {
    event.preventDefault()
    const value = String(new FormData(event.currentTarget).get('value')).trim()
    setBusy(true)
    setError('')
    try {
      const { data } = mode === 'create' ? await api.post<Workspace>('/workspaces', { name: value })
        : await api.post<{ id: number }>('/workspaces/join/' + encodeURIComponent(value))
      refresh(value => value + 1)
      setParams({ id: String(data.id) })
    } catch (failure) { setError(errorMessage(failure)) }
    finally { setBusy(false) }
  }

  async function leave(team: Workspace) {
    setBusy(true)
    setError('')
    try {
      await api.delete(`/workspaces/${team.id}/members/${userId}`)
      refresh(value => value + 1)
      setParams({})
    } catch (failure) { setError(errorMessage(failure)) }
    finally { setBusy(false) }
  }

  return <><h1>Team workspaces</h1>
    <Link to={params.has('admin') ? '/workspaces' : '/workspaces?admin'}>{params.has('admin') ? 'Back to workspaces' : 'Admin dashboard'}</Link>
    {params.has('admin') ? <AdminOverview /> : <>
      <section className="panel report-section">
        <label>Workspace<select value={selected?.id ?? ''} onChange={event =>
          setParams(event.target.value ? { id: event.target.value } : {})}>
          <option value="">Choose a workspace</option>
          {teams.data?.map(team => <option key={team.id} value={team.id}>{team.name}</option>)}
        </select></label>
        {selected && !selected.owner && <button className="report-section" disabled={busy} onClick={() => leave(selected)}>Leave workspace</button>}
        <div className="source-versions report-section">
          <form onSubmit={event => submit(event, 'create')}><label>Workspace name<input name="value" maxLength={100} required /></label>
            <button disabled={busy}>Create workspace</button></form>
          <form onSubmit={event => submit(event, 'join')}><label>Invitation code<input name="value" maxLength={36} required /></label>
            <button disabled={busy}>Join workspace</button></form>
        </div>
        {(error || teams.error) && <p className="error" role="alert">{error || teams.error}</p>}
      </section>
      {selected && <SharedWorkspace key={selected.id} team={selected} />}
    </>}
  </>
}

function SharedWorkspace({ team }: { team: Workspace }) {
  const [revision, refresh] = useState(0)
  const [code, setCode] = useState('')
  const [opened, setOpened] = useState<Detail>()
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const reports = useResource<SharedReview[]>(`/workspaces/${team.id}/reviews?refresh=${revision}`)

  async function action(operation: () => Promise<void>) {
    setBusy(true)
    setError('')
    try { await operation() }
    catch (failure) { setError(errorMessage(failure)) }
    finally { setBusy(false) }
  }

  return <>
    {team.owner && <OwnerControls team={team} busy={busy} action={action} code={code} setCode={setCode}
      refresh={() => refresh(value => value + 1)} />}
    <section className="panel report-section"><h2>Shared reviews</h2>
      {reports.data?.length === 0 && <p>No reviews shared yet.</p>}
      <ul className="history-list">{reports.data?.map(report => <li key={report.id}>
        <span>{report.name} {report.score == null ? '' : `(${report.score}/100)`}</span>
        <button disabled={busy} onClick={() => action(async () => {
          setOpened(undefined)
          const { data } = await api.get<Detail>(`/workspaces/${team.id}/reviews/${report.id}`)
          setOpened(data)
        })}>Open review</button>
        {team.owner && <button disabled={busy} onClick={() => action(async () => {
          await api.delete(`/workspaces/${team.id}/reviews/${report.id}`)
          if (opened?.review.id === report.id) setOpened(undefined)
          refresh(value => value + 1)
        })}>Unshare</button>}
      </li>)}</ul>
      {(error || reports.error) && <p role="alert" className="error">{error || reports.error}</p>}
    </section>
    {opened && <section className="panel report-section"><h2>{opened.review.projectName}</h2>
      <p>{opened.review.summary}</p>
      <button type="button" onClick={() => downloadReport(opened, 'html')}>Download report</button>
      <ul className="comparison-findings">{opened.findings.map((finding, index) => <li key={index}>
        <strong>{finding.issue}</strong> <code>{finding.fileName}{finding.lineNumber == null ? '' : ':' + finding.lineNumber}</code>
        <p>{finding.explanation}</p><p>{finding.suggestion}</p>
      </li>)}</ul>
    </section>}
  </>
}

function OwnerControls({ team, busy, action, code, setCode, refresh }: {
  team: Workspace; busy: boolean; action: (operation: () => Promise<void>) => Promise<void>
  code: string; setCode: (value: string) => void; refresh: () => void
}) {
  const [memberRevision, setMemberRevision] = useState(0)
  const members = useResource<{ id: number; name: string }[]>(`/workspaces/${team.id}/members?refresh=${memberRevision}`)
  const reviews = useResource<Review[]>('/reviews')
  return <section className="panel report-section"><h2>Workspace sharing</h2>
    <button disabled={busy} onClick={() => action(async () => {
      const { data } = await api.post<{ code: string }>(`/workspaces/${team.id}/invites`)
      setCode(data.code)
    })}>Create single-use invitation</button>
    {code && <label>Share this code privately. It expires in 24 hours.<input readOnly value={code} /></label>}
    <form className="report-section" onSubmit={event => {
      event.preventDefault()
      const id = new FormData(event.currentTarget).get('review')
      void action(async () => { await api.put(`/workspaces/${team.id}/reviews/${id}`); refresh() })
    }}>
      <label>Share one of your recent reviews<select name="review" required><option value="">Choose a review</option>
        {reviews.data?.map(review => <option key={review.id} value={review.id}>{review.projectName} (#{review.id})</option>)}
      </select></label>
      <button disabled={busy}>Share review</button>
    </form>
    <h3>Members</h3>
    {members.data?.length === 0 && <p>No members yet.</p>}
    <ul className="history-list">{members.data?.map(member => <li key={member.id}><span>{member.name}</span>
      <button disabled={busy} onClick={() => action(async () => {
        await api.delete(`/workspaces/${team.id}/members/${member.id}`)
        setMemberRevision(value => value + 1)
      })}>Remove member</button>
    </li>)}</ul>
    {(reviews.error || members.error) && <p role="alert" className="error">{reviews.error || members.error}</p>}
  </section>
}

function AdminOverview() {
  const { data, error } = useResource<Record<'users' | 'reviews' | 'workspaces' | 'memberships', number>>('/admin/overview')
  return <section className="panel report-section"><h2>Admin dashboard</h2>
    {error && <p className="error" role="alert">{error}</p>}
    {!error && !data && <p role="status">Loading totals…</p>}
    {data && <dl className="metrics">{Object.entries(data).map(([name, count]) => <div key={name}>
      <dt>{name.charAt(0).toUpperCase() + name.slice(1)}</dt><dd>{count}</dd>
    </div>)}</dl>}
  </section>
}
