import { useEffect, useMemo, useState } from 'react';
import { Link, Navigate, Route, Routes, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import api, { errorMessage, requireArray } from './api.js';
import { AdminDashboard, AdminLogin, RequireAdmin } from './AdminApp.jsx';

const money = (value) => `$${Number(value || 0).toFixed(2)}`;

function Shell({ children }) {
  return (
    <div className="app-shell">
      <header className="topbar">
        <Link className="brand" to="/customer">Table & Thyme<span>Restaurant Management</span></Link>
        <nav aria-label="Role navigation">
          <Link to="/customer">Customer</Link>
          <Link to="/chef">Chef</Link>
          <Link to="/cashier">Cashier</Link>
          <Link to="/admin">Admin</Link>
        </nav>
      </header>
      <main>{children}</main>
      <footer>Restaurant Management System</footer>
    </div>
  );
}

function Notice({ error, info }) {
  if (error) return <p className="notice error" role="alert">{error}</p>;
  if (info) return <p className="notice info" role="status">{info}</p>;
  return null;
}

function CustomerPage() {
  const [menu, setMenu] = useState([]);
  const [customers, setCustomers] = useState([]);
  const [cart, setCart] = useState({});
  const [customerId, setCustomerId] = useState('');
  const [orderType, setOrderType] = useState('DINE_IN');
  const [tableNumber, setTableNumber] = useState('');
  const [pickupTime, setPickupTime] = useState('');
  const [order, setOrder] = useState(null);
  const [paymentRequested, setPaymentRequested] = useState(false);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);

  const quantities = Object.values(cart).reduce((sum, quantity) => sum + quantity, 0);
  const total = useMemo(() => menu.reduce((sum, item) => sum + Number(item.price) * (cart[item.itemID] || 0), 0), [menu, cart]);
  const readyToPay = order?.status === 'READY';

  useEffect(() => {
    Promise.all([api.get('/menu'), api.get('/customers')])
      .then(([menuResponse, customerResponse]) => {
        const menuItems = requireArray(menuResponse.data, 'Menu');
        const customerList = requireArray(customerResponse.data, 'Customer');
        setMenu(menuItems);
        setCustomers(customerList);
        setCustomerId(String(customerList[0]?.customerID || ''));
      })
      .catch((requestError) => setError(errorMessage(requestError)))
      .finally(() => setLoading(false));
  }, []);

  useEffect(() => {
    if (!order || order.status === 'READY' || order.status === 'PAID') return undefined;
    const timer = window.setInterval(async () => {
      try {
        const response = await api.get(`/orders/${order.orderId}`);
        setOrder(response.data);
      } catch (requestError) {
        setError(errorMessage(requestError));
      }
    }, 3000);
    return () => window.clearInterval(timer);
  }, [order?.orderId, order?.status]);

  const changeQuantity = (id, delta) => setCart((current) => {
    const next = { ...current, [id]: Math.max(0, (current[id] || 0) + delta) };
    if (!next[id]) delete next[id];
    return next;
  });

  async function placeOrder(event) {
    event.preventDefault();
    setError('');
    try {
      const response = await api.post('/orders', {
        customerId: Number(customerId),
        orderType,
        items: Object.entries(cart).flatMap(([id, quantity]) => Array(quantity).fill(Number(id))),
        ...(orderType === 'DINE_IN' ? { tableNumber: Number(tableNumber) } : { pickupTime }),
      });
      setOrder(response.data);
      setCart({});
      setPaymentRequested(false);
    } catch (requestError) {
      setError(errorMessage(requestError));
    }
  }

  async function requestPayment() {
    setError('');
    try {
      await api.post('/payments/request', { orderId: order.orderId });
      setPaymentRequested(true);
    } catch (requestError) {
      setError(errorMessage(requestError));
    }
  }

  if (loading) return <Shell><p className="loading">Loading menu…</p></Shell>;

  return (
    <Shell>
      <section className="hero">
        <div>
          <p className="eyebrow">CUSTOMER</p>
          <h1>Good food, <em>made easy.</em></h1>
          <p>Choose your favorites and let our kitchen take it from here.</p>
        </div>
        <div className="hero-mark" aria-hidden="true">T<span>&</span>T</div>
      </section>
      <Notice error={error} />
      {order ? (
        <section className="panel confirmation">
          <p className="eyebrow">ORDER CONFIRMATION</p>
          <h2>Order #{order.orderId}</h2>
          <div className="confirmation-row"><span>Order total</span><strong>{money(order.total)}</strong></div>
          <div className="confirmation-row"><span>Kitchen status</span><StatusBadge status={order.status} /></div>
          {order.status === 'PAID' ? <p className="notice info">Payment complete. Your receipt is available from the cashier screen.</p> :
            readyToPay ? paymentRequested ?
              <><p className="notice info">Payment requested. Please complete payment at the cashier.</p>
                <Link className="button primary wide" to={`/cashier?orderId=${order.orderId}`}>Continue to cashier</Link></> :
              <button className="button primary wide" onClick={requestPayment}>Request payment</button> :
              <p className="notice info">The kitchen is preparing your order. Payment is available when it is marked ready.</p>}
          <button className="button secondary" onClick={() => { setOrder(null); setPaymentRequested(false); }}>Start another order</button>
        </section>
      ) : (
        <div className="customer-layout">
          <section className="menu-section">
            <div className="section-heading">
              <div><p className="eyebrow">FRESH FROM OUR KITCHEN</p><h2>Our menu</h2></div>
              <span className="item-count">{quantities} {quantities === 1 ? 'item' : 'items'}</span>
            </div>
            <div className="menu-grid">
              {menu.map((item, index) => (
                <article className="menu-card" key={item.itemID}>
                  <div className={`dish-art dish-${index % 5}`} aria-hidden="true">{['🥪', '🍕', '🥗', '🍲', '🍰'][index % 5]}</div>
                  <div className="dish-details">
                    <h3>{item.name}</h3>
                    <div className="dish-action"><strong>{money(item.price)}</strong>
                      <div className="quantity-control">
                        <button aria-label={`Remove one ${item.name}`} onClick={() => changeQuantity(item.itemID, -1)} disabled={!cart[item.itemID]}>−</button>
                        <span>{cart[item.itemID] || 0}</span>
                        <button aria-label={`Add one ${item.name}`} onClick={() => changeQuantity(item.itemID, 1)}>+</button>
                      </div>
                    </div>
                  </div>
                </article>
              ))}
            </div>
          </section>
          <aside className="panel order-panel">
            <p className="eyebrow">YOUR ORDER</p>
            <h2>Checkout</h2>
            <form onSubmit={placeOrder}>
              <label>Customer
                <select required value={customerId} onChange={(event) => setCustomerId(event.target.value)}>
                  {customers.map((customer) => <option key={customer.customerID} value={customer.customerID}>{customer.name}</option>)}
                </select>
              </label>
              <fieldset>
                <legend>Order type</legend>
                <div className="segmented">
                  <button type="button" className={orderType === 'DINE_IN' ? 'selected' : ''} onClick={() => setOrderType('DINE_IN')}>Dine in</button>
                  <button type="button" className={orderType === 'TAKEAWAY' ? 'selected' : ''} onClick={() => setOrderType('TAKEAWAY')}>Takeaway</button>
                </div>
              </fieldset>
              {orderType === 'DINE_IN' ?
                <label>Table number<input required min="1" type="number" value={tableNumber} onChange={(event) => setTableNumber(event.target.value)} placeholder="e.g. 8" /></label> :
                <label>Pickup time<input required type="time" value={pickupTime} onChange={(event) => setPickupTime(event.target.value)} /></label>}
              <div className="checkout-total"><span>Total</span><strong>{money(total)}</strong></div>
              <button className="button primary wide" disabled={!quantities || !customerId}>Place order <span aria-hidden="true">→</span></button>
            </form>
          </aside>
        </div>
      )}
    </Shell>
  );
}

