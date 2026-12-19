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
        }, 'האזור נוצר', 'לא הצלחנו ליצור אזור');
    };
    const setDraft = (id, field, value) => setDrafts({ ...drafts, [id]: { ...drafts[id], [field]: value } });

    return (
        <div className='admin-delivery'>
            <h2>משלוחים</h2>
            {error && <p className='order-error' role='alert'>{error}</p>}
            {message && <p role='status'>{message}</p>}

            {zones.map(z => drafts[z.id] && (
                <section key={z.id} className='admin-zone'>
                    <h3>{z.name}{!z.active && ' (כבוי)'}</h3>
                    <label>מחיר משלוח (₪)
                        <input type='number' min='0' value={drafts[z.id].price} onChange={e => setDraft(z.id, 'price', e.target.value)} />
                    </label>
                    <label>מינימום הזמנה (₪, 0 = ללא)
                        <input type='number' min='0' value={drafts[z.id].min_order} onChange={e => setDraft(z.id, 'min_order', e.target.value)} />
                    </label>
                    <div className='admin-zone-buttons'>
                        <button type='button' className='btn' onClick={() => saveZone(z)}>שמירה</button>
                        <button type='button' className='btn btn-ghost' onClick={() => toggleZone(z)}>{z.active ? 'כיבוי האזור' : 'הפעלת האזור'}</button>
                    </div>

                    <ul className='admin-cities'>
                        {z.cities.map(c => (
                            <li key={c}>{c} <button type='button' className='btn btn-ghost' aria-label={`הסרת ${c}`} onClick={() => removeCity(c)}>✕</button></li>
                        ))}
                    </ul>
                    <div className='admin-zone-buttons'>
                        <input type='text' placeholder='ישוב חדש' value={newCity[z.id] || ''} onChange={e => setNewCity({ ...newCity, [z.id]: e.target.value })} />
                        <button type='button' className='btn' onClick={() => addCity(z)}>הוספת ישוב</button>
                    </div>
                </section>
            ))}

            <form className='admin-zone' onSubmit={createZone}>
                <h3>אזור חדש</h3>
                <label>שם האזור
                    <input type='text' required value={newZone.name} onChange={e => setNewZone({ ...newZone, name: e.target.value })} />
                </label>
                <label>מחיר משלוח (₪)
                    <input type='number' min='0' required value={newZone.price} onChange={e => setNewZone({ ...newZone, price: e.target.value })} />
                </label>
                <label>מינימום הזמנה (₪)
                    <input type='number' min='0' value={newZone.min_order} onChange={e => setNewZone({ ...newZone, min_order: e.target.value })} />
                </label>
                <button type='submit' className='btn'>יצירת אזור</button>
            </form>
        </div>
    );
}

export default AdminDelivery;
