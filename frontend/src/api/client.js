import axios from 'axios';

const baseURL = import.meta.env.VITE_API_BASE_URL || '/api';
export const TOKEN_KEY = 'fulfilliq_access_token';

export const apiClient = axios.create({
  baseURL,
  timeout: 60000,
  headers: {
    'Content-Type': 'application/json',
  },
});

apiClient.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY);
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

apiClient.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error?.response?.status === 401 && !error.config?.url?.includes('/auth/login')) {
      window.dispatchEvent(new CustomEvent('fulfilliq:unauthorized'));
    }
    return Promise.reject(error);
  }
);

export function extractApiError(error) {
  if (error?.response?.data) {
    const data = error.response.data;
    return {
      status: data.status || error.response.status,
      message: data.message || 'We could not complete this request. Please try again.',
      fieldErrors: data.fieldErrors || null,
    };
  }
  if (error?.code === 'ECONNABORTED') {
    return {
      status: 0,
      message: 'The service is taking longer than expected to respond. Please retry shortly.',
      fieldErrors: null,
    };
  }
  return {
    status: 0,
    message: 'Unable to reach FulfillIQ services right now. Please check your connection.',
    fieldErrors: null,
  };
}
