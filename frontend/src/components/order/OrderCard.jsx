import { discountLabel } from '../../utils/discountLabel';
import React, { useRef, useState } from 'react'
import DeliveryPicker from './DeliveryPicker';
import './Order.css';
import AddIcon from '@mui/icons-material/Add';
import RemoveIcon from '@mui/icons-material/Remove';
import DeleteIcon from '@mui/icons-material/Delete';
import SendIcon from '@mui/icons-material/Send';
import { getOrderStatusLabel } from '../../utils/orderStatus';
import BoxContents from './BoxContents';
import RoundPhoto from '../common/RoundPhoto';
import { boxImageForCategory } from '../../config/chocolateBoxes';
import EditIcon from '@mui/icons-material/Edit';
import { readyEstimateText } from '../../utils/readyEstimate';

// Matches orders.note VARCHAR(500) and the check in OrderController.
const MAX_NOTE_LENGTH = 500;

function OrderCard({ order, remove, add, removeBox, editBox, deleteOrder, sendOrder, applyCoupon, removeCoupon, deliveryOptions, lastDelivery, profileAddress, setDelivery, removeDelivery }) {
    const pickerRef = useRef(null);
    const [note, setNote] = useState('');
    const [couponCode, setCouponCode] = useState('');
    const [couponError, setCouponError] = useState('');
    const [couponBusy, setCouponBusy] = useState(false);
    const submitCoupon = async (e) => {
        e.preventDefault();
        if (!couponCode.trim() || couponBusy) return;
        setCouponBusy(true);
        const error = await applyCoupon(couponCode.trim());
        setCouponBusy(false);
        setCouponError(error || '');
        if (!error) setCouponCode('');
    };
    // The total includes the delivery fee, which is not part of the coupon's discount.
    const deliveryFee = order.delivery ? Number(order.delivery.fee) : 0;
    const discountAmount = order.coupon_code && order.subtotal_price != null
        ? Number((Number(order.subtotal_price) - (Number(order.total_price) - deliveryFee)).toFixed(2))
        : null;
    // Defensive - a "TypeError: .map is not a function" crashed this whole
    // page (before the ErrorBoundary existed to at least catch it) on an
    // order whose order_items apparently wasn't an array at render time.
    // Root cause not confirmed (server-side, order_items is always set to a
    // list, never left null/undefined) - guarding here either way, same as
    // the null-favorite crash fix, rather than leaving every render of this
    // component one bad response away from taking down the page again.
    const orderItems = Array.isArray(order.order_items) ? order.order_items : [];
    return (
        <>
            <div key={order.id} className='orderCard'>

                <div className='orderHeader'>
                    <h3>הזמנה מס' {order.id}</h3>
                    <h3>מצב הזמנה: {getOrderStatusLabel(order.status)}</h3>
                    <h3>תאריך הזמנה: {order.order_date}</h3>
                    <h3>מחיר כולל: ₪{order.total_price}</h3>
                </div>

                <div className='orderItemContainer'>
                    {orderItems.map(oi => (
                        <div key={oi.id} className={oi.composition ? 'orderItem orderItem-box' : 'orderItem'}>
                            {(oi.image || boxImageForCategory(oi.category))
                                ? (oi.composition
                                    ? <RoundPhoto className='box-photo' src={oi.image || boxImageForCategory(oi.category)} alt={oi.name} />
                                    : <img src={oi.image || boxImageForCategory(oi.category)} alt={oi.name} />)
                                : <div className='img-placeholder' aria-hidden="true" />}
                            <div className='orderItemInfo'>
                                <h3>{oi.name}</h3>
                                <p>{oi.description}</p>
                                <BoxContents composition={oi.composition} />
                            </div>
                            <div className='orderItemQuantity'>
                                {oi.composition ? (
                                    // A box is one fixed line: no +/- steppers, it can be edited or removed.
                                    <div className='box-actions'>
                                        <button type='button' className='btn btn-ghost' onClick={() => { editBox(oi) }}>
                                            <EditIcon fontSize="small" /> עריכת המארז
                                        </button>
                                        <button type='button' className='btn btn-ghost' onClick={() => { removeBox(oi.id) }}>
                                            <DeleteIcon fontSize="small" /> הסרת המארז
                                        </button>
                                    </div>
                                ) : (
                                    <div className='quantity'>
                                        <RemoveIcon className='icon' onClick={() => { remove(oi.product_id, oi.product_type) }} />
                                        <h3 className='number'>{oi.quantity}</h3>
                                        <AddIcon className='icon' onClick={() => { add(oi.product_id, oi.product_type) }} />
                                    </div>
                                )}
                                <h3 className='number'>₪{oi.total_price}</h3>
                            </div>
                        </div>
                    ))}
                </div>

                {applyCoupon && (
                    <div className='orderCoupon'>
                        {order.coupon_code ? (
                            <div className='coupon-applied'>
                                <span>קופון <strong>{order.coupon_code}</strong> ({discountLabel(order)}) הופעל</span>
                                <button type='button' className='btn btn-ghost' onClick={removeCoupon}>הסרה</button>
                            </div>
                        ) : (
                            <form onSubmit={submitCoupon}>
                                <label htmlFor={`order-coupon-${order.id}`}>יש לך קוד קופון?</label>
                                <div className='coupon-row'>
                                    <input
                                        id={`order-coupon-${order.id}`}
                                        type='text'
                                        autoComplete='off'
                                        maxLength={50}
                                        placeholder="הזינו קוד"
                                        value={couponCode}
                                        onChange={(e) => setCouponCode(e.target.value)}
                                    />
                                    <button type='submit' className='btn btn-ghost' disabled={couponBusy || !couponCode.trim()}>הפעלה</button>
                                </div>
                                {couponError && <p className='coupon-error' role='alert'>{couponError}</p>}
                            </form>
                        )}
                    </div>
                )}

                {discountAmount !== null && (
                    <div className='orderDiscount'>
                        <span>סכום לפני הנחה: ₪{order.subtotal_price}</span>
                        <span>הנחת קופון: -₪{discountAmount}</span>
                    </div>
                )}

                {setDelivery && deliveryOptions && (
                    <DeliveryPicker
                        ref={pickerRef}
                        order={order}
                        options={deliveryOptions}
                        last={lastDelivery}
                        profileAddress={profileAddress}
                        setDelivery={setDelivery}
                        removeDelivery={removeDelivery}
                    />
                )}

                {order.delivery && (
                    <div className='orderDiscount'>
                        <span>משלוח ל{order.delivery.city}</span>
                        <span>₪{order.delivery.fee}</span>
                    </div>
                )}

                <div className='orderTotal'>
                    <span className='label'>סה"כ לתשלום</span>
                    <span className='number'>₪{order.total_price}</span>
                </div>

                <div className='orderNote'>
                    <label htmlFor={`order-note-${order.id}`}>הערה להזמנה (לא חובה)</label>
                    <textarea
                        id={`order-note-${order.id}`}
                        rows={3}
                        maxLength={MAX_NOTE_LENGTH}
                        placeholder="למשל: בקשות מיוחדות, שעת איסוף מועדפת..."
                        value={note}
                        onChange={(e) => setNote(e.target.value)}
                    />
                    <span className='note-counter'>{note.length}/{MAX_NOTE_LENGTH}</span>
                </div>

                <p className='lead-time'>{readyEstimateText()}</p>

                <div className='btns'>
                    <button className='btn btn-ghost' onClick={() => { deleteOrder(order.id) }}>
                        <DeleteIcon fontSize="small" /> מחיקת הזמנה
                    </button>
                    <button
                        className='btn btn-primary'
                        onClick={async () => { if (pickerRef.current && !(await pickerRef.current.flush())) return; sendOrder(note) }}
                    >
                        שליחת הזמנה <SendIcon fontSize="small" />
                    </button>
                </div>
            </div>
        </>
    )
}

export default OrderCard
