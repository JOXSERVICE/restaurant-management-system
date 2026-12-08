import { useEffect, useMemo, useState } from 'react';
import { Link, Navigate, Route, Routes, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import api, { errorMessage, requireArray } from './api.js';
import { AdminDashboard, AdminLogin, RequireAdmin } from './AdminApp.jsx';

const currencyCode = import.meta.env.VITE_CURRENCY_CODE || 'EGP';
const apiBaseUrl = import.meta.env.VITE_API_URL || '/api';
const money = (value) => new Intl.NumberFormat(undefined, {
  style: 'currency',
  currency: currencyCode,
  maximumFractionDigits: 2,
}).format(Number(value || 0));

function menuImageSource(path) {
  if (!path) return null;
  if (/^https?:\/\//i.test(path)) return path;
  if (/^data:image\//i.test(path)) return path;
  if (/^https?:\/\//i.test(apiBaseUrl)) {
    const origin = apiBaseUrl.replace(/\/api\/?$/, '');
    return new URL(path, origin).toString();
  }
  return path;
}

function hideBrokenMenuImage(event) {
  event.currentTarget.hidden = true;
  const fallback = event.currentTarget.nextElementSibling;
  if (fallback) fallback.hidden = false;
}

function Shell({ children }) {
  return (
    <div className="app-shell">
      <header className="topbar">
        <Link className="brand" to="/">Table &amp; Thyme<span>Restaurant</span></Link>
        <nav aria-label="Restaurant navigation" className="workspace-nav">
          <Link to="/menu">Menu</Link>
          <Link to="/track">Track my order</Link>
        </nav>
      </header>
      <main>{children}</main>
      <footer>Table &amp; Thyme <Link to="/staff/login" className="staff-footer-link">Staff</Link></footer>
    </div>
  );
}

function ConfirmDialog({ title, message, confirmLabel, cancelLabel = 'Keep order', onConfirm, onCancel, busy = false }) {
  return (
    <div className="workspace-confirm-overlay" role="presentation">
      <section className="workspace-confirm-dialog" role="alertdialog" aria-modal="true" aria-labelledby="workspace-confirm-title">
        <span className="workspace-confirm-mark">!</span>
        <h2 id="workspace-confirm-title">{title}</h2>
        <p>{message}</p>
        <div>
          <button className="button secondary" onClick={onCancel} disabled={busy}>{cancelLabel}</button>
          <button className="button danger" onClick={onConfirm} disabled={busy}>{busy ? 'Working…' : confirmLabel}</button>
        </div>
      </section>
    </div>
  );
}

function Notice({ error, info }) {
  if (error) return <p className="notice error" role="alert">{error}</p>;
  if (info) return <p className="notice info" role="status">{info}</p>;
  return null;
}

function AiChatAssistant({ pageContext }) {
  const [open, setOpen] = useState(false);
  const [messages, setMessages] = useState([
    { role: 'assistant', text: 'Welcome to Table & Thyme. Ask me about our menu or how to order.' },
  ]);
  const [draft, setDraft] = useState('');
  const [sending, setSending] = useState(false);

  async function sendMessage(text = draft) {
    const message = text.trim();
    if (!message || sending) return;
    setMessages((current) => [...current, { role: 'user', text: message }]);
    setDraft('');
    setSending(true);
    try {
      const history = messages.slice(-8).map(({ role, text }) => ({ role, text }));
      const response = await api.post('/ai/chat', { message, history, pageContext });
      setMessages((current) => [...current, {
        role: 'assistant',
        text: response.data?.reply || 'I could not find an answer just now. Please ask our staff.',
      }]);
    } catch {
      const arabic = /\p{Script=Arabic}/u.test(message);
      setMessages((current) => [...current, {
        role: 'assistant',
        text: arabic
          ? 'تعذر الاتصال بالمساعد الآن. يمكنك متابعة تصفح القائمة وإتمام طلبك هنا.'
          : 'I can’t connect right now, but you can still browse the menu and place your order here.',
      }]);
    } finally {
      setSending(false);
    }
  }

  return (
    <div className="ai-assistant">
      {open && <section className="ai-chat-panel" aria-label="Table and Thyme assistant">
        <header><div><strong>Menu assistant</strong><small>Ask about dishes or ordering</small></div>
          <button type="button" aria-label="Close assistant" onClick={() => setOpen(false)}>×</button></header>
        <div className="ai-chat-messages" aria-live="polite">
          {messages.map((message, index) => <p className={`ai-message ${message.role}`} key={`${message.role}-${index}`}>
            {message.text}
          </p>)}
          {sending && <p className="ai-message assistant">Thinking…</p>}
        </div>
        <div className="ai-quick-prompts">
          {['What do you recommend?', 'Vegetarian options', 'How do I order?', 'ماذا تنصحني؟', 'كيف أطلب؟'].map((prompt) =>
            <button type="button" key={prompt} onClick={() => sendMessage(prompt)} disabled={sending}>{prompt}</button>)}
        </div>
        <form onSubmit={(event) => { event.preventDefault(); sendMessage(); }}>
          <input value={draft} maxLength="2000" onChange={(event) => setDraft(event.target.value)}
            aria-label="Message the menu assistant" placeholder="Ask in English or Arabic…" />
          <button type="submit" className="button primary" disabled={!draft.trim() || sending}>Send</button>
        </form>
        <small className="ai-chat-note">AI assistant. Please confirm allergy details with our staff.</small>
      </section>}
      <button className="ai-chat-toggle" type="button" onClick={() => setOpen((value) => !value)}
        aria-expanded={open} aria-label={open ? 'Close menu assistant' : 'Open menu assistant'}>
        {open ? 'Close' : 'Ask us'}
      </button>
    </div>
  );
}

function CustomerPage() {
  const [menu, setMenu] = useState([]);
  const [cart, setCart] = useState({});
  const [customerName, setCustomerName] = useState('');
  const [orderType, setOrderType] = useState('DINE_IN');
  const [tableNumber, setTableNumber] = useState('');
  const [pickupAt, setPickupAt] = useState('');
  const [order, setOrder] = useState(null);
  const [paymentRequested, setPaymentRequested] = useState(false);
  const [addItemId, setAddItemId] = useState('');
  const [showCancelConfirmation, setShowCancelConfirmation] = useState(false);
  const [orderBusy, setOrderBusy] = useState(false);
  const [placingOrder, setPlacingOrder] = useState(false);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);

  const quantities = Object.values(cart).reduce((sum, quantity) => sum + quantity, 0);
  const total = useMemo(() => menu.reduce((sum, item) => sum + Number(item.price) * (cart[item.itemID] || 0), 0), [menu, cart]);
  const readyToPay = order?.status === 'READY';
  const assistantContext = {
    menuItems: menu.map(({ name, price, description, available }) => ({ name, price, description, available })),
    cartItems: menu.filter((item) => cart[item.itemID] > 0).map((item) => ({
      name: item.name,
      quantity: cart[item.itemID],
      unitPrice: item.price,
    })),
    cartTotal: total,
    orderType,
    activeOrder: order ? {
      orderId: order.orderId,
      status: order.status,
      orderType: order.orderType,
      total: order.total,
    } : null,
  };

  useEffect(() => {
    api.get('/menu')
      .then((menuResponse) => {
        const menuItems = requireArray(menuResponse.data, 'Menu');
        setMenu(menuItems);
      })
      .catch((requestError) => setError(errorMessage(requestError)))
      .finally(() => setLoading(false));
  }, []);

  useEffect(() => {
    if (!order || order.status === 'PAID' || order.status === 'CANCELLED') return undefined;
    const timer = window.setInterval(async () => {
      try {
        const response = await api.get(`/orders/${order.orderId}/track`, {
          params: { code: order.trackingCode },
        });
        setOrder((current) => current ? {
          ...current,
          ...response.data,
          customerId: response.data.customerId ?? current.customerId,
          trackingCode: response.data.trackingCode ?? current.trackingCode,
        } : response.data);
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
    setPlacingOrder(true);
    try {
      const response = await api.post('/orders', {
        customerName: customerName.trim() || 'Guest',
        orderType,
        items: Object.entries(cart).map(([id, quantity]) => ({ itemId: Number(id), quantity })),
        ...(orderType === 'DINE_IN' ? { tableNumber: Number(tableNumber) } : { pickupAt }),
      });
      setOrder(response.data);
      setCart({});
      setAddItemId(String(menu[0]?.itemID || ''));
      setPaymentRequested(false);
    } catch (requestError) {
      setError(errorMessage(requestError));
    } finally {
      setPlacingOrder(false);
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

  async function addItemToOrder() {
    if (!order || !addItemId) return;
    setOrderBusy(true);
    setError('');
    try {
      const response = await api.post(`/orders/${order.orderId}/items`, {
        itemId: Number(addItemId),
        quantity: 1,
      });
      setOrder(response.data);
    } catch (requestError) {
      setError(errorMessage(requestError));
    } finally {
      setOrderBusy(false);
    }
  }

  async function cancelOrder() {
    if (!order) return;
    if (!order.customerId || !order.trackingCode) {
      setError('This order is missing its customer cancellation details. Start a new order to continue.');
      return;
    }
    setOrderBusy(true);
    setError('');
    try {
      const response = await api.post(`/orders/${order.orderId}/cancel`, {
        customerId: order.customerId,
        trackingCode: order.trackingCode,
      });
      setOrder(response.data);
      setShowCancelConfirmation(false);
    } catch (requestError) {
      setError(errorMessage(requestError));
    } finally {
      setOrderBusy(false);
    }
  }

  if (loading) return <Shell><p className="loading">Loading menu…</p></Shell>;

  return (
    <Shell>
      <section className="hero">
        <div>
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
          <div className="workspace-order-lines">
            {order.items.map((item) => <div key={item.itemID}>
              <span>{item.itemNameSnapshot} <small>× {item.quantity} · {money(item.unitPrice)} each</small></span>
              <strong>{money(item.lineTotal)}</strong>
            </div>)}
          </div>
          {order.status === 'NEW' && <div className="workspace-order-edit">
            <label>Add another item
              <select value={addItemId} onChange={(event) => setAddItemId(event.target.value)}>
                {menu.map((item) => <option key={item.itemID} value={item.itemID}>{item.name} · {money(item.price)}</option>)}
              </select>
            </label>
            <button className="button secondary" onClick={addItemToOrder} disabled={!addItemId || orderBusy}>Add item</button>
            <button className="button danger" onClick={() => setShowCancelConfirmation(true)} disabled={orderBusy}>Cancel order</button>
          </div>}
          {order.status === 'PAID' ? <>
            <p className="notice info">Payment committed. Your receipt is ready.</p>
            <Link className="button primary wide" to={`/receipt/${order.orderId}`}>View receipt</Link>
          </> :
            order.status === 'CANCELLED' ? <p className="notice info">This order was cancelled and remains in the order history.</p> :
            readyToPay ? paymentRequested ?
                <p className="notice info">Payment requested. Please complete payment at the cashier.</p> :
              <button className="button primary wide" onClick={requestPayment}>Request payment</button> :
              <p className="notice info">{order.status === 'NEW' ? 'Your order is in the kitchen queue.' : 'The kitchen is preparing your order. Payment is available when it is marked ready.'}</p>}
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
                  <div className={`dish-art dish-${index % 5}`}>
                    {item.imageUrl
                      ? <>
                        <img src={menuImageSource(item.thumbnailUrl || item.imageUrl)} alt={item.name}
                          loading="lazy" onError={hideBrokenMenuImage} />
                        <span hidden>Table &amp; Thyme</span>
                      </>
                      : <span>Table &amp; Thyme</span>}
                  </div>
                  <div className="dish-details">
                    <h3>{item.name}</h3>
                    {item.description && <p className="dish-description">{item.description}</p>}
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
              <label>Guest name <span>(optional)</span>
                <input value={customerName} maxLength="80" onChange={(event) => setCustomerName(event.target.value)} placeholder="Guest" />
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
                <label>Pickup time<input required type="datetime-local" value={pickupAt} onChange={(event) => setPickupAt(event.target.value)} /></label>}
              <div className="checkout-total"><span>Total</span><strong>{money(total)}</strong></div>
              <button className="button primary wide" disabled={!quantities || placingOrder}>
                {placingOrder ? 'Placing order…' : <>Place order <span aria-hidden="true">→</span></>}
              </button>
            </form>
          </aside>
        </div>
      )}
      {showCancelConfirmation && order && <ConfirmDialog
        title={`Cancel order #${order.orderId}?`}
        message="Cancellation is only allowed before kitchen preparation starts. This order will remain in history."
        confirmLabel="Cancel order"
        onConfirm={cancelOrder}
        onCancel={() => setShowCancelConfirmation(false)}
        busy={orderBusy}
      />}
      <AiChatAssistant pageContext={assistantContext} />
    </Shell>
  );
}

function StatusBadge({ status }) {
  return <span className={`status status-${String(status).toLowerCase()}`}>{String(status).replace('_', ' ')}</span>;
}

function ChefPage() {
  const [orders, setOrders] = useState([]);
  const [chefs, setChefs] = useState([]);
  const [chefId, setChefId] = useState('');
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
    api.get('/chefs').then((response) => {
      const list = requireArray(response.data, 'Chefs');
      setChefs(list);
      setChefId(String(list[0]?.chefID || ''));
    }).catch((requestError) => setError(errorMessage(requestError)));
    const timer = window.setInterval(refresh, 4000);
    return () => window.clearInterval(timer);
  }, []);

  async function updateOrder(id, action) {
    setBusy(true);
    setError('');
    try {
      const payload = action === 'prepare' ? { chefId: Number(chefId) } : {};
      await api.put(`/chef/orders/${id}/${action}`, payload);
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
        <div className="workspace-role-select">
          <label>Acting chef<select value={chefId} onChange={(event) => setChefId(event.target.value)}>
            {chefs.map((chef) => <option key={chef.chefID} value={chef.chefID}>{chef.name}</option>)}
          </select></label>
          <div className="queue-count"><strong>{orders.length}</strong><span>active {orders.length === 1 ? 'ticket' : 'tickets'}</span></div>
        </div>
      </section>
      <Notice error={error} />
      {orders.length === 0 ? <div className="empty-state"><span>✓</span><h2>All caught up</h2><p>New orders will appear here automatically.</p></div> :
        <div className="ticket-list">{orders.map((order, index) => (
          <article className="ticket" key={order.orderId}>
            <div className="ticket-number"><span>#{String(order.orderId).padStart(3, '0')}</span><small>QUEUE {String(index + 1).padStart(2, '0')}</small></div>
            <div className="ticket-content">
              <div className="ticket-title"><div><p className="eyebrow">{order.orderType.replace('_', ' ')}</p><h2>Order #{order.orderId}</h2></div><StatusBadge status={order.status} /></div>
              <p className="ticket-meta">{order.customerName} · {new Date(order.createdAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}</p>
              <ul className="ticket-items">{order.items.map((item, idx) => <li key={`${item.itemID}-${idx}`}><span>{item.itemNameSnapshot} × {item.quantity}</span><span>{money(item.lineTotal)}</span></li>)}</ul>
              {order.orderType === 'DINE_IN' ? <p className="ticket-meta">Table {order.tableNumber}</p> : <p className="ticket-meta">Pickup at {order.pickupAt}</p>}
              <div className="ticket-footer"><strong>{money(order.total)}</strong>
                {order.status === 'NEW' ? <button className="button primary" disabled={busy || !chefId} onClick={() => updateOrder(order.orderId, 'prepare')}>Prepare order</button> :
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
  const [cardLast4, setCardLast4] = useState('');
  const [selectedId, setSelectedId] = useState('');
  const [lookupId, setLookupId] = useState('');
  const [orderSearch, setOrderSearch] = useState('');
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
  const visibleOrders = orders.filter((item) =>
    String(item.orderId).includes(orderSearch.trim()));

  async function lookupOrder(event) {
    event.preventDefault();
    setError('');
    try {
      const response = await api.get(`/orders/${lookupId}`);
      if (response.data.status !== 'READY') {
        setError(`Order #${lookupId} is ${response.data.status}; payment is only available for READY orders.`);
        return;
      }
      setOrders((current) => current.some((item) => String(item.orderId) === String(response.data.orderId))
        ? current : [response.data, ...current]);
      setSelectedId(String(response.data.orderId));
    } catch (requestError) {
      setError(errorMessage(requestError));
    }
  }

  async function pay(event) {
    event.preventDefault();
    if (!selectedOrder) return;
    setBusy(true);
    setError('');
    try {
      const response = await api.post('/payments', {
        orderId: selectedOrder.orderId,
        method,
        ...(method === 'CASH' ? { cashReceived: Number(cashReceived) } : { cardLast4 }),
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
            <form className="cashier-lookup" onSubmit={lookupOrder}>
              <label>Look up order ID<input required type="number" min="1" value={lookupId}
                onChange={(event) => setLookupId(event.target.value)} placeholder="Order reference" /></label>
              <button className="button secondary" type="submit">Verify ready</button>
            </form>
            <label className="cashier-search">Filter ready orders<input value={orderSearch}
              onChange={(event) => setOrderSearch(event.target.value)} placeholder="Search by order ID" /></label>
            {visibleOrders.length === 0 ? <p className="cashier-list-empty">No ready orders match this search.</p> :
              visibleOrders.map((order) => <button key={order.orderId} className={`pending-order ${selectedId === String(order.orderId) ? 'active' : ''}`} onClick={() => setSelectedId(String(order.orderId))}>
                <span><strong>Order #{order.orderId}</strong><small>{order.customerName} · {order.orderType.replace('_', ' ')}</small></span><strong>{money(order.total)}</strong>
              </button>)}
          </section>
          {selectedOrder && <section className="panel payment-panel">
            <p className="eyebrow">ORDER #{selectedOrder.orderId}</p><h2>Process payment</h2>
            <ul className="ticket-items">{selectedOrder.items.map((item, idx) => <li key={`${item.itemID}-${idx}`}><span>{item.itemNameSnapshot} × {item.quantity}</span><span>{money(item.lineTotal)}</span></li>)}</ul>
            <div className="checkout-total"><span>Bill total</span><strong>{money(selectedOrder.total)}</strong></div>
            <form onSubmit={pay}>
              <fieldset><legend>Payment method</legend>
                <div className="segmented">
                  <button type="button" className={method === 'CASH' ? 'selected' : ''} onClick={() => setMethod('CASH')}>Cash</button>
                  <button type="button" className={method === 'CARD' ? 'selected' : ''} onClick={() => setMethod('CARD')}>Card</button>
                </div>
              </fieldset>
              {method === 'CASH' ? <label>Cash received<input required min={selectedOrder.total} step="0.01" type="number" value={cashReceived} onChange={(event) => setCashReceived(event.target.value)} placeholder={money(selectedOrder.total)} /></label> :
                <label>Card last four digits<input required inputMode="numeric" pattern="[0-9]{4}" maxLength="4" value={cardLast4} onChange={(event) => setCardLast4(event.target.value.replace(/\D/g, ''))} placeholder="1234" />
                  <small className="cashier-card-note">The app never collects or stores a full card number, CVV, PIN, or token.</small>
                </label>}
              <button className="button primary wide" disabled={busy}>{busy ? 'Processing…' : 'Pay & print receipt'}</button>
            </form>
          </section>}
        </div>}
    </Shell>
  );
}

function ManagerPage() {
  const [items, setItems] = useState([]);
  const [menus, setMenus] = useState([]);
  const [managers, setManagers] = useState([]);
  const [managerId, setManagerId] = useState('');
  const [editingId, setEditingId] = useState(null);
  const [search, setSearch] = useState('');
  const [form, setForm] = useState({
    name: '', description: '', imageUrl: '/seed-images/placeholder.svg',
    price: '', available: true, menuId: '', managerId: '',
  });
  const [pendingArchive, setPendingArchive] = useState(null);
  const [pendingDelete, setPendingDelete] = useState(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [uploadingImage, setUploadingImage] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  async function refresh() {
    try {
      const [itemsResponse, menusResponse, managersResponse] = await Promise.all([
        api.get('/menu/items'), api.get('/menus'), api.get('/managers'),
      ]);
      const allItems = requireArray(itemsResponse.data, 'Menu items');
      const menuList = requireArray(menusResponse.data, 'Menus');
      const managerList = requireArray(managersResponse.data, 'Managers');
      setItems(allItems);
      setMenus(menuList);
      setManagers(managerList);
      setManagerId((current) => current || String(managerList[0]?.managerID || ''));
      setForm((current) => ({
        ...current,
        menuId: current.menuId || String(menuList[0]?.menuID || ''),
        managerId: current.managerId || String(managerList[0]?.managerID || ''),
      }));
      setError('');
    } catch (requestError) {
      setError(errorMessage(requestError));
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => { refresh(); }, []);

  const filteredItems = items.filter((item) =>
    `${item.name} ${item.description || ''}`.toLowerCase().includes(search.trim().toLowerCase()));

  function setField(name, value) {
    setForm((current) => ({ ...current, [name]: value }));
  }

  async function uploadImage(event) {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (!file) return;

    const data = new FormData();
    data.append('file', file);
    setUploadingImage(true);
    setError('');
    setNotice('');
    try {
      const response = await api.post('/menu/upload-image', data, {
        headers: { 'Content-Type': 'multipart/form-data' },
      });
      if (typeof response.data?.url !== 'string' || !response.data.url.startsWith('/uploads/')) {
        throw new Error('Image upload returned an invalid URL.');
      }
      setField('imageUrl', response.data.url);
      setNotice('Image uploaded and preview updated.');
    } catch (requestError) {
      setError(errorMessage(requestError));
    } finally {
      setUploadingImage(false);
    }
  }

  function editItem(item) {
    setEditingId(item.itemID);
    setForm({
      name: item.name,
      description: item.description || '',
      imageUrl: item.imageUrl || '',
      price: String(item.price),
      available: item.available,
      menuId: String(item.menuID),
      managerId: String(managerId || item.lastModifiedByManagerID || item.createdByManagerID),
    });
  }

  function clearForm() {
    setEditingId(null);
    setForm({
      name: '', description: '', imageUrl: '/seed-images/placeholder.svg', price: '', available: true,
      menuId: String(menus[0]?.menuID || ''), managerId: String(managerId || ''),
    });
  }

  async function saveItem(event) {
    event.preventDefault();
    setSaving(true);
    setError('');
    setNotice('');
    const request = {
      ...form,
      price: Number(form.price),
      menuId: Number(form.menuId),
      managerId: Number(managerId || form.managerId),
    };
    try {
      if (editingId) await api.put(`/menu/items/${editingId}`, request);
      else await api.post('/menu/items', request);
      setNotice(editingId ? 'Menu item updated.' : 'Menu item added.');
      clearForm();
      await refresh();
    } catch (requestError) {
      setError(errorMessage(requestError));
    } finally {
      setSaving(false);
    }
  }

  async function toggleAvailability(item) {
    setError('');
    try {
      await api.patch(`/menu/items/${item.itemID}/availability`, {
        available: !item.available,
        managerId: Number(managerId),
      });
      setNotice(`${item.name} is now ${item.available ? 'unavailable' : 'available'}.`);
      await refresh();
    } catch (requestError) {
      setError(errorMessage(requestError));
    }
  }

  async function deactivateItem() {
    if (!pendingArchive) return;
    try {
      await api.delete(`/menu/items/${pendingArchive.itemID}?managerId=${managerId}`);
      setNotice(`${pendingArchive.name} was deactivated; its order history is preserved.`);
      setPendingArchive(null);
      if (editingId === pendingArchive.itemID) clearForm();
      await refresh();
    } catch (requestError) {
      setError(errorMessage(requestError));
    }
  }

  async function deleteItem() {
    if (!pendingDelete) return;
    setSaving(true);
    setError('');
    try {
      const response = await api.delete(`/menu/${pendingDelete.itemID}`, {
        params: { managerId },
      });
      setNotice(response.data?.message || `${pendingDelete.name} was removed from the catalog.`);
      if (editingId === pendingDelete.itemID) clearForm();
      setPendingDelete(null);
      await refresh();
    } catch (requestError) {
      setError(errorMessage(requestError));
    } finally {
      setSaving(false);
    }
  }

  return (
    <Shell>
      <section className="page-heading">
        <div><p className="eyebrow">MENU OPERATIONS</p><h1>Manager workspace</h1>
          <p>Maintain menu prices and availability without removing historical items.</p></div>
        <label className="workspace-role-select">Acting manager
          <select value={managerId} onChange={(event) => {
            setManagerId(event.target.value);
            setForm((current) => ({ ...current, managerId: event.target.value }));
          }}>
            {managers.map((manager) => <option key={manager.managerID} value={manager.managerID}>{manager.name}</option>)}
          </select>
        </label>
      </section>
      <Notice error={error} info={notice} />
      {loading ? <p className="loading">Loading menu records…</p> : <div className="manager-layout">
        <section className="panel manager-form-panel">
          <p className="eyebrow">{editingId ? 'EDIT MENU ITEM' : 'NEW MENU ITEM'}</p>
          <h2>{editingId ? 'Update item' : 'Add an item'}</h2>
          <form onSubmit={saveItem}>
            <label>Name<input required maxLength="160" value={form.name}
              onChange={(event) => setField('name', event.target.value)} placeholder="e.g. Truffle Mushroom Pizza" /></label>
            <label>Description<textarea required maxLength="1000" rows="3" value={form.description}
              onChange={(event) => setField('description', event.target.value)} placeholder="Ingredients or a short menu description" /></label>
            <label>Image URL or app path<input required maxLength="2048" type="text" value={form.imageUrl}
              onChange={(event) => setField('imageUrl', event.target.value)}
              placeholder="/seed-images/margherita-pizza.svg" /></label>
            <label>Upload image<input type="file" accept="image/*" onChange={uploadImage}
              disabled={uploadingImage} aria-describedby="manager-image-upload-help" /></label>
            <small id="manager-image-upload-help">
              {uploadingImage ? 'Uploading image…' : 'JPEG, PNG, GIF, or BMP; maximum 10 MB and 12 megapixels.'}
            </small>
            <div className="manager-image-preview" aria-label="Menu item image preview">
              {menuImageSource(form.imageUrl)
                ? <><img src={menuImageSource(form.imageUrl)} alt="" onError={hideBrokenMenuImage} />
                  <span hidden>Image preview unavailable</span></>
                : <span>Image URL required</span>}
            </div>
            <label>Price<input required type="number" min="0.01" step="0.01" value={form.price}
              onChange={(event) => setField('price', event.target.value)} /></label>
            <label>Menu<select required disabled={Boolean(editingId)} value={form.menuId}
              onChange={(event) => setField('menuId', event.target.value)}>
              {menus.map((menu) => <option key={menu.menuID} value={menu.menuID}>Menu #{menu.menuID}</option>)}
            </select></label>
            <label className="manager-availability"><input type="checkbox" checked={form.available}
              onChange={(event) => setField('available', event.target.checked)} /> Available to customers</label>
            <div className="manager-form-actions">
              <button className="button primary" disabled={saving || uploadingImage || !managerId}>{saving ? 'Saving…' : editingId ? 'Save changes' : 'Add menu item'}</button>
              {editingId && <button className="button secondary" type="button" onClick={clearForm}>Cancel edit</button>}
            </div>
          </form>
        </section>
        <section className="manager-items-panel">
          <div className="manager-list-heading">
            <div><p className="eyebrow">MENU CATALOG</p><h2>Items <span>{filteredItems.length}</span></h2></div>
            <input aria-label="Search menu items" value={search} onChange={(event) => setSearch(event.target.value)}
              placeholder="Search menu" />
          </div>
          {filteredItems.length === 0 ? <div className="empty-state"><h2>No matching items</h2><p>Try a different search.</p></div> :
            <div className="manager-table-scroll"><table className="manager-table">
              <thead><tr><th>ITEM</th><th>PRICE</th><th>AVAILABLE</th><th>ACTIVE</th><th>ACTIONS</th></tr></thead>
              <tbody>{filteredItems.map((item) => <tr key={item.itemID}>
                <td><div className="manager-item-cell">
                  <div className="manager-item-image">
                    {menuImageSource(item.thumbnailUrl || item.imageUrl)
                      ? <><img src={menuImageSource(item.thumbnailUrl || item.imageUrl)} alt="" onError={hideBrokenMenuImage} />
                        <span hidden>No image</span></>
                      : <span>No image</span>}
                  </div>
                  <div><strong>{item.name}</strong><small>{item.description || 'No description'}</small></div>
                </div></td>
                <td>{money(item.price)}</td>
                <td><button className={`manager-toggle ${item.available ? 'on' : ''}`} onClick={() => toggleAvailability(item)}
                  disabled={!item.active} aria-label={`${item.available ? 'Make unavailable' : 'Make available'}: ${item.name}`}>
                  {item.available ? 'Available' : 'Unavailable'}
                </button></td>
                <td><span className={`manager-active-state ${item.active ? 'on' : ''}`}>{item.active ? 'Active' : 'Inactive'}</span></td>
                <td><div className="manager-row-actions">
                  <button className="button secondary" onClick={() => editItem(item)} disabled={!item.active}>Edit</button>
                  {item.active && <button className="button danger" onClick={() => setPendingArchive(item)}>Deactivate</button>}
                  <button className="manager-delete-button" title={`Delete ${item.name}`}
                    aria-label={`Delete ${item.name}`} onClick={() => setPendingDelete(item)}>X</button>
                </div></td>
              </tr>)}</tbody>
            </table></div>}
        </section>
      </div>}
      {pendingArchive && <ConfirmDialog
        title={`Deactivate ${pendingArchive.name}?`}
        message="This hides the item from customers while preserving all orders and receipts that reference it."
        confirmLabel="Deactivate item"
        cancelLabel="Keep active"
        onConfirm={deactivateItem}
        onCancel={() => setPendingArchive(null)}
      />}
      {pendingDelete && <ConfirmDialog
        title={`Delete ${pendingDelete.name}?`}
        message="If this item has order history, it will be archived to preserve receipts. Otherwise it will be permanently deleted."
        confirmLabel={saving ? 'Deleting…' : 'Delete item'}
        cancelLabel="Keep item"
        busy={saving}
        onConfirm={deleteItem}
        onCancel={() => !saving && setPendingDelete(null)}
      />}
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
        <div className="receipt-actions"><Link className="button secondary" to="/workspace/cashier">← Cashier desk</Link><button className="button primary" onClick={() => window.print()}>Print receipt</button></div>
        <article className="receipt">
          <div className="receipt-brand"><span className="brand-mark">T&T</span><p className="eyebrow">RESTAURANT RECEIPT</p><h1>Table & Thyme</h1></div>
          <div className="receipt-meta"><span>Receipt #{receipt.paymentId}</span><span>{new Date(receipt.paidAt).toLocaleString()}</span></div>
          <div className="receipt-meta"><span>Order #{receipt.orderId}</span><span>{receipt.customerName}</span></div>
          <hr />
          {receipt.items.map((item, index) => <div className="receipt-line" key={`${item.itemID}-${index}`}>
            <span>{item.itemNameSnapshot} × {item.quantity}<small>{money(item.unitPrice)} each</small></span><strong>{money(item.lineTotal)}</strong>
          </div>)}
          <hr />
          <div className="receipt-line total"><span>Total</span><strong>{money(receipt.total)}</strong></div>
          <div className="receipt-meta"><span>Payment</span><span>{receipt.paymentMethod}</span></div>
          {receipt.paymentMethod === 'CASH' ? <>
            <div className="receipt-meta"><span>Cash received</span><span>{money(receipt.cashReceived)}</span></div>
            <div className="receipt-meta"><span>Change</span><span>{money(receipt.change)}</span></div>
          </> : <>
            <div className="receipt-meta"><span>Card last four</span><span>•••• {receipt.cardLast4}</span></div>
          </>}
          <p className="receipt-thanks">Thank you. Enjoy your meal.</p>
        </article>
      </section>
    </Shell>
  );
}

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<CustomerPage />} />
      <Route path="/menu" element={<CustomerPage />} />
      <Route path="/track" element={<CustomerPage />} />
      <Route path="/workspace" element={<Navigate to="/" replace />} />
      <Route path="/workspace/customer" element={<Navigate to="/" replace />} />
      <Route path="/staff/login" element={<AdminLogin />} />
      <Route path="/staff/kitchen" element={<RequireAdmin roles={['CHEF', 'ADMIN']}><ChefPage /></RequireAdmin>} />
      <Route path="/staff/cashier" element={<RequireAdmin roles={['CASHIER', 'ADMIN']}><CashierPage /></RequireAdmin>} />
      <Route path="/staff/menu" element={<RequireAdmin roles={['MANAGER', 'ADMIN']}><ManagerPage /></RequireAdmin>} />
      <Route path="/staff/admin" element={<RequireAdmin roles={['ADMIN']}><AdminDashboard /></RequireAdmin>} />
      <Route path="/login" element={<Navigate to="/staff/login" replace />} />
      <Route path="/admin" element={<Navigate to="/staff/admin" replace />} />
      <Route path="/admin/login" element={<Navigate to="/staff/login" replace />} />
      <Route path="/workspace/chef" element={<Navigate to="/staff/kitchen" replace />} />
      <Route path="/workspace/cashier" element={<Navigate to="/staff/cashier" replace />} />
      <Route path="/workspace/manager" element={<Navigate to="/staff/menu" replace />} />
      <Route path="/customer" element={<Navigate to="/" replace />} />
      <Route path="/chef" element={<Navigate to="/staff/kitchen" replace />} />
      <Route path="/cashier" element={<Navigate to="/staff/cashier" replace />} />
      <Route path="/receipt/:orderId" element={<ReceiptPage />} />
      <Route path="/403" element={<Shell><section className="panel"><h1>Access denied</h1><p>You do not have permission to view this staff page.</p><Link className="button secondary" to="/">View customer site</Link></section></Shell>} />
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
