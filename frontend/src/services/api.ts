import axios from 'axios'

export const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api',
  timeout: 45_000,
})

export function errorMessage(error: unknown) {
  if (axios.isAxiosError(error)) {
    return error.response?.data?.detail ?? (
      error.response?.status === 401 ? 'Sign in with valid credentials.' :
      error.response?.status === 413 ? 'The upload exceeds the size limit.' :
      error.response?.status === 400 ? 'Check the submitted fields and file limits.' :
      'The request failed. Please try again.'
    )
  }
  return 'Something went wrong. Please try again.'
}
