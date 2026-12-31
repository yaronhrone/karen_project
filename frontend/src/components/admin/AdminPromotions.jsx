import React, { useEffect, useState } from 'react'
import {
    createAdminPromotion, deleteAdminPromotion, getAdminPromotions, getAllItems, updateAdminPromotion,
} from '../../service/apiService';
import './Admin.css';

const EMPTY_FORM = {
    title: '', text: '', coupon_code: '', item_id: '', valid_from: '', valid_until: '', sort_order: '0', active: true,
    background_color: '', remove_image: false, remove_background_image: false,
};

const formatDay = (iso) => (iso ? iso.split('-').reverse().join('/') : '');

const statusOf = (p) => {
    const today = new Date().toISOString().slice(0, 10);
    if (!p.active) return { label: 'כבוי', cls: 'coupon-status-off' };
    if (p.valid_from && p.valid_from > today) return { label: 'עוד לא התחיל', cls: 'coupon-status-scheduled' };
    if (p.valid_until && p.valid_until < today) return { label: 'פג תוקף', cls: 'coupon-status-expired' };
    return { label: 'מוצג באתר', cls: 'coupon-status-active' };
};

// Keren's promotions page: what shows in the "מבצעים" strip on the home page.
function AdminPromotions() {
    const [promotions, setPromotions] = useState([]);
    const [products, setProducts] = useState([]);
    const [form, setForm] = useState(EMPTY_FORM);
    const [file, setFile] = useState(null);
    const [backgroundFile, setBackgroundFile] = useState(null);
    const [current, setCurrent] = useState(null);
    const [fileKey, setFileKey] = useState(0);
    const [editing, setEditing] = useState(null);
    const [error, setError] = useState('');
    const [message, setMessage] = useState('');
    const [busy, setBusy] = useState(false);

    const load = async () => {
        try {
            const { data } = await getAdminPromotions();
            setPromotions(Array.isArray(data) ? data : []);
        } catch {
            setError('לא הצלחנו לטעון את המבצעים');
        }
    };

    // The product list only feeds the optional "link to a product" choice.
    const loadProducts = async () => {
        const all = [];
        try {
            for (let page = 1; page <= 10; page++) {
                const { data } = await getAllItems(page);
                if (!Array.isArray(data) || data.length === 0) break;
                all.push(...data);
                if (data.length < 20) break;
            }
        } catch { /* the choice just stays empty */ }
        setProducts(all);
    };

    useEffect(() => { load(); loadProducts(); }, []);

    const set = (field) => (e) => setForm({ ...form, [field]: e.target.value });

    const reset = () => {
        setForm(EMPTY_FORM); setFile(null); setBackgroundFile(null); setCurrent(null); setFileKey((k) => k + 1); setEditing(null); setError('');
    };

    const startEdit = (p) => {
        setEditing(p.id);
        setMessage('');
        setError('');
        setFile(null);
        setBackgroundFile(null);
        setCurrent(p);
        setFileKey((k) => k + 1);
        setForm({
            title: p.title, text: p.text || '', coupon_code: p.coupon_code || '',
            item_id: p.item_id == null ? '' : String(p.item_id),
            valid_from: p.valid_from || '', valid_until: p.valid_until || '',
            sort_order: String(p.sort_order), active: p.active,
            background_color: p.background_color || '', remove_image: false, remove_background_image: false,
        });
        window.scrollTo({ top: 0, behavior: 'smooth' });
    };

    const buildFormData = (body) => {
        const data = new FormData();
        data.append('promotion', new Blob([JSON.stringify(body)], { type: 'application/json' }));
        if (file) data.append('file', file);
        if (backgroundFile) data.append('background', backgroundFile);
        return data;
    };

    const submit = async (e) => {
        e.preventDefault();
        setError('');
        setMessage('');
        const body = {
            title: form.title,
            text: form.text,
            coupon_code: form.coupon_code,
            item_id: form.item_id === '' ? null : Number(form.item_id),
            valid_from: form.valid_from || null,
            valid_until: form.valid_until || null,
            sort_order: Number(form.sort_order || 0),
            active: form.active,
            background_color: form.background_color || null,
            remove_image: form.remove_image,
            remove_background_image: form.remove_background_image,
        };
        setBusy(true);
        try {
            if (editing) {
                await updateAdminPromotion(editing, buildFormData(body));
                setMessage('המבצע עודכן');
            } else {
                await createAdminPromotion(buildFormData(body));
                setMessage('המבצע נוסף');
            }
            reset();
            await load();
        } catch (err) {
            setError(typeof err.response?.data === 'string' && err.response.data ? err.response.data : 'השמירה נכשלה, נסו שוב');
        } finally {
            setBusy(false);
        }
    };

    const toggle = async (p) => {
        setError('');
        setMessage('');
        try {
            await updateAdminPromotion(p.id, buildFormData({
                title: p.title, text: p.text, coupon_code: p.coupon_code, item_id: p.item_id,
                valid_from: p.valid_from, valid_until: p.valid_until, sort_order: p.sort_order, active: !p.active,
                background_color: p.background_color,
            }));
            await load();
        } catch {
            setError('לא הצלחנו לשנות את מצב המבצע');
        }
    };

    const remove = async (p) => {
        if (!window.confirm(`למחוק את המבצע "${p.title}"?`)) return;
        setError('');
        setMessage('');
        try {
            await deleteAdminPromotion(p.id);
            if (editing === p.id) reset();
            setMessage('המבצע נמחק');
            await load();
        } catch {
            setError('המחיקה נכשלה');
        }
    };

    return (
        <div className='admin-coupons admin-promotions'>
            <form className='coupon-form order_group' onSubmit={submit}>
                <h2 className='tital'>{editing ? 'עריכת מבצע' : 'מבצע חדש'}</h2>

                <label>כותרת (עד 100 תווים)
                    <input value={form.title} onChange={set('title')} maxLength={100} required placeholder='למשל: שוקולד חדש הגיע מאיטליה' />
                </label>
                <label>טקסט (לא חובה, עד 500 תווים)
                    <textarea rows={4} value={form.text} onChange={set('text')} maxLength={500} />
                </label>
                <label>תמונת המוצר או המבצע (לא חובה{editing ? ', בלי לבחור נשארת התמונה הנוכחית' : ''})
                    <input key={`p${fileKey}`} type='file' accept='image/*' onChange={(e) => setFile(e.target.files[0] || null)} />
                </label>
                {editing && current?.image && (
                    <label className='promo-remove'>
                        <img src={current.image} alt='' className='promo-admin-img' />
                        <span><input type='checkbox' checked={form.remove_image} onChange={(e) => setForm({ ...form, remove_image: e.target.checked })} /> להסיר את התמונה</span>
                    </label>
                )}
                <label>תמונת רקע (לא חובה - מאחורי הטקסט, למשל תמונה של איטליה)
                    <input key={`b${fileKey}`} type='file' accept='image/*' onChange={(e) => setBackgroundFile(e.target.files[0] || null)} />
                </label>
                {editing && current?.background_image && (
                    <label className='promo-remove'>
                        <img src={current.background_image} alt='' className='promo-admin-img' />
                        <span><input type='checkbox' checked={form.remove_background_image} onChange={(e) => setForm({ ...form, remove_background_image: e.target.checked })} /> להסיר את תמונת הרקע</span>
                    </label>
                )}
                <label>צבע רקע (לא חובה - כשאין תמונת רקע)
                    <div className='promo-color'>
                        <input type='color' value={form.background_color || '#ffffff'} onChange={set('background_color')} />
                        {form.background_color
                            ? <button type='button' className='btn btn-ghost' onClick={() => setForm({ ...form, background_color: '' })}>בלי צבע</button>
                            : <span>בלי צבע (לבן)</span>}
                    </div>
                </label>
                <label>קוד קופון להצגה (לא חובה - הלקוחה מקלידה אותו בהזמנה)
                    <input value={form.coupon_code} onChange={set('coupon_code')} maxLength={50} dir='ltr' placeholder='SPRING10' />
                </label>
                <label>קישור למוצר (לא חובה)
                    <select value={form.item_id} onChange={set('item_id')}>
                        <option value=''>בלי קישור</option>
                        {products.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
                    </select>
                </label>
                <div className='coupon-row'>
                    <label>מתאריך (לא חובה)
                        <input type='date' value={form.valid_from} onChange={set('valid_from')} />
                    </label>
                    <label>עד תאריך (לא חובה)
                        <input type='date' value={form.valid_until} onChange={set('valid_until')} />
                    </label>
                </div>
                <label>סדר הצגה (מספר קטן יוצג קודם)
                    <input type='number' step='1' value={form.sort_order} onChange={set('sort_order')} />
                </label>
                <label>
                    <input type='checkbox' checked={form.active} onChange={(e) => setForm({ ...form, active: e.target.checked })} /> מוצג באתר
                </label>

                {error && <p className='error_server' role='alert'>{error}</p>}
                {message && <p className='coupon-ok' role='status'>{message}</p>}
                <div className='order_row_actions'>
                    <button className='btn' type='submit' disabled={busy}>{editing ? 'שמירה' : 'הוספת מבצע'}</button>
                    {editing && <button className='btn btn-ghost' type='button' onClick={reset}>ביטול</button>}
                </div>
            </form>

            <div className='order_group'>
                <h2 className='tital'>המבצעים שלי</h2>
                {promotions.length === 0 && <p>עדיין אין מבצעים. כשיש מבצע מוצג, הוא מופיע בראש דף הבית.</p>}
                {promotions.map((p) => {
                    const st = statusOf(p);
                    return (
                        <div key={p.id} className='promo-admin-row'>
                            {p.image ? <img src={p.image} alt='' className='promo-admin-img' /> : <div className='promo-admin-img promo-admin-noimg'>בלי תמונה</div>}
                            <div className='promo-admin-info'>
                                <strong>{p.title}</strong>
                                <span className={`coupon-status ${st.cls}`}>{st.label}</span>
                                {p.coupon_code && <span dir='ltr'>קופון: {p.coupon_code}</span>}
                                {(p.valid_from || p.valid_until) && (
                                    <span>{p.valid_from ? `מ-${formatDay(p.valid_from)} ` : ''}{p.valid_until ? `עד ${formatDay(p.valid_until)}` : ''}</span>
                                )}
                            </div>
                            <div className='promo-admin-actions'>
                                <button className='btn btn-ghost' type='button' onClick={() => startEdit(p)}>עריכה</button>
                                <button className='btn btn-ghost' type='button' onClick={() => toggle(p)}>{p.active ? 'הסתרה' : 'הצגה'}</button>
                                <button className='btn btn-ghost' type='button' onClick={() => remove(p)}>מחיקה</button>
                            </div>
                        </div>
                    );
                })}
            </div>
        </div>
    )
}

export default AdminPromotions
