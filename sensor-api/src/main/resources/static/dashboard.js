(() => {
  'use strict';

  const POLL_MS = 5000;
  const SPARKLINE_MAX_POINTS = 20;
  const TOKEN_KEY = 'industrialsense_token';

  const TYPE_COLOR = {
    TEMPERATURE: 'var(--cat-blue)',
    HUMIDITY: 'var(--cat-orange)',
    VIBRATION: 'var(--cat-aqua)',
    THREAD_TENSION: 'var(--cat-yellow)',
    RPM: 'var(--cat-magenta)',
    POWER_CONSUMPTION: 'var(--cat-violet)',
  };

  const state = {
    token: sessionStorage.getItem(TOKEN_KEY),
    history: new Map(), // sensorId -> [{t, v}]
    pollHandle: null,
  };

  const el = {
    loginScreen: document.getElementById('login-screen'),
    loginForm: document.getElementById('login-form'),
    loginError: document.getElementById('login-error'),
    app: document.getElementById('app'),
    connDot: document.getElementById('conn-dot'),
    connLabel: document.getElementById('conn-label'),
    lastUpdated: document.getElementById('last-updated'),
    logoutBtn: document.getElementById('logout-btn'),
    kpiSensors: document.getElementById('kpi-sensors'),
    kpiAnomalies: document.getElementById('kpi-anomalies'),
    kpiAlerts: document.getElementById('kpi-alerts'),
    sensorGrid: document.getElementById('sensor-grid'),
    readingsBody: document.getElementById('readings-body'),
    anomaliesBody: document.getElementById('anomalies-body'),
    alertsBody: document.getElementById('alerts-body'),
  };

  async function apiFetch(path, options = {}) {
    const headers = Object.assign({ 'Content-Type': 'application/json' }, options.headers || {});
    if (state.token) {
      headers['Authorization'] = `Bearer ${state.token}`;
    }
    const res = await fetch(path, Object.assign({}, options, { headers }));
    if (res.status === 401) {
      const err = new Error('Unauthorized');
      err.unauthorized = true;
      throw err;
    }
    if (!res.ok) {
      throw new Error(`Request failed: ${res.status}`);
    }
    return res.json();
  }

  function showApp() {
    el.loginScreen.hidden = true;
    el.app.hidden = false;
  }

  function showLogin(message) {
    stopPolling();
    state.token = null;
    sessionStorage.removeItem(TOKEN_KEY);
    el.app.hidden = true;
    el.loginScreen.hidden = false;
    if (message) {
      el.loginError.textContent = message;
      el.loginError.hidden = false;
    } else {
      el.loginError.hidden = true;
    }
  }

  function setConnection(ok) {
    el.connDot.className = 'conn-dot ' + (ok ? 'ok' : 'bad');
    el.connLabel.textContent = ok ? 'Live' : 'Disconnected';
    if (ok) {
      el.lastUpdated.textContent = 'Updated ' + new Date().toLocaleTimeString();
    }
  }

  function pushHistory(sensorId, value, timestamp) {
    if (value == null) return;
    const points = state.history.get(sensorId) || [];
    points.push({ t: timestamp, v: value });
    while (points.length > SPARKLINE_MAX_POINTS) points.shift();
    state.history.set(sensorId, points);
  }

  function sparklineSvg(points, isAnomaly) {
    const w = 200, h = 36, pad = 3;
    if (points.length < 2) {
      return `<svg class="sparkline" viewBox="0 0 ${w} ${h}"></svg>`;
    }
    const values = points.map((p) => p.v);
    const min = Math.min(...values), max = Math.max(...values);
    const span = max - min || 1;
    const stepX = (w - pad * 2) / (points.length - 1);
    const coords = values.map((v, i) => {
      const x = pad + i * stepX;
      const y = h - pad - ((v - min) / span) * (h - pad * 2);
      return `${x.toFixed(1)},${y.toFixed(1)}`;
    });
    const stroke = isAnomaly ? 'var(--critical)' : 'var(--good)';
    return `<svg class="sparkline" viewBox="0 0 ${w} ${h}" preserveAspectRatio="none">
      <polyline points="${coords.join(' ')}" fill="none" stroke="${stroke}"
        stroke-width="2" stroke-linecap="round" stroke-linejoin="round" />
    </svg>`;
  }

  function renderSensorCard(sensor) {
    const isAnomaly = !!sensor.isAnomaly;
    const points = state.history.get(sensor.id) || [];
    const color = TYPE_COLOR[sensor.type] || 'var(--text-muted)';
    const value = sensor.latestValue != null ? sensor.latestValue.toFixed(2) : '—';

    const card = document.createElement('div');
    card.className = 'sensor-card' + (isAnomaly ? ' anomaly' : '');
    card.innerHTML = `
      <div class="sensor-card-head">
        <span class="sensor-name">${escapeHtml(sensor.name)}</span>
        <span class="type-tag" style="background:${color}">${escapeHtml(sensor.type)}</span>
      </div>
      <span class="sensor-location">${escapeHtml(sensor.location)}</span>
      <div class="sensor-value-row">
        <span class="sensor-value">${value}</span>
        <span class="sensor-unit">${escapeHtml(sensor.unit || '')}</span>
      </div>
      <span class="status-badge ${isAnomaly ? 'critical' : 'good'}">
        ${isAnomaly ? '▲ ANOMALY' : '● NORMAL'}
      </span>
      ${sparklineSvg(points, isAnomaly)}
    `;
    return card;
  }

  function renderSensors(sensors) {
    el.sensorGrid.innerHTML = '';
    const sorted = [...sensors].sort((a, b) => a.name.localeCompare(b.name));
    for (const sensor of sorted) {
      pushHistory(sensor.id, sensor.latestValue, sensor.latestTimestamp);
      el.sensorGrid.appendChild(renderSensorCard(sensor));
    }
    el.kpiSensors.textContent = sensors.length;
    el.kpiAnomalies.textContent = sensors.filter((s) => s.isAnomaly).length;
    renderReadingsTable(sorted);
  }

  function renderReadingsTable(sortedSensors) {
    if (sortedSensors.length === 0) {
      el.readingsBody.innerHTML = '<tr><td colspan="6" class="empty-row">No sensors yet</td></tr>';
      return;
    }
    el.readingsBody.innerHTML = sortedSensors.map((s) => {
      const isAnomaly = !!s.isAnomaly;
      const value = s.latestValue != null ? `${s.latestValue.toFixed(2)} ${escapeHtml(s.unit || '')}` : '—';
      return `
        <tr>
          <td>${escapeHtml(s.name)}</td>
          <td>${escapeHtml(s.type)}</td>
          <td>${escapeHtml(s.location)}</td>
          <td>${value}</td>
          <td><span class="status-badge ${isAnomaly ? 'critical' : 'good'}">${isAnomaly ? '▲ ANOMALY' : '● NORMAL'}</span></td>
          <td>${formatTime(s.latestTimestamp)}</td>
        </tr>
      `;
    }).join('');
  }

  function renderAnomalies(page) {
    const rows = page.content || [];
    if (rows.length === 0) {
      el.anomaliesBody.innerHTML = '<tr><td colspan="3" class="empty-row">No anomalies yet</td></tr>';
      return;
    }
    el.anomaliesBody.innerHTML = rows.map((r) => `
      <tr>
        <td>${escapeHtml(r.sensorName)}</td>
        <td>${r.value != null ? r.value.toFixed(2) : '—'}</td>
        <td>${formatTime(r.timestamp)}</td>
      </tr>
    `).join('');
  }

  function renderAlerts(page) {
    const rows = page.content || [];
    el.kpiAlerts.textContent = page.totalElements != null ? page.totalElements : rows.length;
    if (rows.length === 0) {
      el.alertsBody.innerHTML = '<tr><td colspan="4" class="empty-row">No alerts yet</td></tr>';
      return;
    }
    el.alertsBody.innerHTML = rows.map((r) => `
      <tr>
        <td>${escapeHtml(r.sensorName)}</td>
        <td><span class="sev-badge sev-${escapeHtml(r.severity)}">${escapeHtml(r.severity)}</span></td>
        <td><span class="status-pill ${escapeHtml(r.status)}">${escapeHtml(r.status)}</span></td>
        <td>${formatTime(r.createdAt)}</td>
      </tr>
    `).join('');
  }

  function formatTime(iso) {
    if (!iso) return '—';
    return new Date(iso).toLocaleTimeString();
  }

  function escapeHtml(str) {
    const div = document.createElement('div');
    div.textContent = str == null ? '' : String(str);
    return div.innerHTML;
  }

  async function refresh() {
    try {
      const [overview, anomalies, alerts] = await Promise.all([
        apiFetch('/api/sensors/overview'),
        apiFetch('/api/anomalies?size=10'),
        apiFetch('/api/alerts?size=10'),
      ]);
      renderSensors(overview.data || []);
      renderAnomalies(anomalies.data || {});
      renderAlerts(alerts.data || {});
      setConnection(true);
    } catch (err) {
      if (err.unauthorized) {
        showLogin('Session expired — please sign in again.');
        return;
      }
      setConnection(false);
    }
  }

  function startPolling() {
    refresh();
    state.pollHandle = setInterval(refresh, POLL_MS);
  }

  function stopPolling() {
    if (state.pollHandle) {
      clearInterval(state.pollHandle);
      state.pollHandle = null;
    }
  }

  el.loginForm.addEventListener('submit', async (e) => {
    e.preventDefault();
    const username = document.getElementById('username').value;
    const password = document.getElementById('password').value;
    try {
      const res = await fetch('/api/auth/login', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username, password }),
      });
      const body = await res.json();
      if (!res.ok || !body.success) {
        throw new Error(body.message || 'Login failed');
      }
      state.token = body.data.token;
      sessionStorage.setItem(TOKEN_KEY, state.token);
      showApp();
      startPolling();
    } catch (err) {
      el.loginError.textContent = err.message || 'Login failed';
      el.loginError.hidden = false;
    }
  });

  el.logoutBtn.addEventListener('click', () => showLogin());

  // Bootstrap: reuse an existing session token if present.
  if (state.token) {
    showApp();
    startPolling();
  }
})();
