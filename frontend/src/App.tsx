import { lazy, Suspense, useEffect, useState, type FormEvent, type ReactNode } from 'react'
import { BrowserRouter, Link, Navigate, NavLink, Outlet, Route, Routes, useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { ArrowRight, CodeXml, FileCode2, LayoutDashboard, LogOut, Moon, Plus, Sun, UserRound } from 'lucide-react'
import { api, errorMessage } from './services/api'
import { demoProjectName, runDemoReview } from './services/demoReview'
import { downloadReport, printReport } from './services/reportExport'
import ReviewComparison from './components/ReviewComparison'
import Workspaces from './components/Workspaces'
import { useResource } from './services/useResource'
import type { Detail, Profile, Review, Session } from './types/api'
import './index.css'

const SourceEditor = lazy(() => import('./components/SourceEditor'))
const SourceDiff = lazy(() => import('./components/SourceDiff'))

const sourceLanguages = {
  java: { label: 'Java', filename: 'Main.java', extensions: /\.java$/i },
  python: { label: 'Python', filename: 'main.py', extensions: /\.py$/i },
  javascript: { label: 'JavaScript', filename: 'main.js', extensions: /\.(js|mjs|cjs)$/i },
}

const submissionTypes = [
  ['PASTE', 'Pasted code'], ['FILES', 'Source files'], ['ZIP', 'ZIP project'], ['GITHUB', 'GitHub repository'],
]

const qualityScoreGuide = 'Starts at 100. Each error deducts 12 points, each warning 5, and each info finding 1. A score reflects the findings reported by the selected analyzers.'

type AuthMode = 'login' | 'register' | 'forgot-password' | 'reset-password'

const authLabels: Record<AuthMode, string> = {
  login: 'Sign in', register: 'Create an account',
  'forgot-password': 'Request a reset link', 'reset-password': 'Set a new password',
}

function Brand() {
  return <Link to="/" className="brand"><CodeXml aria-hidden="true" /> AI Code Review Assistant</Link>
}

function App() {
  const [user, setUser] = useState<Profile | null>(null)
  const [dark, setDark] = useState(() => localStorage.getItem('theme') !== 'light')
  const [sessionNotice, setSessionNotice] = useState('')
  useEffect(() => {
    document.documentElement.dataset.theme = dark ? 'dark' : 'light'
    localStorage.setItem('theme', dark ? 'dark' : 'light')
  }, [dark])
  useEffect(() => {
    const interceptor = api.interceptors.response.use(response => response, error => {
      if (error.response?.status === 401 && error.config?.headers?.Authorization) {
        delete api.defaults.headers.common.Authorization
        setUser(null)
        setSessionNotice('Your session expired. Sign in again.')
      }
      return Promise.reject(error)
    })
    return () => api.interceptors.response.eject(interceptor)
  }, [])
  function signIn(session: Session) {
    api.defaults.headers.common.Authorization = 'Bearer ' + session.accessToken
    setUser(session.user)
    setSessionNotice('')
  }
  async function signOut() {
    await api.post('/auth/logout')
    delete api.defaults.headers.common.Authorization
    setSessionNotice('')
    setUser(null)
  }
  const theme = <button type="button" className="icon" aria-label={dark ? 'Use light theme' : 'Use dark theme'}
    onClick={() => setDark(value => !value)}>{dark ? <Sun /> : <Moon />}</button>

  return <BrowserRouter>
    <Routes>
      <Route element={<><header className="top"><Brand /><div className="row">{theme}<Link to={user ? '/dashboard' : '/login'}>{user ? 'Dashboard' : 'Sign in'}</Link></div></header><Outlet /></>}>
        <Route index element={<main className="landing">
          <h1>AI Code Review Assistant</h1>
          <p>Review Java, Python, and JavaScript. Paste code or upload files to get findings with source locations and suggested fixes.</p>
          <Link className="button" to={user ? '/reviews/new' : '/register'}>Start a review <ArrowRight size={18} /></Link>
        </main>} />
        {Object.keys(authLabels).map(key => <Route key={key} path={key} element={
          <AuthPage key={key} mode={key as AuthMode} onLogin={signIn} notice={key === 'login' ? sessionNotice : ''} />
        } />)}
      </Route>
      <Route element={user ? <Workspace theme={theme} user={user} onSignOut={signOut} /> : <Navigate to="/login" replace />}>
        <Route path="dashboard" element={<Dashboard />} />
        <Route path="reviews/new" element={<NewReview dark={dark} />} />
        <Route path="reviews" element={<ReviewsRoute />} />
        <Route path="reviews/:id" element={<ReviewDetail />} />
        <Route path="workspaces" element={user && <Workspaces userId={user.id} />} />
        <Route path="profile" element={user && <ProfilePage user={user} onUpdate={setUser} />} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  </BrowserRouter>
}

function AuthPage({ mode, onLogin, notice }: { mode: AuthMode; onLogin: (session: Session) => void; notice: string }) {
  const navigate = useNavigate()
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')
  const [busy, setBusy] = useState(false)
  const [token] = useState(() => new URLSearchParams(window.location.hash.slice(1)).get('token'))
  useEffect(() => {
    if (mode === 'reset-password' && window.location.hash) {
      window.history.replaceState(window.history.state, '', window.location.pathname)
    }
  }, [mode])
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = Object.fromEntries(new FormData(event.currentTarget))
    setError('')
    setSuccess('')
    if ((mode === 'register' || mode === 'reset-password') && data.password !== data.confirmPassword) {
      setError('Passwords do not match.')
      return
    }
    setBusy(true)
    try {
      if (mode === 'login') {
        const { data: session } = await api.post<Session>('/auth/login', data)
        onLogin(session)
        navigate('/dashboard', { replace: true })
      } else if (mode === 'forgot-password') {
        await api.post('/auth/forgot-password', data)
        setSuccess('If an account exists for that email, a reset link will be sent.')
      } else {
        await api.post('/auth/' + mode, mode === 'reset-password' ? { ...data, token } : data)
        navigate('/login', { replace: true })
      }
    } catch (failure) {
      setError(errorMessage(failure))
    } finally {
      setBusy(false)
    }
  }
  return <main className="auth panel">
    <h1>{authLabels[mode]}</h1>
    {notice && <p role="status">{notice}</p>}
    <form onSubmit={submit}>
      {mode === 'register' && <label>Full name<input name="name" maxLength={100} autoComplete="name" required /></label>}
      {mode !== 'reset-password' && <label>Email address<input type="email" name="email" maxLength={254} autoComplete="email" required /></label>}
      {mode !== 'forgot-password' && <label>Password<input type="password" name="password" maxLength={72}
        minLength={mode === 'login' ? undefined : 12} autoComplete={mode === 'login' ? 'current-password' : 'new-password'} required /></label>}
      {(mode === 'register' || mode === 'reset-password') && <label>Confirm password
        <input type="password" name="confirmPassword" minLength={12} maxLength={72} autoComplete="new-password" required />
      </label>}
      {mode === 'reset-password' && !token && <p role="alert">Open the password reset link from your email.</p>}
      {error && <p className="error" role="alert">{error}</p>}
      {success && <p role="status">{success}</p>}
      <button disabled={busy || (mode === 'reset-password' && !token)}>{busy ? 'Working…' : authLabels[mode]}</button>
    </form>
    <div className="row auth-links">{mode === 'login' ? <>
      <Link to="/register">Create an account</Link><Link to="/forgot-password">Forgot password?</Link>
    </> : <Link to="/login">Back to sign in</Link>}</div>
  </main>
}

