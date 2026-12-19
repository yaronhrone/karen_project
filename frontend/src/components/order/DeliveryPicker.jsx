import React, { forwardRef, useEffect, useImperativeHandle, useState } from 'react'

const MAX_NOTE = 300;
const OTHER = '__other';

// Pickup or delivery for the open order. With delivery: a place from Keren's
// list (the fee follows from it), an address that may stay empty (some places
// have no street or house number - then the note says where), and a note.
// Saves to the server as the customer goes; flush() saves anything still
// unsaved right before the order is sent.
const DeliveryPicker = forwardRef(function DeliveryPicker({ order, options, last, profileAddress, setDelivery, removeDelivery }, ref) {
    const saved = order.delivery;
    const [mode, setMode] = useState(saved ? 'delivery' : 'pickup');
    const [city, setCity] = useState(saved ? saved.city : '');
    const [address, setAddress] = useState(saved ? (saved.address || '') : '');
    const [note, setNote] = useState(saved ? (saved.note || '') : '');
    const [error, setError] = useState('');
    const [busy, setBusy] = useState(false);

    const served = (name) => options.some(o => o.city === name);

    // Fill the form in from the customer's last delivery, or else the address in their profile.
    useEffect(() => {
        if (saved || city || address) return;
        if (last) {
            if (served(last.city)) setCity(last.city);
            setAddress(last.address || '');
            setNote(last.note || '');
        } else if (profileAddress) {
            setAddress(profileAddress);
        }
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [last, profileAddress, options]);

    const dirty = () => !saved || saved.city !== city || (saved.address || '') !== address.trim() || (saved.note || '') !== note.trim();

    const save = async (nextCity = city, nextAddress = address, nextNote = note) => {
        if (!nextCity || nextCity === OTHER) return false;
        setBusy(true);
        const problem = await setDelivery({ city: nextCity, address: nextAddress.trim(), note: nextNote.trim() });
        setBusy(false);
        setError(problem || '');
        return !problem;
    };

    useImperativeHandle(ref, () => ({
        // True when the order may be sent: pickup, or a delivery that is saved.
        flush: async () => {
            if (mode === 'pickup') return true;
            if (!city || city === OTHER) {
                setError(city === OTHER ? 'אין משלוח לישוב הזה - בחרו ישוב מהרשימה או איסוף עצמי' : 'יש לבחור ישוב למשלוח');
                return false;
            }
            return dirty() ? save() : true;
        },
    }));

    const choosePickup = async () => {
        setMode('pickup');
        setError('');
        if (saved) await removeDelivery();
    };

    const chooseDelivery = async () => {
        setMode('delivery');
        if (city && served(city) && dirty()) await save();
    };

    const onCity = async (e) => {
        const value = e.target.value;
        setCity(value);
        setError('');
        if (value && value !== OTHER) await save(value);
        // Not served: drop the saved delivery so the fee does not stay on the total.
        else if (value === OTHER && saved) await removeDelivery();
    };

    return (
        <div className='orderDelivery'>
            <div className='delivery-choice' role='radiogroup' aria-label='איסוף או משלוח'>
                <label className={mode === 'pickup' ? 'delivery-option active' : 'delivery-option'}>
                    <input type='radio' name={`delivery-${order.id}`} checked={mode === 'pickup'} onChange={choosePickup} />
                    איסוף עצמי
                </label>
                <label className={mode === 'delivery' ? 'delivery-option active' : 'delivery-option'}>
                    <input type='radio' name={`delivery-${order.id}`} checked={mode === 'delivery'} onChange={chooseDelivery} />
                    משלוח
                </label>
            </div>

            {mode === 'delivery' && (
                <div className='delivery-form'>
                    <label htmlFor={`delivery-city-${order.id}`}>ישוב</label>
                    <select id={`delivery-city-${order.id}`} value={city} onChange={onCity} autoComplete='address-level2' disabled={busy}>
                        <option value=''>בחרו ישוב</option>
                        {options.map(o => (
                            <option key={o.city} value={o.city}>{o.city} (₪{Number(o.price)})</option>
                        ))}
                        <option value={OTHER}>ישוב אחר</option>
                    </select>
                    {city === OTHER && (
                        <p className='delivery-warning' role='alert'>
                            אין משלוח לישוב הזה. אפשר לבחור באיסוף עצמי.
                            <button type='button' className='btn btn-ghost' onClick={choosePickup}>מעבר לאיסוף עצמי</button>
                        </p>
                    )}

                    <label htmlFor={`delivery-address-${order.id}`}>רחוב ומספר בית (אפשר להשאיר ריק אם אין)</label>
                    <input
                        id={`delivery-address-${order.id}`}
                        type='text'
                        autoComplete='street-address'
                        maxLength={255}
                        placeholder='למשל: הרימון 12'
                        value={address}
                        onChange={(e) => setAddress(e.target.value)}
                        onBlur={() => { if (city && city !== OTHER && dirty()) save(); }}
                    />

                    <label htmlFor={`delivery-note-${order.id}`}>הערה למשלוח (לא חובה)</label>
                    <input
                        id={`delivery-note-${order.id}`}
                        type='text'
                        autoComplete='off'
                        maxLength={MAX_NOTE}
                        placeholder='למשל: אין מספר בית, הבית ליד הפרדס'
                        value={note}
                        onChange={(e) => setNote(e.target.value)}
                        onBlur={() => { if (city && city !== OTHER && dirty()) save(); }}
                    />

                    <p className='delivery-time'>
                        המשלוח יגיע עד יומיים עבודה מהרגע שההזמנה מוכנה. קרן תיצור איתך קשר לתיאום מועד המשלוח.
                    </p>
                    {error && <p className='delivery-error' role='alert'>{error}</p>}
                </div>
            )}
        </div>
    );
});

export default DeliveryPicker;
