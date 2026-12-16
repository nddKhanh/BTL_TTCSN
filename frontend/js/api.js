const API_BASE_URL = globalThis.APP_CONFIG?.API_BASE_URL || 'http://localhost:8081/api/v1';
let refreshInFlight = null;
let authRevision = 0;
let lastRefresh = null;

// Auth Token & User Helpers
function getAuthToken() {
  return localStorage.getItem('authToken');
}

function getAuthUser() {
  try {
    const user = localStorage.getItem('authUser');
    return user ? JSON.parse(user) : null;
  } catch (_) {
    return null;
  }
}

function setAuth(token, user, refreshToken = null) {
  authRevision++;
  lastRefresh = null;
  localStorage.setItem('authToken', token);
  localStorage.setItem('authUser', JSON.stringify(user));
  if (refreshToken) localStorage.setItem('refreshToken', refreshToken);
  else localStorage.removeItem('refreshToken');
}

function clearAuth() {
  authRevision++;
  lastRefresh = null;
  for (const key of ['authToken', 'authUser', 'refreshToken']) localStorage.removeItem(key);
}

async function readApiResult(response) {
  if (response.status === 204) return { success: true, data: null };
  try {
    return await response.json();
  } catch (_) {
    throw new Error('Phản hồi máy chủ không hợp lệ');
  }
}

async function refreshAuth() {
  if (!refreshInFlight) {
    const refreshToken = localStorage.getItem('refreshToken');
    const accessToken = getAuthToken();
    const revision = authRevision;
    if (!refreshToken) return false;
    refreshInFlight = (async () => {
      try {
        const response = await fetch(`${API_BASE_URL}/auth/refresh`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ refreshToken })
        });
        const result = await readApiResult(response);
        if (!response.ok || !result.success || !result.data?.accessToken || !result.data?.refreshToken) {
          throw new Error('Phiên đăng nhập đã hết hạn');
        }
        if (authRevision !== revision || localStorage.getItem('refreshToken') !== refreshToken) return false;
        setAuth(result.data.accessToken, result.data.user, result.data.refreshToken);
        lastRefresh = { from: accessToken, to: result.data.accessToken };
        return true;
      } catch (_) {
        if (authRevision === revision && localStorage.getItem('refreshToken') === refreshToken) clearAuth();
        return false;
      }
    })().finally(() => { refreshInFlight = null; });
  }
  return refreshInFlight;
}

async function logout() {
  const refreshToken = localStorage.getItem('refreshToken');
  clearAuth();
  if (refreshToken) {
    try {
      await fetch(`${API_BASE_URL}/auth/logout`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken })
      });
    } catch (_) { /* local logout must always succeed */ }
  }
  window.location.href = 'index.html';
}

async function fetchAPI(endpoint, options = {}, retried = false) {
  try {
    const token = getAuthToken();
    const headers = { ...options.headers };

    if (options.body != null) {
      headers['Content-Type'] = 'application/json';
    }

    if (token) {
      headers['Authorization'] = `Bearer ${token}`;
    }

    const response = await fetch(`${API_BASE_URL}${endpoint}`, {
      ...options,
      headers
    });

    const result = await readApiResult(response);
    const publicAuth = /^\/auth\/(?:login|register|refresh|forgot-password|reset-password|verify-email|resend-verification)(?:[/?]|$)/.test(endpoint);
    if (response.status === 401 && !retried && !publicAuth && localStorage.getItem('refreshToken')) {
      if ((lastRefresh?.from === token && lastRefresh.to === getAuthToken()) || await refreshAuth()) {
        return fetchAPI(endpoint, options, true);
      }
    }
    if (!response.ok || !result.success) {
      throw new Error(result.message || 'Có lỗi xảy ra!');
    }
    return result.data;
  } catch (error) {
    console.error(`[API Error] ${endpoint}:`, error);
    throw error;
  }
}

async function logoutAll() {
  try {
    await fetchAPI('/auth/logout-all', { method: 'POST' });
  } finally {
    clearAuth();
    window.location.href = 'login.html';
  }
}

// Global Currency Formatter for VND
function formatVND(amount) {
  return new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND' }).format(amount || 0);
}

function escapeHtml(value) {
  const element = document.createElement('div');
  element.textContent = value == null ? '' : String(value);
  return element.innerHTML;
}

function showToast(message, type = 'success') {
  let container = document.getElementById('toastContainer');
  if (!container) {
    container = document.createElement('div');
    container.id = 'toastContainer';
    container.className = 'toast-container';
    container.setAttribute('aria-live', 'polite');
    document.body.appendChild(container);
  }

  const toast = document.createElement('div');
  toast.className = `toast toast-${type}`;
  toast.textContent = message;
  container.appendChild(toast);

  requestAnimationFrame(() => toast.classList.add('visible'));
  window.setTimeout(() => {
    toast.classList.remove('visible');
    window.setTimeout(() => toast.remove(), 250);
  }, 2800);
}

// Render dynamic User Header state
function renderHeaderAuth() {
  const user = getAuthUser();
  const navContainer = document.querySelector('.nav-links');
  if (!navContainer) return;

  const existingAuthGroup = document.getElementById('navAuthGroup');
  if (existingAuthGroup) existingAuthGroup.remove();

  const authDiv = document.createElement('div');
  authDiv.id = 'navAuthGroup';
  authDiv.style.display = 'inline-flex';
  authDiv.style.alignItems = 'center';
  authDiv.style.gap = '12px';

  if (user) {
    const isAdmin = user.role === 'ADMIN';
    authDiv.innerHTML = `
      <a href="my-orders.html" class="nav-link" style="color:var(--primary-red); font-weight:bold;">📦 Đơn của tôi</a>
      ${isAdmin ? '<a href="admin.html" class="nav-link" style="color:darkblue; font-weight:bold;">⚙️ Admin</a>' : ''}
      <span style="font-size:14px; font-weight:600; color:#333;">👤 ${escapeHtml(user.fullName)}</span>
      <button onclick="logout()" style="background:none; border:1px solid #ccc; padding:4px 10px; border-radius:4px; cursor:pointer; font-size:13px;">Đăng xuất</button>
    `;
  } else {
    authDiv.innerHTML = `
      <a href="login.html" class="nav-link">Đăng nhập</a>
      <a href="register.html" class="nav-link" style="background:var(--primary-red); color:#fff; padding:6px 14px; border-radius:4px; text-decoration:none;">Đăng ký</a>
    `;
  }

  navContainer.appendChild(authDiv);
}

document.addEventListener('DOMContentLoaded', () => {
  renderHeaderAuth();
});