function Workspace({ theme, user, onSignOut }: { theme: ReactNode; user: Profile; onSignOut: () => Promise<void> }) {
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  async function logout() {
    setError('')
    setBusy(true)
    try { await onSignOut() } catch (failure) { setError(errorMessage(failure)) } finally { setBusy(false) }
  }
  return <div className="workspace">
    <aside><Brand /><nav aria-label="Workspace">
      <NavLink to="/dashboard"><LayoutDashboard size={18} /> Dashboard</NavLink>
      <NavLink to="/reviews/new"><Plus size={18} /> New review</NavLink>
      <NavLink to="/reviews" end><FileCode2 size={18} /> Review history</NavLink>
      <NavLink to="/workspaces"><FileCode2 size={18} /> Team workspaces</NavLink>
      <NavLink to="/profile"><UserRound size={18} /> Profile</NavLink>
    </nav></aside>
    <div className="body"><header className="top"><span>{user.name}</span><div className="row">{theme}
      <button className="icon" aria-label="Sign out" disabled={busy} onClick={logout}><LogOut /></button>
    </div></header>
    {error && <p role="alert" className="error content">{error}</p>}
    <main className="content"><Outlet /></main></div>
  </div>
}

function Dashboard() {
  const [type, setType] = useState('')
  const { data, error } = useResource<Review[]>('/reviews?type=' + type)
  const repository = useResource<{ repository: string; reviews: number; average: number | null; latest: string }[]>('/repository-analytics')
  const scores = data?.flatMap(review => review.qualityScore == null ? [] : [review.qualityScore]) ?? []
  const average = scores.length ? Math.round(scores.reduce((total, score) => total + score, 0) / scores.length) : null
  return <><div className="heading"><h1>Dashboard</h1><Link className="button" to="/reviews/new"><Plus size={18} /> New review</Link></div>
    <section className="panel"><h2>Recent reviews</h2>
      <label>Submission type<select value={type} onChange={event => setType(event.target.value)}>
        <option value="">All types</option>
        {submissionTypes.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
      </select></label>
      {!!data?.length && <dl className="metrics report-section">
        <div><dt>Reviews shown</dt><dd>{data.length}</dd></div>
        <div><dt>Findings in these reviews</dt><dd>{data.reduce((total, review) => total + review.findingCount, 0)}</dd></div>
        <div><dt>Average quality score</dt><dd>{average === null ? 'Unavailable' : average + '/100'}</dd></div>
      </dl>}
      {error ? <p role="alert" className="error">{error}</p> : !data ? <p role="status">Loading reviews…</p> :
        data.length === 0 ? <p>Submit source code to see your first review here.</p> :
        <ul className="reviews">{data.map(review => <li key={review.id}><Link to={'/reviews/' + review.id}>
          <FileCode2 size={20} /><span><strong>{review.projectName}</strong><small>{new Date(review.createdAt).toLocaleString()}</small></span>
          <span>{review.findingCount} findings{review.qualityScore != null && <small>{review.qualityScore}/100</small>}</span><ArrowRight size={16} />
        </Link></li>)}</ul>}
    </section>
    <section className="panel report-section"><h2>Repository analytics</h2>
      {repository.error && <p className="error" role="alert">{repository.error}</p>}
      {repository.data?.length === 0 && <p>Import a public GitHub repository to see its review totals and average score here.</p>}
      {repository.data?.length ? <table className="comparison-table">
        <thead><tr><th scope="col">Repository</th><th scope="col">Reviews</th><th scope="col">Average score</th><th scope="col">Latest review</th></tr></thead>
        <tbody>{repository.data.map(item => <tr key={item.repository}><th scope="row">{item.repository}</th>
          <td>{item.reviews}</td><td>{item.average == null ? 'Unavailable' : item.average + '/100'}</td>
          <td>{new Date(item.latest).toLocaleDateString()}</td></tr>)}</tbody>
      </table> : null}
    </section></>
}

function reviewId(value: string | null) {
  return value && /^[1-9][0-9]*$/.test(value) && Number.isSafeInteger(Number(value)) ? Number(value) : undefined
}

function ReviewsRoute() {
  const [params] = useSearchParams()
  const before = reviewId(params.get('before'))
  const after = reviewId(params.get('after'))
  if (params.has('after')) {
    return before && after && before !== after
      ? <ComparisonPage before={before} after={after} />
      : <p>Select two different reviews from <Link to="/reviews">review history</Link>.</p>
  }
  return <HistoryPage key={before ?? 'history'} before={before} />
}

function ComparisonPage({ before, after }: { before: number; after: number }) {
  const baseline = useResource<Detail>('/reviews/' + before)
  const comparison = useResource<Detail>('/reviews/' + after)
  if (baseline.error || comparison.error) {
    return <><p className="error" role="alert">{baseline.error || comparison.error}</p>
      <Link to="/reviews">Back to review history</Link></>
  }
  if (!baseline.data || !comparison.data) return <p role="status">Loading reviews to compare…</p>
  return <ReviewComparison before={baseline.data} after={comparison.data} />
}

function HistoryPage({ before }: { before?: number }) {
  const [search, setSearch] = useState({ query: '', type: '', page: 0 })
  const [revision, setRevision] = useState(0)
  const [removing, setRemoving] = useState<number | null>(null)
  const [error, setError] = useState('')
  const params = new URLSearchParams({ q: search.query, type: search.type, page: String(search.page) })
  const result = useResource<Review[]>('/reviews?' + params + '&refresh=' + revision)

  async function remove(review: Review) {
    if (!window.confirm('Delete the review for ' + review.projectName + '?')) return
    setRemoving(review.id)
    setError('')
    try {
      await api.delete('/reviews/' + review.id)
      if (result.data?.length === 1 && search.page > 0) {
        setSearch(value => ({ ...value, page: value.page - 1 }))
      } else {
        setRevision(value => value + 1)
      }
    } catch (failure) {
      setError(errorMessage(failure))
    } finally {
      setRemoving(null)
    }
  }

  return <><h1>{before ? 'Choose a review to compare' : 'Review history'}</h1>
    {before && <p>Choose the later version of the project. <Link to="/reviews">Cancel comparison</Link></p>}
    <section className="panel">
    <form onSubmit={event => {
      event.preventDefault()
      const data = new FormData(event.currentTarget)
      setSearch({ query: String(data.get('query')).trim(), type: String(data.get('type')), page: 0 })
    }}>
      <label>Project name<input name="query" type="search" maxLength={120} /></label>
      <label>Submission type<select name="type">
        <option value="">All types</option>
        {submissionTypes.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
      </select></label>
      <button>Search</button>
    </form>
    {(error || result.error) && <p role="alert" className="error">{error || result.error}</p>}
    {!result.data && !result.error && <p role="status">Loading reviews…</p>}
    {result.data?.length === 0 && <p>No reviews match this search.</p>}
    <ul className="history-list">{result.data?.map(review => <li key={review.id}>
      <Link to={'/reviews/' + review.id}>{review.projectName}</Link>
      <span>{new Date(review.createdAt).toLocaleString()} · {review.findingCount} findings</span>
      {before ? (
        review.id === before ? <span>Baseline review</span> :
          <Link className="button" to={`/reviews?before=${before}&after=${review.id}`}
            aria-label={'Compare with ' + review.projectName}>Compare</Link>
      ) : <button type="button" disabled={removing !== null} onClick={() => void remove(review)}
        aria-label={'Delete review for ' + review.projectName}>Delete</button>}
    </li>)}</ul>
    <div className="row">
      <button type="button" disabled={!search.page || removing !== null} onClick={() =>
        setSearch(value => ({ ...value, page: value.page - 1 }))}>Previous</button>
      <button type="button" disabled={result.data?.length !== 50 || removing !== null} onClick={() =>
        setSearch(value => ({ ...value, page: value.page + 1 }))}>Next</button>
    </div>
  </section></>
}

function NewReview({ dark }: { dark: boolean }) {
  const [mode, setMode] = useState<'paste' | 'upload' | 'github' | 'compare'>('paste')
  const [code, setCode] = useState('')
  const [beforeCode, setBeforeCode] = useState('')
  const [afterCode, setAfterCode] = useState('')
  const [previewDiff, setPreviewDiff] = useState(false)
  const [language, setLanguage] = useState<keyof typeof sourceLanguages>('java')
  const [fileName, setFileName] = useState(sourceLanguages.java.filename)
  const [files, setFiles] = useState<File[]>([])
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [sampleBusy, setSampleBusy] = useState(false)
  const [sampleError, setSampleError] = useState('')
  const analyzers = useResource<{ spotBugsConfigured: boolean; openAiConfigured: boolean }>('/reviews/analyzers')
  const navigate = useNavigate()
  async function runSample() {
    setSampleBusy(true)
    setSampleError('')
    try {
      const id = await runDemoReview('before')
      navigate('/reviews/' + id, { state: { sample: true } })
    } catch (failure) {
      setSampleError(errorMessage(failure))
    } finally {
      setSampleBusy(false)
    }
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    if (busy || sampleBusy) return
    setBusy(true)
    setError('')
    try {
      if ((mode === 'paste' || mode === 'compare') && !sourceLanguages[language].extensions.test(fileName)) {
        setError(`Use a ${sourceLanguages[language].label} filename, such as ${sourceLanguages[language].filename}.`)
        return
      }
      if (mode === 'compare') {
        if (!beforeCode.trim() || !afterCode.trim()) { setError('Enter both versions of the source code.'); return }
        const { data } = await api.post<{ beforeId: number; afterId: number }>('/reviews/compare', {
          projectName: form.get('projectName'), fileName, before: beforeCode, after: afterCode,
        }, { timeout: 120_000 })
        navigate(`/reviews?before=${data.beforeId}&after=${data.afterId}`)
        return
      }
      if (mode === 'upload') {
        if (files.length === 0) { setError('Choose source files or a ZIP project.'); return }
        for (const file of files) form.append('files', file)
      } else if (mode === 'paste' && !code.trim()) {
        setError('Enter source code in the editor.')
        return
      }
      const aiReview = form.get('aiReview') === 'on'
      form.set('aiReview', String(aiReview))
      const endpoint = mode === 'upload' ? '/reviews' : '/reviews/' + mode
      const payload = mode === 'upload' ? form : { ...Object.fromEntries(form), ...(mode === 'paste' ? { code } : {}), aiReview }
      const { data } = await api.post<Detail>(endpoint, payload, { timeout: 90_000 })
      navigate('/reviews/' + data.review.id)
    } catch (failure) {
      setError(errorMessage(failure))
    } finally {
      setBusy(false)
    }
  }
  return <><h1>New review</h1>
    <section className="panel report-section">
      <h2>Try the multilingual sample</h2>
      <p>Review three prepared Java, Python, and JavaScript files, then compare the original findings with a fixed version.</p>
      <button type="button" disabled={busy || sampleBusy} onClick={runSample}>
        {sampleBusy ? 'Reviewing sample…' : 'Run sample review'}
      </button>
      {sampleError && <p className="error" role="alert">{sampleError}</p>}
    </section>
    <form className="panel" onSubmit={submit}>
    <label>Project name<input name="projectName" maxLength={mode === 'compare' ? 110 : 120} required /></label>
    <fieldset><legend>Source</legend><div className="row">
      <label className="choice"><input type="radio" checked={mode === 'paste'} onChange={() => setMode('paste')} /> Paste code</label>
      <label className="choice"><input type="radio" checked={mode === 'upload'} onChange={() => setMode('upload')} /> Upload files</label>
      <label className="choice"><input type="radio" checked={mode === 'github'} onChange={() => setMode('github')} /> GitHub repository</label>
      <label className="choice"><input type="radio" checked={mode === 'compare'} onChange={() => setMode('compare')} /> Compare code versions</label>
    </div></fieldset>
    {(mode === 'paste' || mode === 'compare') && <>
      <label>Language<select value={language} onChange={event => {
        const selected = event.target.value as keyof typeof sourceLanguages
        setLanguage(selected)
        setFileName(sourceLanguages[selected].filename)
      }}>
        {Object.entries(sourceLanguages).map(([value, item]) => <option key={value} value={value}>{item.label}</option>)}
      </select></label>
      <label>File name<input name="fileName" value={fileName} onChange={event => setFileName(event.target.value)} maxLength={120} required /></label>
    </>}
    {mode === 'paste' && <>
      <div className="editor"><Suspense fallback={<p role="status">Loading editor…</p>}>
        <SourceEditor language={language} dark={dark} code={code} onChange={setCode} />
      </Suspense></div>
    </>}
    {mode === 'upload' && <div className="drop" onDragOver={event => event.preventDefault()} onDrop={event => {
      event.preventDefault(); setFiles(Array.from(event.dataTransfer.files))
    }}>
      <label>Drop Java, Python, or JavaScript files, or one ZIP
        <input type="file" accept=".java,.py,.js,.mjs,.cjs,.zip" multiple onChange={event => setFiles(Array.from(event.target.files ?? []))} />
      </label>
      {files.length > 0 && <p>{files.map(file => file.name).join(', ')}</p>}
    </div>}
    {mode === 'github' && <label>Public GitHub repository
      <input name="repository" placeholder="owner/repository" maxLength={200} aria-describedby="github-import-help" required />
      <small id="github-import-help">Enter a repository URL or owner/repository. The default branch is reviewed within the ZIP upload limits.</small>
    </label>}
    {mode === 'compare' && <>
      <div className="source-versions">
        <label>Before<textarea value={beforeCode} onChange={event => setBeforeCode(event.target.value)}
          maxLength={262144} rows={9} spellCheck={false} required /></label>
        <label>After<textarea value={afterCode} onChange={event => setAfterCode(event.target.value)}
          maxLength={262144} rows={9} spellCheck={false} required /></label>
      </div>
      <button type="button" aria-expanded={previewDiff} disabled={!beforeCode.trim() || !afterCode.trim()}
        onClick={() => setPreviewDiff(value => !value)}>{previewDiff ? 'Hide code diff' : 'Preview code diff'}</button>
      {previewDiff && <div className="editor"><Suspense fallback={<p role="status">Loading code diff…</p>}>
        <SourceDiff before={beforeCode} after={afterCode} language={language} dark={dark} />
      </Suspense></div>}
    </>}
    {analyzers.data?.spotBugsConfigured === false && (mode !== 'paste' || language === 'java') &&
      <p>SpotBugs is skipped until an isolated Docker worker is configured. The other Java analyzers can still run.</p>}
    {mode !== 'compare' && (analyzers.data?.openAiConfigured === false
      ? <p>AI review is skipped until an OpenAI API key is configured on the backend.</p>
      : <label className="choice"><input type="checkbox" name="aiReview" disabled={!analyzers.data} />
        Include an AI review (sends submitted source to OpenAI)</label>)}
    {error && <p className="error" role="alert">{error}</p>}
    <button disabled={busy || sampleBusy}>{busy ? 'Analyzing…' : mode === 'compare' ? 'Analyze both versions' : 'Run analysis'}</button>
  </form></>
}

function ReviewDetail() {
  const { id } = useParams()
  const { data, error } = useResource<Detail>('/reviews/' + id)
  const [analyzer, setAnalyzer] = useState('')
  const [exportError, setExportError] = useState('')
  const [mail, setMail] = useState({ busy: false, sent: false, error: '' })
  const [demoBusy, setDemoBusy] = useState(false)
  const [demoError, setDemoError] = useState('')
  const location = useLocation()
  const navigate = useNavigate()
  if (error) return <p className="error" role="alert">{error}</p>
  if (!data) return <p role="status">Loading review…</p>
  const isDemo = location.state?.sample === true && data.review.projectName === demoProjectName
  const baselineId = data.review.id
  async function emailReport() {
    setMail({ busy: true, sent: false, error: '' })
    try {
      await api.post('/reviews/' + baselineId + '/email')
      setMail({ busy: false, sent: true, error: '' })
    } catch (failure) {
      setMail({ busy: false, sent: false, error: errorMessage(failure) })
    }
  }
  async function compareSample() {
    setDemoBusy(true)
    setDemoError('')
    try {
      const fixedId = await runDemoReview('after')
      navigate(`/reviews?before=${baselineId}&after=${fixedId}`)
    } catch (failure) {
      setDemoError(errorMessage(failure))
    } finally {
      setDemoBusy(false)
    }
  }
  const metrics = data.analysis?.metrics
  const findings = data.findings.filter(finding => !analyzer || finding.analyzer === analyzer)
  return <><Link to="/reviews">Back to history</Link><h1>{data.review.projectName}</h1>
    <p>{data.review.summary}</p>
    {data.review.qualityScore != null && <section className="panel report-section">
      <h2>Code quality score</h2>
      <div className="row"><meter min={0} max={100} value={data.review.qualityScore} aria-label="Code quality score" />
        <strong>{data.review.qualityScore}/100</strong></div>
      <p>{qualityScoreGuide}</p>
    </section>}
    <div className="row report-section">
      <Link to={`/reviews?before=${baselineId}`}>Compare with another review</Link>
      {isDemo && <button type="button" disabled={demoBusy} onClick={compareSample}>
        {demoBusy ? 'Reviewing fixed sample…' : 'Run fixed sample and compare'}
      </button>}
    </div>
    {demoError && <p className="error" role="alert">{demoError}</p>}
    <div className="row report-section" role="group" aria-label="Export full report">
      <button type="button" onClick={() => setExportError(printReport(data) ? '' : 'Allow pop-ups to open the PDF print dialog.')}>Save as PDF</button>
      <button type="button" onClick={() => downloadReport(data, 'html')}>Download HTML</button>
      <button type="button" onClick={() => downloadReport(data, 'md')}>Download Markdown</button>
      <button type="button" onClick={() => downloadReport(data, 'readme')}>Download README summary</button>
      <button type="button" disabled={mail.busy || mail.sent} onClick={emailReport}>Email me the report link</button>
    </div>
    {exportError && <p className="error" role="alert">{exportError}</p>}
    {mail.error && <p className="error" role="alert">{mail.error}</p>}
    {mail.sent && <p role="status">Report link sent to your account email.</p>}
    {metrics && <section className="panel report-section"><h2>Java complexity metrics</h2>
      <dl className="metrics">
        <div><dt>Types</dt><dd>{metrics.classes}</dd></div>
        <div><dt>Methods</dt><dd>{metrics.methods}</dd></div>
        <div><dt>Cyclomatic complexity</dt><dd>{metrics.cyclomaticComplexity}</dd></div>
        <div><dt>Nonblank lines</dt><dd>{metrics.linesOfCode}</dd></div>
        <div><dt>Average method length</dt><dd>{metrics.averageMethodLength.toFixed(1)} lines</dd></div>
        <div><dt>Maintainability index</dt><dd>{metrics.maintainabilityIndex === null ? 'Unavailable' : metrics.maintainabilityIndex + '/100'}</dd></div>
      </dl>
      {metrics.parsedFiles < metrics.totalFiles && <p>Parsed {metrics.parsedFiles} of {metrics.totalFiles} files.</p>}
    </section>}
    {data.analysis?.spotbugsStatus && <p>SpotBugs {data.analysis.spotbugsStatus === 'NOT_CONFIGURED'
      ? 'skipped because the isolated Docker worker is not configured.'
      : analysisStatus(data.analysis.spotbugsStatus)}</p>}
    {data.analysis?.aiStatus && <section className="panel report-section"><h2>AI review</h2>
      <p>{data.analysis.aiSummary || (data.analysis.aiStatus === 'NOT_CONFIGURED'
        ? 'Skipped because an OpenAI API key is not configured on the backend.'
        : analysisStatus(data.analysis.aiStatus))}</p>
    </section>}
    {data.analysis?.documentation && <details className="panel report-section"><summary>Generated source documentation</summary>
      <pre className="documentation">{data.analysis.documentation}</pre>
    </details>}
    <label className="report-section">Filter findings by analyzer
      <select value={analyzer} onChange={event => setAnalyzer(event.target.value)}>
        <option value="">All analyzers</option>
        {Array.from(new Set(data.findings.map(finding => finding.analyzer))).map(name =>
          <option key={name}>{name}</option>)}
      </select>
    </label>
    {findings.length > 0 && <FindingDistribution findings={findings} />}
    {findings.length === 0 && <p>No findings to display.</p>}
    <div className="findings">{findings.map((finding, index) => <article className="panel" key={index}>
      <div className="row"><span className={'severity ' + finding.severity.toLowerCase()}>{finding.severity}</span><span>{finding.analyzer}</span><h2>{finding.issue}</h2></div>
      <code>{finding.fileName}{finding.lineNumber === null ? '' : ':' + finding.lineNumber}</code>
      <p>{finding.explanation}</p><p>{finding.suggestion}</p>
    </article>)}</div>
  </>
}

function FindingDistribution({ findings }: { findings: Detail['findings'] }) {
  const severity = ['ERROR', 'WARNING', 'INFO']
  const counts = severity.map(label => ({
    label, count: findings.filter(finding => finding.severity === label).length,
  }))
  return <figure className="report-section">
    <figcaption>Findings by severity</figcaption>
    <div className="severity-track" aria-hidden="true">
      {counts.filter(item => item.count > 0).map(item =>
        <span className={item.label.toLowerCase()} key={item.label}
          style={{ flexGrow: item.count }} />)}
    </div>
    <div className="row">{counts.map(item => <span key={item.label}>{item.label} {item.count}</span>)}</div>
  </figure>
}

function analysisStatus(status: string) {
  const labels: Record<string, string> = {
    COMPLETE: 'Completed',
    NOT_REQUESTED: 'Skipped for this submission', FAILED: 'Unable to complete',
    SOURCE_LIMIT: 'Skipped because the source exceeds the AI review size limit',
    TIMED_OUT: 'Timed out', COMPILATION_FAILED: 'Could not compile the submitted Java sources',
    UNSUPPORTED_FILENAME: 'Skipped because a source filename is unsupported',
  }
  return labels[status] ?? 'Unavailable'
}

function ProfilePage({ user, onUpdate }: { user: Profile; onUpdate: (profile: Profile) => void }) {
  const [notice, setNotice] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setBusy(true)
    setNotice('')
    setError('')
    try {
      const { data } = await api.patch<Profile>('/auth/profile', Object.fromEntries(new FormData(event.currentTarget)))
      onUpdate(data)
      setNotice('Profile saved.')
    } catch (failure) {
      setError(errorMessage(failure))
    } finally {
      setBusy(false)
    }
  }
  return <><h1>Profile</h1><form className="panel" onSubmit={submit}>
    <label>Name<input name="name" defaultValue={user.name} maxLength={100} required /></label>
    <label>Email<input type="email" value={user.email} readOnly /></label>
    {error && <p className="error" role="alert">{error}</p>}
    {notice && <p role="status">{notice}</p>}
    <button disabled={busy}>{busy ? 'Saving…' : 'Save profile'}</button>
  </form></>
}

export default App
