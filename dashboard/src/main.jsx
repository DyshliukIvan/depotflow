import React, { useRef, useState } from 'react';
import { createRoot } from 'react-dom/client';
import './styles.css';

function App() {
  const tokens = useRef(null);
  const [active, setActive] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [stock, setStock] = useState(null);
  const [history, setHistory] = useState([]);
  const [orders, setOrders] = useState([]);
  const [filter, setFilter] = useState('');

  async function request(path, method = 'GET', body, extra = {}, retry = true) {
    const headers = { ...extra };
    const isAuth = path.startsWith('/auth/');
    if (tokens.current && !isAuth) headers.Authorization = 'Bearer ' + tokens.current.accessToken;
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    const result = await fetch('/api' + path, {
      method, headers, body: body === undefined ? undefined : JSON.stringify(body)
    });
    if (result.status === 401 && tokens.current && retry && !isAuth) {
      try {
        tokens.current = await request('/auth/refresh', 'POST', {refreshToken: tokens.current.refreshToken}, {}, false);
      } catch {
        signOut();
        throw new Error('Your session expired. Sign in again.');
      }
      return request(path, method, body, extra, false);
    }
    const text = await result.text();
    const data = text && result.headers.get('content-type')?.includes('json') ? JSON.parse(text) : null;
    if (!result.ok) throw new Error(data?.message || `HTTP ${result.status}: ${result.statusText}`);
    return data;
  }

  function signOut() {
    tokens.current = null;
    setActive(false); setStock(null); setOrders([]); setHistory([]); setNotice('');
  }

  async function run(operation) {
    setBusy(true); setError(''); setNotice('');
    try { await operation(); }
    catch (err) { setError(err.message); }
    finally { setBusy(false); }
  }

  function form(event, operation) {
    event.preventDefault();
    const values = Object.fromEntries(new FormData(event.currentTarget));
    run(() => operation(values));
  }

  async function loadStock(id) {
    const item = await request('/stock-items/' + id);
    setStock(item);
    setHistory((await request(`/stock-items/${id}/movements?size=10`)).items);
  }

  async function loadOrders(state = filter) {
    setOrders((await request('/orders?size=20' + (state ? '&status=' + state : ''))).items);
  }

  return <main>
    <header>
      <div><p className="eyebrow">Warehouse operations</p><h1>DepotFlow</h1></div>
      {active && <button className="secondary" disabled={busy} onClick={() => run(async () => {
        const refreshToken = tokens.current.refreshToken;
        try { await request('/auth/logout', 'POST', {refreshToken}, {}, false); }
        finally { signOut(); }
      })}>Sign out</button>}
    </header>
    <div aria-live="polite">{error && <p className="error" role="alert">{error}</p>}{notice && <p className="notice">{notice}</p>}</div>
    {!active ? <section className="login">
      <h2>Sign in</h2>
      <p>Use a DepotFlow account to view inventory and process orders.</p>
      <form onSubmit={e => form(e, async values => {
        tokens.current = await request('/auth/login', 'POST', values, {}, false);
        setActive(true);
      })}>
        <label>Username<input name="username" autoComplete="username" required /></label>
        <label>Password<input name="password" type="password" autoComplete="current-password" required /></label>
        <button disabled={busy}>Sign in</button>
      </form>
    </section> : <div className="grid">
      <section>
        <h2>Stock position</h2>
        <form onSubmit={e => form(e, ({id}) => loadStock(id))}>
          <label>Stock item ID<input name="id" type="number" min="1" required /></label>
          <button disabled={busy}>Find stock</button>
        </form>
        {stock && <>
          <h3>{stock.product.name} · {stock.warehouse.code}</h3>
          <dl className="stats">
            <div><dt>On hand</dt><dd>{stock.onHand}</dd></div>
            <div><dt>Reserved</dt><dd>{stock.reserved}</dd></div>
            <div><dt>Available</dt><dd>{stock.available}</dd></div>
          </dl>
          <form onSubmit={e => form(e, async ({quantity}) => {
            await request(`/stock-items/${stock.id}/receive`, 'POST', {quantity:Number(quantity)}, {'Idempotency-Key':crypto.randomUUID()});
            await loadStock(stock.id);
            setNotice('Stock received.');
          })}>
            <label>Quantity to receive<input name="quantity" type="number" min="1" required /></label>
            <button disabled={busy}>Receive stock</button>
          </form>
          <h3>Recent movements</h3>
          {!history.length ? <p>No movements yet.</p>
           : <ul>{history.map(m => <li key={m.id}>{m.type} · {m.quantity} · {new Date(m.occurredAt).toLocaleString()}</li>)}</ul>}
        </>}
      </section>
      <section>
        <h2>Orders</h2>
        <form onSubmit={e => form(e, async ({reference,stockItemId,quantity}) => {
          const order = await request('/orders', 'POST', {reference,stockItemId:Number(stockItemId),quantity:Number(quantity)});
          setNotice(`Order #${order.id}: ${order.status}`);
          await loadOrders();
        })}>
          <label>Reference<input name="reference" maxLength="128" required /></label>
          <label>Stock item ID<input name="stockItemId" type="number" min="1" required /></label>
          <label>Quantity<input name="quantity" type="number" min="1" required /></label>
          <button disabled={busy}>Reserve</button>
        </form>
        <div className="actions">
          <label>Status<select value={filter} onChange={e => setFilter(e.target.value)}>
            {['','RESERVED','PICKED','CANCELLED','SHIPPED'].map(s => <option key={s} value={s}>{s || 'All'}</option>)}
          </select></label>
          <button className="secondary" disabled={busy} onClick={() => run(() => loadOrders())}>Load orders</button>
        </div>
        <ul className="orders">{orders.map(order =>
          <li key={order.id}>
            <strong>{order.reference}</strong><p>#{order.id} · {order.status} · {order.quantity} units</p>
            <div className="actions">{(order.status === 'RESERVED' ? ['pick','cancel'] : order.status === 'PICKED' ? ['ship','cancel'] : []).map(action =>
              <button className="secondary" key={action} disabled={busy} onClick={() => run(async () => {
                await request(`/orders/${order.id}/${action}`, 'POST'); await loadOrders();
                if (stock?.id === order.stockItemId) await loadStock(stock.id);
              })}>{action}</button>)}</div>
          </li>)}</ul>
      </section>
      <section>
        <h2>Set up inventory</h2>
        <form onSubmit={e => form(e, async values => {
          const product = await request('/products','POST',values); setNotice(`Product ID: ${product.id}`);
        })}>
          <label>SKU<input name="sku" maxLength="64" required /></label>
          <label>Product name<input name="name" maxLength="255" required /></label>
          <button disabled={busy}>Create product</button>
        </form>
        <form onSubmit={e => form(e, async values => {
          const warehouse = await request('/warehouses','POST',values); setNotice(`Warehouse ID: ${warehouse.id}`);
        })}>
          <label>Warehouse code<input name="code" maxLength="64" required /></label>
          <label>Warehouse name<input name="name" maxLength="255" required /></label>
          <button disabled={busy}>Create warehouse</button>
        </form>
        <form onSubmit={e => form(e, async ({productId,warehouseId}) => {
          const item = await request('/stock-items','POST',{productId:Number(productId),warehouseId:Number(warehouseId)});
          await loadStock(item.id); setNotice(`Stock item ID: ${item.id}`);
        })}>
          <label>Product ID<input name="productId" type="number" min="1" required /></label>
          <label>Warehouse ID<input name="warehouseId" type="number" min="1" required /></label>
          <button disabled={busy}>Create stock position</button>
        </form>
      </section>
    </div>}
  </main>;
}

createRoot(document.getElementById('root')).render(<App />);
