import axios from 'axios';

const api = axios.create({
  baseURL: import.meta.env.VITE_API_URL || '/api',
  headers: { 'Content-Type': 'application/json' },
});

export function errorMessage(error) {
  return error.response?.data?.message || error.message || 'The request could not be completed.';
}

export default api;
