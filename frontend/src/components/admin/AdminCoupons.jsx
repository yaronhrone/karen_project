import React, { useEffect, useState } from 'react'
import { createAdminCoupon, getAdminCoupons, setAdminCouponActive, updateAdminCoupon } from '../../service/apiService';
import './Admin.css';

const STATUS = {
    active: { label: 'פעיל', cls: 'coupon-status-active' },
    scheduled: { label: 'עוד לא התחיל', cls: 'coupon-status-scheduled' },
    expired: { label: 'פג תוקף', cls: 'coupon-status-expired' },
    exhausted: { label: 'נגמר', cls: 'coupon-status-expired' },
    off: { label: 'כבוי', cls: 'coupon-status-off' },
};

const EMPTY_FORM = {
    code: '', type: 'percent', value: '', valid_from: '', valid_until: '',
    max_uses_per_customer: '1', max_total_uses: '', description: '',
};

const formatDay = (iso) => (iso ? iso.split('-').reverse().join('/') : '');

const discountText = (c) => (c.percent > 0 ? `${c.percent}% הנחה` : `₪${Number(c.amount)} הנחה`);

function AdminCoupons() {
    const [coupons, setCoupons] = useState([]);
    const [form, setForm] = useState(EMPTY_FORM);
    // The code of the coupon being edited (its code can't change), or null for a new one.
    const [editing, setEditing] = useState(null);
    const [error, setError] = useState('');
    const [message, setMessage] = useState('');
    const [busy, setBusy] = useState(false);

    const load = async () => {
        try {
            const { data } = await getAdminCoupons();
            setCoupons(Array.isArray(data) ? data : []);
        } catch (err) {
            setError('לא הצלחנו לטעון את הקופונים');
        }
    };
    useEffect(() => { load(); }, []);

    const set = (field) => (e) => setForm({ ...form, [field]: e.target.value });

    const reset = () => { setForm(EMPTY_FORM); setEditing(null); setError(''); };

    const startEdit = (c) => {
        setEditing(c.code);
        setMessage('');
        setError('');
        setForm({
            code: c.code,
            type: c.percent > 0 ? 'percent' : 'amount',
            value: String(c.percent > 0 ? c.percent : Number(c.amount)),
            valid_from: c.valid_from || '',
            valid_until: c.valid_until || '',
            max_uses_per_customer: String(c.max_uses_per_customer),
            max_total_uses: c.max_total_uses == null ? '' : String(c.max_total_uses),
            description: c.description || '',
        });
        window.scrollTo({ top: 0, behavior: 'smooth' });
    };

    const submit = async (e) => {
        e.preventDefault();
        setError('');
        setMessage('');
        const body = {
            code: form.code,
            percent: form.type === 'percent' ? Number(form.value) : null,
            amount: form.type === 'amount' ? Number(form.value) : null,
            valid_from: form.valid_from || null,
            valid_until: form.valid_until,
            max_uses_per_customer: Number(form.max_uses_per_customer || 1),
            max_total_uses: form.max_total_uses === '' ? null : Number(form.max_total_uses),
            description: form.description,
        };
        setBusy(true);
        try {
            if (editing) {
                const current = coupons.find(c => c.code === editing);
                await updateAdminCoupon(editing, { ...body, active: current ? current.active : true });
                setMessage(`הקופון ${editing} עודכן`);
            } else {
                await createAdminCoupon(body);
                setMessage(`הקופון ${form.code.toUpperCase()} נוצר`);
            }
            reset();
            await load();
        } catch (err) {
            setError(typeof err.response?.data === 'string' && err.response.data ? err.response.data : 'השמירה נכשלה, נסו שוב');
        } finally {
            setBusy(false);
        }
    };

    const toggle = async (c) => {
        setError('');
        setMessage('');
        try {
            await setAdminCouponActive(c.code, !c.active);
            await load();
        } catch (err) {
            setError('לא הצלחנו לשנות את מצב הקופון');
        }
    };

    const activeCount = coupons.filter(c => c.status === 'active').length;
    const totalUses = coupons.reduce((sum, c) => sum + c.used_count, 0);

    return (
        <div className='admin-coupons'>
            <div className='coupon-stats'>
                <div className='coupon-stat'><span className='coupon-stat-num'>{activeCount}</span><span>קופונים פעילים</span></div>
                <div className='coupon-stat'><span className='coupon-stat-num'>{totalUses}</span><span>שימושים עד היום</span></div>
                <div className='coupon-stat'><span className='coupon-stat-num'>{coupons.length}</span><span>קופונים בסך הכול</span></div>
            </div>

            <form className='coupon-form order_group' onSubmit={submit}>
                <h2 className='tital'>{editing ? `עריכת הקופון ${editing}` : 'קופון חדש'}</h2>

                <label>שם הקופון (אותיות גדולות באנגלית ומספרים)
                    <input
                        value={form.code}
                        onChange={(e) => setForm({ ...form, code: e.target.value.toUpperCase().replace(/[^A-Z0-9]/g, '') })}
                        placeholder='למשל SPRING10'
                        maxLength={20}
                        disabled={!!editing}
                        required
                        dir='ltr'
                    />
                </label>

                <div className='coupon-type'>
                    <label><input type='radio' name='type' checked={form.type === 'percent'} onChange={() => setForm({ ...form, type: 'percent' })} /> הנחה באחוזים</label>
                    <label><input type='radio' name='type' checked={form.type === 'amount'} onChange={() => setForm({ ...form, type: 'amount' })} /> הנחה בסכום קבוע</label>
                </div>
                <label>{form.type === 'percent' ? 'כמה אחוז הנחה (1-100)' : 'כמה שקלים הנחה'}
                    <input type='number' min='1' max={form.type === 'percent' ? 100 : 10000} step='1' value={form.value} onChange={set('value')} required />
                </label>

                <div className='coupon-row'>
                    <label>מתחיל ב- (אפשר להשאיר ריק - מיד)
                        <input type='date' value={form.valid_from} onChange={set('valid_from')} />
                    </label>
                    <label>מסתיים ב- (כולל היום הזה)
                        <input type='date' value={form.valid_until} onChange={set('valid_until')} required />
                    </label>
                </div>

                <div className='coupon-row'>
                    <label>כמה פעמים כל לקוח יכול להשתמש
                        <input type='number' min='1' max='100' value={form.max_uses_per_customer} onChange={set('max_uses_per_customer')} required />
                    </label>
                    <label>הגבלת שימושים לכל הלקוחות יחד (ריק = בלי הגבלה)
                        <input type='number' min='1' value={form.max_total_uses} onChange={set('max_total_uses')} placeholder='בלי הגבלה' />
                    </label>
                </div>

                <label>הערה פנימית (רק את רואה, לא הלקוחות)
                    <input value={form.description} onChange={set('description')} maxLength={200} placeholder='למשל: מבצע פתיחה, פוסט באינסטגרם' />
                </label>

                {error && <p className='error_server' role='alert'>{error}</p>}
                {message && <p className='coupon-ok' role='status'>{message}</p>}

                <div className='order_row_actions'>
                    <button className='btn' type='submit' disabled={busy}>{editing ? 'שמירת שינויים' : 'יצירת קופון'}</button>
                    {editing && <button className='btn btn-ghost' type='button' onClick={reset}>ביטול עריכה</button>}
                </div>
            </form>

            <div className='coupon-list'>
                {coupons.length === 0 && <p>עוד אין קופונים</p>}
                {coupons.map(c => {
                    const st = STATUS[c.status] || STATUS.off;
                    return (
                        <div className='coupon-card order_group' key={c.code}>
                            <div className='coupon-card-head'>
                                <span className='coupon-code' dir='ltr'>{c.code}</span>
                                <span className={`coupon-status ${st.cls}`}>{st.label}</span>
                            </div>
                            <p className='coupon-discount'>{discountText(c)}</p>
                            {c.description && <p className='coupon-desc'>{c.description}</p>}
                            <ul className='coupon-facts'>
                                <li>תוקף: {c.valid_from ? `${formatDay(c.valid_from)} עד ` : 'עד '}{formatDay(c.valid_until)}</li>
                                <li>שימוש ללקוח: {c.max_uses_per_customer === 1 ? 'פעם אחת' : `עד ${c.max_uses_per_customer} פעמים`}</li>
                                <li>נוצל: {c.used_count}{c.max_total_uses != null ? ` מתוך ${c.max_total_uses}` : ' פעמים'}</li>
                            </ul>
                            <div className='order_row_actions'>
                                <button className='btn' type='button' onClick={() => startEdit(c)}>עריכה</button>
                                <button className={c.active ? 'btn btn-cancel' : 'btn'} type='button' onClick={() => toggle(c)}>
                                    {c.active ? 'כיבוי' : 'הפעלה'}
                                </button>
                            </div>
                        </div>
                    );
                })}
            </div>
        </div>
    )
}

export default AdminCoupons
