import React, { useEffect, useState } from 'react'
import { addDeliveryCity, createDeliveryZone, getAdminDelivery, removeDeliveryCity, updateDeliveryZone } from '../../service/apiService';
import './Admin.css';

const problemText = (err, fallback) =>
    (typeof err.response?.data === 'string' && err.response.data) ? err.response.data : fallback;

// Keren's delivery page: areas with a price (and an optional minimum order),
// and the places inside each area.
function AdminDelivery() {
    const [zones, setZones] = useState([]);
    const [drafts, setDrafts] = useState({});      // zone id -> {price, min_order}
    const [newCity, setNewCity] = useState({});    // zone id -> text
    const [newZone, setNewZone] = useState({ name: '', price: '', min_order: '0' });
    // Which area is open (one at a time), and whether the new-area form is shown.
    const [openId, setOpenId] = useState(null);
    const [showNew, setShowNew] = useState(false);
    const [error, setError] = useState('');
    const [message, setMessage] = useState('');

    const load = async () => {
        try {
            const { data } = await getAdminDelivery();
            const list = Array.isArray(data) ? data : [];
            setZones(list);
            const d = {};
            list.forEach(z => { d[z.id] = { price: String(Number(z.price)), min_order: String(Number(z.min_order)) }; });
            setDrafts(d);
        } catch (err) {
            setError('לא הצלחנו לטעון את אזורי המשלוח');
        }
    };
    useEffect(() => { load(); }, []);

    const run = async (action, ok, fallback) => {
        setError(''); setMessage('');
        try {
            await action();
            setMessage(ok);
            await load();
        } catch (err) {
            setError(problemText(err, fallback));
        }
    };

    const saveZone = (z) => run(
        () => updateDeliveryZone(z.id, { name: z.name, price: drafts[z.id].price, min_order: drafts[z.id].min_order, active: z.active }),
        'נשמר', 'לא הצלחנו לשמור');
    const toggleZone = (z) => run(
        () => updateDeliveryZone(z.id, { name: z.name, price: drafts[z.id].price, min_order: drafts[z.id].min_order, active: !z.active }),
        z.active ? 'האזור כובה - אין משלוח אליו' : 'האזור פעיל', 'לא הצלחנו לשמור');
    const addCity = (z) => {
        const city = (newCity[z.id] || '').trim();
        if (!city) return;
        run(async () => { await addDeliveryCity(z.id, city); setNewCity({ ...newCity, [z.id]: '' }); }, 'הישוב נוסף', 'לא הצלחנו להוסיף');
    };
    const removeCity = (city) => run(() => removeDeliveryCity(city), 'הישוב הוסר', 'לא הצלחנו להסיר');
    const createZone = (e) => {
        e.preventDefault();
        run(async () => {
            await createDeliveryZone({ name: newZone.name, price: newZone.price, min_order: newZone.min_order || 0, active: true });
            setNewZone({ name: '', price: '', min_order: '0' });
            setShowNew(false);
        }, 'האזור נוצר', 'לא הצלחנו ליצור אזור');
    };
    const setDraft = (id, field, value) => setDrafts({ ...drafts, [id]: { ...drafts[id], [field]: value } });

    const money = (n) => `₪${Number(n)}`;

    return (
        <div className='admin-coupons admin-delivery'>
            {error && <p className='error_server' role='alert'>{error}</p>}
            {message && <p className='coupon-ok' role='status'>{message}</p>}

            <button type='button' className='btn delivery-new-btn' onClick={() => setShowNew(!showNew)} aria-expanded={showNew}>
                {showNew ? 'ביטול' : '＋ אזור חדש'}
            </button>

            {showNew && (
                <form className='coupon-form order_group' onSubmit={createZone}>
                    <h2 className='tital'>אזור חדש</h2>
                    <label>שם האזור
                        <input type='text' required value={newZone.name} onChange={e => setNewZone({ ...newZone, name: e.target.value })} />
                    </label>
                    <div className='coupon-row'>
                        <label>מחיר משלוח (₪)
                            <input type='number' min='0' required value={newZone.price} onChange={e => setNewZone({ ...newZone, price: e.target.value })} />
                        </label>
                        <label>מינימום הזמנה (₪, 0 = ללא)
                            <input type='number' min='0' value={newZone.min_order} onChange={e => setNewZone({ ...newZone, min_order: e.target.value })} />
                        </label>
                    </div>
                    <div className='order_row_actions'>
                        <button type='submit' className='btn'>יצירת אזור</button>
                    </div>
                </form>
            )}

            {zones.length === 0 && !error && <p>עוד אין אזורי משלוח</p>}
            {zones.map(z => drafts[z.id] && (
                <section key={z.id} className='order_group delivery-zone'>
                    <button type='button' className='delivery-zone-head' aria-expanded={openId === z.id}
                        onClick={() => setOpenId(openId === z.id ? null : z.id)}>
                        <span className='delivery-zone-name'>{z.name}</span>
                        <span className='delivery-zone-sum'>
                            {money(z.price)} · {z.cities.length} ישובים
                            <span className={`coupon-status ${z.active ? 'coupon-status-active' : 'coupon-status-off'}`}>{z.active ? 'פעיל' : 'כבוי'}</span>
                        </span>
                        <span className='delivery-chevron' aria-hidden='true'>{openId === z.id ? '▲' : '▼'}</span>
                    </button>

                    {openId === z.id && (
                        <div className='coupon-form delivery-zone-body'>
                            <div className='coupon-row'>
                                <label>מחיר משלוח (₪)
                                    <input type='number' min='0' value={drafts[z.id].price} onChange={e => setDraft(z.id, 'price', e.target.value)} />
                                </label>
                                <label>מינימום הזמנה (₪, 0 = ללא)
                                    <input type='number' min='0' value={drafts[z.id].min_order} onChange={e => setDraft(z.id, 'min_order', e.target.value)} />
                                </label>
                            </div>
                            <div className='order_row_actions'>
                                <button type='button' className='btn' onClick={() => saveZone(z)}>שמירה</button>
                                <button type='button' className={z.active ? 'btn btn-cancel' : 'btn'} onClick={() => toggleZone(z)}>
                                    {z.active ? 'כיבוי האזור' : 'הפעלת האזור'}
                                </button>
                            </div>

                            <h3 className='delivery-cities-title'>ישובים באזור</h3>
                            <ul className='admin-cities'>
                                {z.cities.length === 0 && <li className='delivery-no-cities'>עוד אין ישובים באזור</li>}
                                {z.cities.map(c => (
                                    <li key={c}>{c}
                                        <button type='button' aria-label={`הסרת ${c}`} onClick={() => removeCity(c)}>✕</button>
                                    </li>
                                ))}
                            </ul>
                            <div className='delivery-add-city'>
                                <input type='text' placeholder='ישוב חדש' value={newCity[z.id] || ''}
                                    onChange={e => setNewCity({ ...newCity, [z.id]: e.target.value })}
                                    onKeyDown={e => { if (e.key === 'Enter') { e.preventDefault(); addCity(z); } }} />
                                <button type='button' className='btn' onClick={() => addCity(z)}>הוספת ישוב</button>
                            </div>
                        </div>
                    )}
                </section>
            ))}
        </div>
    );
}

export default AdminDelivery;
