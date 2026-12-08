import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link, Navigate, useNavigate } from 'react-router-dom';
import api, { errorMessage } from './api.js';

const SESSION_KEY = 'restaurant-admin-session';
const STATUS_LABELS = {
  NEW: 'Pending',
  PREPARING: 'Preparing',
  READY: 'Ready',
  PAID: 'Completed',
  CANCELLED: 'Cancelled',
};
const EDITABLE_STATUSES = ['CANCELLED'];

function getSession() {
  try {
    const session = JSON.parse(sessionStorage.getItem(SESSION_KEY));
    return session?.username ? session : null;
  } catch {
    sessionStorage.removeItem(SESSION_KEY);
    return null;
  }
}

function listFromResponse(data) {
  if (Array.isArray(data)) return data;
  for (const key of ['orders', 'content', 'results', 'data']) {
    if (Array.isArray(data?.[key])) return data[key];
  }
  throw new Error('Orders API returned an unexpected response. Check the configured API URL.');
}

function normalizeType(value) {
  const type = String(value || '').toUpperCase().replace(/[\s-]+/g, '_');
  if (type.includes('TAKEAWAY')) return 'TAKEAWAY';
  if (type.includes('DINE')) return 'DINE_IN';
  return value || 'Unknown';
}

function normalizeStatus(value) {
  const status = String(value || 'NEW').toUpperCase().replace(/[\s-]+/g, '_');
  if (status === 'COMPLETED') return 'PAID';
  if (status === 'PENDING') return 'NEW';
  return status;
}

function normalizeItem(item, row = {}) {
  return {
    id: item?.itemID ?? item?.itemid ?? item?.itemId ?? item?.item_id ?? row.itemID ?? row.itemid ?? row.item_id,
    name: item?.itemNameSnapshot ?? item?.name ?? item?.itemName ?? item?.item_name ?? row.itemName ?? row.item_name ?? 'Menu item',
    price: Number(item?.unitPrice ?? item?.price ?? item?.itemPrice ?? item?.item_price ?? row.itemPrice ?? row.item_price ?? 0),
    quantity: Number(item?.quantity ?? row.quantity ?? 1),
    lineTotal: Number(item?.lineTotal ?? 0),
  };
}

function normalizeOrders(data) {
  const groups = new Map();
  for (const row of listFromResponse(data)) {
    const id = row.orderId ?? row.orderid ?? row.orderID ?? row.id;
    if (id == null) continue;
    const key = String(id);
    const order = groups.get(key) || {
      id: key,
      type: normalizeType(row.orderType ?? row.order_type ?? row.type),
      status: normalizeStatus(row.status),
      total: Number(row.total ?? row.amount ?? 0),
      tableNumber: row.tableNumber ?? row.table_number ?? null,
      pickupTime: row.pickupAt ?? row.pickupTime ?? row.pickup_time ?? null,
      createdAt: row.createdAt ?? row.created_at ?? null,
      customerName: row.customerName ?? row.customer_name ?? row.customer?.name ?? '—',
      customerId: row.customerId ?? row.customer_id ?? row.customer?.customerID ?? null,
      items: [],
    };
    const nestedItems = Array.isArray(row.items) ? row.items : Array.isArray(row.menuItems) ? row.menuItems : null;
    if (nestedItems) {
      order.items.push(...nestedItems.map((item) => normalizeItem(item, row)));
    } else if (row.item_name || row.itemName || row.itemid || row.item_id) {
      order.items.push(normalizeItem(null, row));
    }
    if (row.orderType || row.order_type) order.type = normalizeType(row.orderType ?? row.order_type);
    if (row.status) order.status = normalizeStatus(row.status);
    if (row.total != null) order.total = Number(row.total);
    groups.set(key, order);
  }
  return [...groups.values()].map((order) => ({
    ...order,
    items: order.items.filter((item, index, items) =>
      item.id == null || items.findIndex((candidate) => String(candidate.id) === String(item.id)) === index),
  }));
}

function money(value) {
  const currencyCode = import.meta.env.VITE_CURRENCY_CODE || 'EGP';
  return new Intl.NumberFormat(undefined, {
    style: 'currency',
    currency: currencyCode,
    maximumFractionDigits: 2,
  }).format(Number(value || 0));
}

