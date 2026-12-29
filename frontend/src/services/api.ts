import axios from 'axios'

export const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api',
  timeout: 45_000,
})

export function errorMessage(error: unknown) {
  if (axios.isAxiosError(error)) {
    const detail = error.response?.data?.detail
    if (typeof detail === 'string' && detail) return detail
    if (error.code === 'ECONNABORTED' || error.code === 'ETIMEDOUT') {
      return 'The server took too long to respond. Please try again.'
    }
    if (!error.response || [502, 503, 504].includes(error.response.status)) {
      return 'The backend is unavailable. If you are running locally, check that the backend is running and that the frontend points to its port.'
    }
    if (error.response.status === 403 && error.config?.url === '/auth/register') {
      return 'The server refused account creation. For local setup, run the backend with PostgreSQL and without the bootstrap profile.'
    }
    if (error.response.status >= 500 && error.config?.url === '/auth/register') {
      return 'The server could not create the account. For local setup, check the backend logs and PostgreSQL connection.'
    }
    return (
      error.response?.status === 401 ? 'Sign in with valid credentials.' :
      error.response?.status === 413 ? 'The upload exceeds the size limit.' :
      error.response?.status === 400 ? 'Check the submitted fields and file limits.' :
      'The request failed. Please try again.'
    )
  }
  return 'Something went wrong. Please try again.'
}
