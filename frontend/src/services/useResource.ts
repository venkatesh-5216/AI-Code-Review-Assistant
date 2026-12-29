import { useEffect, useState } from 'react'
import { api, errorMessage } from './api'

export function useResource<T>(path: string): { data?: T; error?: string } {
  const [state, setState] = useState<{ path: string; data?: T; error?: string }>()
  useEffect(() => {
    const request = new AbortController()
    api.get<T>(path, { signal: request.signal }).then(
      response => setState({ path, data: response.data }),
      failure => { if (!request.signal.aborted) setState({ path, error: errorMessage(failure) }) },
    )
    return () => request.abort()
  }, [path])
  return state?.path === path ? state : {}
}