function orderTypeLabel(type) {
  return type === 'DINE_IN' ? 'Dine in' : type === 'TAKEAWAY' ? 'Takeaway' : type;
}

function statusLabel(status) {
  return STATUS_LABELS[status] || status;
}

function formatDate(value) {
  if (!value) return '—';
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? String(value) : date.toLocaleString();
}

export function RequireAdmin({ children, roles }) {
  const session = getSession();
  if (!session) return <Navigate to="/staff/login" replace />;
  if (roles && !roles.includes(session.role)) return <Navigate to="/403" replace />;
  return children;
}

export function AdminLogin() {
  const navigate = useNavigate();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  if (getSession()) {
    const role = getSession().role;
    const home = role === 'CHEF' ? '/staff/kitchen' : role === 'CASHIER'
      ? '/staff/cashier' : role === 'MANAGER' ? '/staff/menu' : '/staff/admin';
    return <Navigate to={home} replace />;
  }

  async function submit(event) {
    event.preventDefault();
    setError('');
    if (!username.trim() || !password) {
      setError('Enter both your username and password.');
      return;
    }
    setBusy(true);
    try {
      const response = await api.post('/auth/login', { username: username.trim(), password });
      const token = response.data?.token ?? response.data?.accessToken ?? null;
      const role = response.data?.role || 'ADMIN';
      sessionStorage.setItem(SESSION_KEY, JSON.stringify({
        username: response.data?.username || username.trim(),
        token,
        role,
      }));
      navigate(role === 'CHEF' ? '/staff/kitchen'
        : role === 'CASHIER' ? '/staff/cashier'
        : role === 'MANAGER' ? '/staff/menu' : '/staff/admin', { replace: true });
    } catch (requestError) {
      const status = requestError.response?.status;
      if (status === 401 || status === 403) {
        setError('Invalid username or password.');
      } else {
        setError(errorMessage(requestError));
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="admin-login-page">
      <div className="admin-login-glow admin-login-glow-one" />
      <div className="admin-login-glow admin-login-glow-two" />
      <main className="admin-login-card">
        <div className="admin-brand-mark">T<span>&</span>T</div>
        <p className="admin-eyebrow">TABLE & THYME · OPERATIONS</p>
        <h1>Welcome back</h1>
        <p className="admin-login-subtitle">Sign in to manage your restaurant.</p>
        <form onSubmit={submit}>
          <label htmlFor="admin-username">Username</label>
          <input id="admin-username" autoComplete="username" value={username}
            onChange={(event) => setUsername(event.target.value)} />
          <label htmlFor="admin-password">Password</label>
          <input id="admin-password" type="password" autoComplete="current-password" value={password}
            onChange={(event) => setPassword(event.target.value)} />
          {error && <p className="admin-error" role="alert">{error}</p>}
          <button className="admin-button admin-button-primary admin-login-submit" type="submit" disabled={busy}>
            {busy ? 'Signing in…' : 'Sign in'}
          </button>
        </form>
        <div className="admin-demo-hint">
          <span className="admin-demo-indicator" />
          Demo access when the auth endpoint is unavailable:
          <strong> admin / admin1234</strong>
        </div>
        <Link className="admin-login-back" to="/workspace">Return to restaurant workspace</Link>
      </main>
      <p className="admin-login-footer">A considered view of every service.</p>
    </div>
  );
}

export function AdminDashboard() {
  const navigate = useNavigate();
  const session = getSession();
  const [orders, setOrders] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [search, setSearch] = useState('');
  const [typeFilter, setTypeFilter] = useState('ALL');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [autoRefresh, setAutoRefresh] = useState(true);
  const [selected, setSelected] = useState(null);
  const [pendingDelete, setPendingDelete] = useState(null);
  const [updating, setUpdating] = useState('');
  const [toast, setToast] = useState('');
  const [paymentDetails, setPaymentDetails] = useState(null);
  const [paymentDetailsError, setPaymentDetailsError] = useState('');

  const loadOrders = useCallback(async (quiet = false) => {
    if (!quiet) setLoading(true);
    try {
      const response = await api.get('/orders');
      const normalized = normalizeOrders(response.data);
      setOrders(normalized);
      setSelected((current) => current
        ? normalized.find((order) => order.id === current.id) || current
        : current);
      setError('');
    } catch (requestError) {
      setError(errorMessage(requestError));
    } finally {
      if (!quiet) setLoading(false);
    }
  }, []);

  useEffect(() => {
    setPaymentDetails(null);
    setPaymentDetailsError('');
    if (!selected || selected.status !== 'PAID') return undefined;
    let active = true;
    api.get(`/payments/${selected.id}/receipt`)
      .then((response) => {
        if (active) setPaymentDetails(response.data);
      })
      .catch((requestError) => {
        if (active) setPaymentDetailsError(errorMessage(requestError));
      });
    return () => { active = false; };
  }, [selected?.id, selected?.status]);

  useEffect(() => {
    loadOrders();
  }, [loadOrders]);

  useEffect(() => {
    if (!autoRefresh) return undefined;
    const timer = window.setInterval(() => loadOrders(true), 15000);
    return () => window.clearInterval(timer);
  }, [autoRefresh, loadOrders]);

  useEffect(() => {
    if (!toast) return undefined;
    const timer = window.setTimeout(() => setToast(''), 3500);
    return () => window.clearTimeout(timer);
  }, [toast]);

  const filteredOrders = useMemo(() => {
    const query = search.trim().toLowerCase();
    return orders.filter((order) => {
      const matchesSearch = !query || [
        order.id,
        orderTypeLabel(order.type),
        ...order.items.map((item) => item.name),
      ].some((value) => String(value).toLowerCase().includes(query));
      return matchesSearch
        && (typeFilter === 'ALL' || order.type === typeFilter)
        && (statusFilter === 'ALL' || order.status === statusFilter);
    });
  }, [orders, search, typeFilter, statusFilter]);

  async function updateStatus(order, status) {
    const previous = order.status;
    setUpdating(order.id);
    setOrders((current) => current.map((item) => item.id === order.id ? { ...item, status } : item));
    setSelected((current) => current?.id === order.id ? { ...current, status } : current);
    try {
      const response = await api.put(`/orders/${order.id}/status`, { status });
      const updated = normalizeOrders([response.data])[0];
      if (updated) {
        setOrders((current) => current.map((item) => item.id === order.id ? { ...item, ...updated } : item));
        setSelected((current) => current?.id === order.id ? { ...current, ...updated } : current);
      }
      setToast(`Order #${order.id} updated to ${statusLabel(status)}.`);
    } catch (requestError) {
      setOrders((current) => current.map((item) => item.id === order.id ? { ...item, status: previous } : item));
      setSelected((current) => current?.id === order.id ? { ...current, status: previous } : current);
      setToast(errorMessage(requestError));
    } finally {
      setUpdating('');
    }
  }

  async function deleteOrder() {
    if (!pendingDelete) return;
    const order = pendingDelete;
    setUpdating(order.id);
    try {
      const response = await api.delete(`/orders/${order.id}`);
      const archived = normalizeOrders([response.data])[0];
      if (archived) {
        setOrders((current) => current.map((item) => item.id === order.id ? { ...item, ...archived } : item));
        setSelected((current) => current?.id === order.id ? { ...current, ...archived } : current);
      }
      setToast(`Order #${order.id} archived as cancelled. Its history was retained.`);
      setPendingDelete(null);
    } catch (requestError) {
      setToast(errorMessage(requestError));
    } finally {
      setUpdating('');
    }
  }

  function logout() {
    sessionStorage.removeItem(SESSION_KEY);
    navigate('/login', { replace: true });
  }

  const pendingCount = orders.filter((order) => order.status === 'NEW').length;
  const activeCount = orders.filter((order) => order.status === 'PREPARING').length;
  const completedCount = orders.filter((order) => order.status === 'PAID').length;

  return (
    <div className="admin-app">
      <aside className="admin-sidebar">
        <Link className="admin-sidebar-brand" to="/admin">
          <span className="admin-brand-mark small">T<span>&</span>T</span>
          <span>Table & Thyme<small>Restaurant admin</small></span>
        </Link>
        <p className="admin-sidebar-label">WORKSPACE</p>
        <div className="admin-sidebar-link active"><span className="admin-sidebar-icon">▦</span> Orders</div>
        <Link className="admin-sidebar-link" to="/workspace"><span className="admin-sidebar-icon">⌂</span> Customer workspace</Link>
        <Link className="admin-sidebar-link" to="/workspace/chef"><span className="admin-sidebar-icon">◈</span> Kitchen</Link>
        <Link className="admin-sidebar-link" to="/workspace/cashier"><span className="admin-sidebar-icon">▤</span> Cashier</Link>
        <Link className="admin-sidebar-link" to="/workspace/manager"><span className="admin-sidebar-icon">◇</span> Menu manager</Link>
        <div className="admin-sidebar-foot">
          <span className="admin-avatar">{(session?.username || 'A').slice(0, 1).toUpperCase()}</span>
          <span className="admin-user-copy"><strong>{session?.username || 'Admin'}</strong><small>{session?.mode === 'demo' ? 'Demo session' : 'Administrator'}</small></span>
          <button className="admin-logout-icon" onClick={logout} aria-label="Log out" title="Log out">↗</button>
        </div>
      </aside>

      <main className="admin-main">
        <header className="admin-topbar">
          <div className="admin-breadcrumb flex items-center">Workspace <span>/</span> <strong>Orders</strong></div>
          <div className="admin-top-actions">
            {session?.mode === 'demo' && <span className="admin-demo-badge">DEMO MODE</span>}
            <button className="admin-button admin-button-quiet" onClick={() => loadOrders()} disabled={loading}>
              <span className={loading ? 'admin-spin' : ''}>↻</span> Refresh
            </button>
            <button className="admin-button admin-button-quiet admin-logout-button" onClick={logout}>Log out</button>
          </div>
        </header>

        <section className="admin-content">
          <div className="admin-page-heading">
            <div>
              <p className="admin-eyebrow">SERVICE OVERVIEW</p>
              <h1>Orders</h1>
              <p>Track every table and takeaway, from kitchen to completion.</p>
            </div>
            <label className="admin-refresh-toggle">
              <input type="checkbox" checked={autoRefresh} onChange={(event) => setAutoRefresh(event.target.checked)} />
              <span className="admin-toggle-track" />
              Auto refresh
            </label>
          </div>

          <div className="admin-stats">
            <article className="admin-stat-card"><span className="admin-stat-icon amber">◷</span><div><small>New orders</small><strong>{pendingCount}</strong></div><i>Awaiting kitchen</i></article>
            <article className="admin-stat-card"><span className="admin-stat-icon blue">◌</span><div><small>Preparing</small><strong>{activeCount}</strong></div><i>In progress</i></article>
            <article className="admin-stat-card"><span className="admin-stat-icon green">✓</span><div><small>Completed</small><strong>{completedCount}</strong></div><i>Paid orders</i></article>
            <article className="admin-stat-card"><span className="admin-stat-icon violet">▤</span><div><small>Total orders</small><strong>{orders.length}</strong></div><i>All time</i></article>
          </div>

          {error && <div className="admin-alert" role="alert"><span>!</span><p><strong>Could not load orders</strong>{error}</p><button onClick={() => loadOrders()}>Try again</button></div>}

          <section className="admin-orders-panel">
            <div className="admin-panel-heading">
              <div><h2>All orders <span>{filteredOrders.length}</span></h2><p>Search, filter, and manage live restaurant orders.</p></div>
            </div>
            <div className="admin-toolbar">
              <label className="admin-search">
                <span>⌕</span>
                <input aria-label="Search orders" placeholder="Search order, item, or type…" value={search}
                  onChange={(event) => setSearch(event.target.value)} />
              </label>
              <label className="admin-filter">
                <span>Order type</span>
                <select value={typeFilter} onChange={(event) => setTypeFilter(event.target.value)}>
                  <option value="ALL">All types</option><option value="TAKEAWAY">Takeaway</option><option value="DINE_IN">Dine in</option>
                </select>
              </label>
              <label className="admin-filter">
                <span>Status</span>
                <select value={statusFilter} onChange={(event) => setStatusFilter(event.target.value)}>
                  <option value="ALL">All statuses</option>
                  {['NEW', 'PREPARING', 'READY', 'PAID', 'CANCELLED'].map((status) =>
                    <option key={status} value={status}>{statusLabel(status)}</option>)}
                </select>
              </label>
            </div>

            {loading && orders.length === 0 ? <div className="admin-table-state"><span className="admin-loader" />Loading orders…</div>
              : filteredOrders.length === 0 ? <div className="admin-table-state"><span className="admin-empty-icon">⌕</span>
                <strong>{orders.length ? 'No matching orders' : 'No orders yet'}</strong>
                <p>{orders.length ? 'Try adjusting your search or filters.' : 'Orders placed through the customer app will appear here.'}</p>
              </div> : <div className="admin-table-wrap">
                <table className="admin-table">
                  <thead><tr><th>ORDER</th><th>TYPE</th><th>ITEMS</th><th>PLACED</th><th>TOTAL</th><th>STATUS</th><th>ACTION</th></tr></thead>
                  <tbody>
                    {filteredOrders.map((order) => <tr key={order.id} onClick={() => setSelected(order)}>
                      <td><strong className="admin-order-id">#{order.id}</strong><small>{order.customerName}</small></td>
                      <td><span className={`admin-type-icon ${order.type === 'DINE_IN' ? 'dine' : 'takeaway'}`}>{order.type === 'DINE_IN' ? '⌂' : '↗'}</span>{orderTypeLabel(order.type)}</td>
                      <td><div className="admin-item-names">{order.items.length ? order.items.map((item) => `${item.name} × ${item.quantity}`).join(', ') : '—'}</div><small>{order.items.length} {order.items.length === 1 ? 'line' : 'lines'}</small></td>
                      <td>{formatDate(order.createdAt)}</td>
                      <td><strong>{money(order.total)}</strong></td>
                      <td><span className={`admin-status status-${order.status.toLowerCase()}`}><i />{statusLabel(order.status)}</span></td>
                      <td onClick={(event) => event.stopPropagation()}>
                        <div className="admin-row-actions">
                          {order.status === 'NEW' ? <select aria-label={`Update status for order ${order.id}`}
                            value={order.status} disabled={updating === order.id}
                            onChange={(event) => updateStatus(order, event.target.value)}>
                            <option value={order.status}>{statusLabel(order.status)}</option>
                            {EDITABLE_STATUSES.map((status) =>
                              <option key={status} value={status}>{statusLabel(status)}</option>)}
                          </select> : <span className="admin-muted">—</span>}
                          <button aria-label={`Archive order ${order.id}`} title="Archive new order" className="admin-delete-button"
                            onClick={() => setPendingDelete(order)} disabled={updating === order.id || order.status !== 'NEW'}>×</button>
                        </div>
                      </td>
                    </tr>)}
                  </tbody>
                </table>
              </div>}
            <div className="admin-panel-foot"><span>Showing <strong>{filteredOrders.length}</strong> of <strong>{orders.length}</strong> orders</span><span>{autoRefresh ? 'Live updates every 15 seconds' : 'Auto refresh paused'}</span></div>
          </section>
          <footer className="admin-footer">Table & Thyme <span>·</span> Restaurant operations</footer>
        </section>
      </main>

      {selected && <div className="admin-overlay" role="presentation" onMouseDown={(event) => {
        if (event.target === event.currentTarget) setSelected(null);
      }}>
        <section className="admin-drawer" role="dialog" aria-modal="true" aria-labelledby="admin-detail-title">
          <div className="admin-drawer-heading"><div><p className="admin-eyebrow">ORDER DETAILS</p><h2 id="admin-detail-title">Order #{selected.id}</h2></div>
            <button className="admin-close" onClick={() => setSelected(null)} aria-label="Close order details">×</button></div>
          <span className={`admin-status status-${selected.status.toLowerCase()}`}><i />{statusLabel(selected.status)}</span>
          <div className="admin-detail-grid">
            <div><small>Order type</small><strong>{orderTypeLabel(selected.type)}</strong></div>
            <div><small>Placed</small><strong>{formatDate(selected.createdAt)}</strong></div>
            <div><small>Customer</small><strong>{selected.customerName}</strong></div>
            {selected.type === 'DINE_IN' && <div><small>Table</small><strong>{selected.tableNumber ?? '—'}</strong></div>}
            {selected.type === 'TAKEAWAY' && <div><small>Pickup time</small><strong>{selected.pickupTime ?? '—'}</strong></div>}
            <div><small>Customer ID</small><strong>{selected.customerId ?? '—'}</strong></div>
          </div>
          <div className="admin-detail-items"><h3>Items <span>{selected.items.length}</span></h3>
            {selected.items.length ? selected.items.map((item, index) => <div className="admin-detail-item" key={`${item.id ?? item.name}-${index}`}>
              <span>{item.name}<small>{item.id != null ? `Item #${item.id} · quantity ${item.quantity}` : `Quantity ${item.quantity}`}</small></span><strong>{money(item.lineTotal || item.price * item.quantity)}</strong>
            </div>) : <p className="admin-muted">No item details were returned by the API.</p>}
          </div>
          <div className="admin-detail-total"><span>Order total</span><strong>{money(selected.total)}</strong></div>
          {selected.status === 'PAID' && <div className="admin-payment-details">
            <h3>Payment details</h3>
            {paymentDetails ? <>
              <p><span>Method</span><strong>{paymentDetails.paymentMethod || '—'}</strong></p>
              <p><span>Paid at</span><strong>{formatDate(paymentDetails.paidAt)}</strong></p>
              {paymentDetails.cashReceived != null && <p><span>Cash received</span><strong>{money(paymentDetails.cashReceived)}</strong></p>}
              {paymentDetails.change != null && <p><span>Change</span><strong>{money(paymentDetails.change)}</strong></p>}
              {paymentDetails.cardLast4 && <p><span>Card last four</span><strong>•••• {paymentDetails.cardLast4}</strong></p>}
              {paymentDetails.gatewayReference && <p><span>Gateway reference</span><strong>{paymentDetails.gatewayReference}</strong></p>}
            </> : <p className="admin-muted">{paymentDetailsError || 'Loading payment details…'}</p>}
          </div>}
          <div className="admin-drawer-actions">
            <label>Status
              <select value={selected.status} disabled={updating === selected.id || selected.status !== 'NEW'}
                onChange={(event) => updateStatus(selected, event.target.value)}>
                <option value={selected.status}>{statusLabel(selected.status)}</option>
                {selected.status === 'NEW' && EDITABLE_STATUSES.map((status) =>
                  <option key={status} value={status}>{statusLabel(status)}</option>)}
              </select>
            </label>
            <button className="admin-button admin-button-danger" onClick={() => setPendingDelete(selected)}
              disabled={selected.status !== 'NEW'}>Archive order</button>
          </div>
          {selected.status !== 'PAID' &&           <p className="admin-muted admin-payment-note">Payment details will appear here after the order is paid.</p>}
        </section>
      </div>}

      {pendingDelete && <div className="admin-overlay admin-confirm-overlay" role="presentation">
        <section className="admin-confirm-dialog" role="alertdialog" aria-modal="true" aria-labelledby="delete-title">
          <span className="admin-confirm-icon">!</span>
          <h2 id="delete-title">Delete order #{pendingDelete.id}?</h2>
          <p>Only new, unpaid orders can be archived. This marks the order cancelled and preserves its history.</p>
          <div><button className="admin-button admin-button-quiet" onClick={() => setPendingDelete(null)}>Keep order</button>
            <button className="admin-button admin-button-danger" onClick={deleteOrder} disabled={updating === pendingDelete.id}>
              {updating === pendingDelete.id ? 'Archiving…' : 'Archive order'}
            </button></div>
        </section>
      </div>}

      {toast && <div className="admin-toast" role="status">{toast}</div>}
    </div>
  );
}