function StatusBadge({ status }) {
  return <span className={`status status-${String(status).toLowerCase()}`}>{String(status).replace('_', ' ')}</span>;
}

function ChefPage() {
  const [orders, setOrders] = useState([]);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function refresh() {
    try {
      const response = await api.get('/chef/orders');
      setOrders(requireArray(response.data, 'Chef orders'));
      setError('');
    } catch (requestError) {
      setError(errorMessage(requestError));
    }
  }

  useEffect(() => {
    refresh();
    const timer = window.setInterval(refresh, 4000);
    return () => window.clearInterval(timer);
  }, []);

  async function updateOrder(id, action) {
    setBusy(true);
    setError('');
    try {
      await api.put(`/chef/orders/${id}/${action}`);
      await refresh();
    } catch (requestError) {
      setError(errorMessage(requestError));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Shell>
      <section className="page-heading">
        <div><p className="eyebrow">KITCHEN</p><h1>Order queue</h1><p>Tickets are shown in the order they arrived.</p></div>
        <div className="queue-count"><strong>{orders.length}</strong><span>active {orders.length === 1 ? 'ticket' : 'tickets'}</span></div>
      </section>
      <Notice error={error} />
      {orders.length === 0 ? <div className="empty-state"><span>✓</span><h2>All caught up</h2><p>New orders will appear here automatically.</p></div> :
        <div className="ticket-list">{orders.map((order, index) => (
          <article className="ticket" key={order.orderId}>
            <div className="ticket-number"><span>#{String(order.orderId).padStart(3, '0')}</span><small>QUEUE {String(index + 1).padStart(2, '0')}</small></div>
            <div className="ticket-content">
              <div className="ticket-title"><div><p className="eyebrow">{order.orderType.replace('_', ' ')}</p><h2>Order #{order.orderId}</h2></div><StatusBadge status={order.status} /></div>
              <p className="ticket-meta">{order.customerName} · {new Date(order.createdAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}</p>
              <ul className="ticket-items">{order.items.map((item, idx) => <li key={`${item.itemID}-${idx}`}><span>{item.name}</span><span>{money(item.price)}</span></li>)}</ul>
              {order.orderType === 'DINE_IN' ? <p className="ticket-meta">Table {order.tableNumber}</p> : <p className="ticket-meta">Pickup at {order.pickupTime}</p>}
              <div className="ticket-footer"><strong>{money(order.total)}</strong>
                {order.status === 'NEW' ? <button className="button primary" disabled={busy} onClick={() => updateOrder(order.orderId, 'prepare')}>Prepare order</button> :
                  <button className="button primary" disabled={busy} onClick={() => updateOrder(order.orderId, 'ready')}>Mark as ready</button>}
              </div>
            </div>
          </article>
        ))}</div>}
    </Shell>
  );
}

function CashierPage() {
  const [orders, setOrders] = useState([]);
  const [method, setMethod] = useState('CASH');
  const [cashReceived, setCashReceived] = useState('');
  const [cardNumber, setCardNumber] = useState('');
  const [selectedId, setSelectedId] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();

  async function refresh() {
    try {
      const response = await api.get('/payments/pending');
      const pendingOrders = requireArray(response.data, 'Pending payments');
      setOrders(pendingOrders);
      setError('');
      const requested = searchParams.get('orderId');
      setSelectedId((current) => {
        if (requested && pendingOrders.some((item) => String(item.orderId) === requested)) return requested;
        if (pendingOrders.some((item) => String(item.orderId) === current)) return current;
        return String(pendingOrders[0]?.orderId || '');
      });
    } catch (requestError) {
      setError(errorMessage(requestError));
    }
  }

  useEffect(() => {
    refresh();
    const timer = window.setInterval(refresh, 5000);
    return () => window.clearInterval(timer);
  }, []);

  const selectedOrder = orders.find((item) => String(item.orderId) === selectedId);

  async function pay(event) {
    event.preventDefault();
    if (!selectedOrder) return;
    setBusy(true);
    setError('');
    try {
      const response = await api.post('/payments', {
        orderId: selectedOrder.orderId,
        method,
        ...(method === 'CASH' ? { cashReceived: Number(cashReceived) } : { cardNumber }),
      });
      navigate(`/receipt/${response.data.orderId}`);
    } catch (requestError) {
      setError(errorMessage(requestError));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Shell>
      <section className="page-heading">
        <div><p className="eyebrow">FRONT OF HOUSE</p><h1>Cashier desk</h1><p>Ready orders waiting for payment.</p></div>
        <div className="queue-count"><strong>{orders.length}</strong><span>to be paid</span></div>
      </section>
      <Notice error={error} />
      {orders.length === 0 ? <div className="empty-state"><span>✓</span><h2>No pending payments</h2><p>Ready orders will appear here.</p></div> :
        <div className="cashier-layout">
          <section className="pending-list">
            <h2>Pending orders</h2>
            {orders.map((order) => <button key={order.orderId} className={`pending-order ${selectedId === String(order.orderId) ? 'active' : ''}`} onClick={() => setSelectedId(String(order.orderId))}>
              <span><strong>Order #{order.orderId}</strong><small>{order.customerName} · {order.orderType.replace('_', ' ')}</small></span><strong>{money(order.total)}</strong>
            </button>)}
          </section>
          {selectedOrder && <section className="panel payment-panel">
            <p className="eyebrow">ORDER #{selectedOrder.orderId}</p><h2>Process payment</h2>
            <ul className="ticket-items">{selectedOrder.items.map((item, idx) => <li key={`${item.itemID}-${idx}`}><span>{item.name}</span><span>{money(item.price)}</span></li>)}</ul>
            <div className="checkout-total"><span>Bill total</span><strong>{money(selectedOrder.total)}</strong></div>
            <form onSubmit={pay}>
              <fieldset><legend>Payment method</legend>
                <div className="segmented">
                  <button type="button" className={method === 'CASH' ? 'selected' : ''} onClick={() => setMethod('CASH')}>Cash</button>
                  <button type="button" className={method === 'CARD' ? 'selected' : ''} onClick={() => setMethod('CARD')}>Card</button>
                </div>
              </fieldset>
              {method === 'CASH' ? <label>Cash received<input required min={selectedOrder.total} step="0.01" type="number" value={cashReceived} onChange={(event) => setCashReceived(event.target.value)} placeholder={money(selectedOrder.total)} /></label> :
                <label>Card number<input required inputMode="numeric" pattern="[0-9]{12,19}" maxLength="19" value={cardNumber} onChange={(event) => setCardNumber(event.target.value.replace(/\D/g, ''))} placeholder="12–19 digits" /></label>}
              <button className="button primary wide" disabled={busy}>{busy ? 'Processing…' : 'Pay & print receipt'}</button>
            </form>
          </section>}
        </div>}
    </Shell>
  );
}

function ReceiptPage() {
  const { orderId } = useParams();
  const [receipt, setReceipt] = useState(null);
  const [error, setError] = useState('');
  useEffect(() => {
    api.get(`/payments/${orderId}/receipt`)
      .then((response) => setReceipt(response.data))
      .catch((requestError) => setError(errorMessage(requestError)));
  }, [orderId]);

  if (error) return <Shell><Notice error={error} /></Shell>;
  if (!receipt) return <Shell><p className="loading">Preparing receipt…</p></Shell>;
  return (
    <Shell>
      <section className="receipt-wrap">
        <div className="receipt-actions"><Link className="button secondary" to="/cashier">← Cashier desk</Link><button className="button primary" onClick={() => window.print()}>Print receipt</button></div>
        <article className="receipt">
          <div className="receipt-brand"><span className="brand-mark">T&T</span><p className="eyebrow">RESTAURANT RECEIPT</p><h1>Table & Thyme</h1></div>
          <div className="receipt-meta"><span>Receipt #{receipt.paymentId}</span><span>{new Date(receipt.paidAt).toLocaleString()}</span></div>
          <div className="receipt-meta"><span>Order #{receipt.orderId}</span><span>{receipt.customerName}</span></div>
          <hr />
          {receipt.items.map((item, index) => <div className="receipt-line" key={`${item.itemID}-${index}`}><span>{item.name}</span><strong>{money(item.price)}</strong></div>)}
          <hr />
          <div className="receipt-line total"><span>Total</span><strong>{money(receipt.total)}</strong></div>
          <div className="receipt-meta"><span>Payment</span><span>{receipt.paymentMethod}</span></div>
          {receipt.paymentMethod === 'CASH' ? <>
            <div className="receipt-meta"><span>Cash received</span><span>{money(receipt.cashReceived)}</span></div>
            <div className="receipt-meta"><span>Change</span><span>{money(receipt.change)}</span></div>
          </> : <div className="receipt-meta"><span>Card</span><span>{receipt.cardNumber}</span></div>}
          <p className="receipt-thanks">Thank you. Enjoy your meal.</p>
        </article>
      </section>
    </Shell>
  );
}

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<Navigate to="/admin/login" replace />} />
      <Route path="/admin/login" element={<AdminLogin />} />
      <Route path="/admin" element={<RequireAdmin><AdminDashboard /></RequireAdmin>} />
      <Route path="/customer" element={<CustomerPage />} />
      <Route path="/chef" element={<ChefPage />} />
      <Route path="/cashier" element={<CashierPage />} />
      <Route path="/receipt/:orderId" element={<ReceiptPage />} />
      <Route path="*" element={<Navigate to="/admin/login" replace />} />
    </Routes>
  );
}
