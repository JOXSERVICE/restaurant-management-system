import axios from 'axios';

const api = axios.create({
  baseURL: import.meta.env.VITE_API_URL || '/api',
  headers: { 'Content-Type': 'application/json' },
});

api.interceptors.request.use((config) => {
  const session = sessionStorage.getItem('restaurant-admin-session');
  if (session) {
    try {
      const { token } = JSON.parse(session);
      if (token) config.headers.Authorization = `Bearer ${token}`;
    } catch {
      sessionStorage.removeItem('restaurant-admin-session');
    }
  }
  return config;
});

export function errorMessage(error) {
  return error.response?.data?.message || error.message || 'The request could not be completed.';
}

export function requireArray(data, resource) {
  if (!Array.isArray(data)) {
    throw new Error(`${resource} API returned an unexpected response. Check VITE_API_URL and the backend API.`);
  }
  return data;
}

export default api;
