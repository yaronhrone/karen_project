import { discountLabel } from '../../utils/discountLabel';
import React from 'react'
import './Order.css';
import { getOrderStatusLabel } from '../../utils/orderStatus';
import BoxContents from './BoxContents';
import RoundPhoto from '../common/RoundPhoto';
import { boxImageForCategory } from '../../config/chocolateBoxes';

// highlightDelivery: only Keren's board turns delivery orders blue; customers see the normal card.
function OrderFinish({ order, highlightDelivery = false }) {
    // See the matching guard/comment in OrderCard.jsx.
    const orderItems = Array.isArray(order.order_items) ? order.order_items : [];
    // Same statuses the admin board's own "ביטול הזמנה" button allows
    // cancelling from (see OrderService.SETTABLE_STATUSES/AdminOrders.jsx) -
    // there's no customer-facing cancel action, so this only makes sense to
    // show while cancelling is actually still possible on Keren's side.
    const isCancellable = order.status === 'RECEIVED' || order.status === 'IN_PROGRESS';

    return (
        <div className={order.delivery && highlightDelivery ? 'orderCard orderCard-delivery' : 'orderCard'}>
            <div className='orderHeader'>
                <h3>הזמנה מס' {order.id}</h3>
                <h3>מצב הזמנה: {getOrderStatusLabel(order.status)}</h3>
                <h3>תאריך הזמנה: {order.order_date}</h3>
                {order.ready_by && <h3>מוכן ב-: {order.ready_by}</h3>}
                {/* ready_at/sent_at are the actual dates each stage happened
                    (server-stamped when Keren advances the status) -
                    different from ready_by above, which is a target date she
                    optionally sets while the order is still RECEIVED. */}
                {order.ready_at && <h3>מוכן בתאריך: {order.ready_at}</h3>}
                {order.sent_at && <h3>נשלח בתאריך: {order.sent_at}</h3>}
                <h3>מחיר כולל: ₪{order.total_price}</h3>
                {order.delivery
                    ? <h3 className={highlightDelivery ? 'delivery-badge' : undefined}>משלוח ל{order.delivery.city}: ₪{order.delivery.fee}</h3>
                    : <h3 className={highlightDelivery ? 'pickup-badge' : undefined}>איסוף עצמי</h3>}
                {order.coupon_code && <h3>קופון {order.coupon_code}: {discountLabel(order)}</h3>}
                {isCancellable && (
                    <p className='cancel-note'>לביטול ההזמנה יש לשלוח הודעת WhatsApp לקרן</p>
                )}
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
                            {!oi.composition && <span className='number'>כמות: {oi.quantity}</span>}
                            <span className='number'>₪{oi.total_price}</span>
                        </div>
                    </div>
                ))}
            </div>
            {order.delivery && (
                <div className='orderNote orderNote-readonly'>
                    <span className='label'>כתובת למשלוח</span>
                    <p>{order.delivery.city}{order.delivery.address ? `, ${order.delivery.address}` : ' (ללא כתובת)'}</p>
                    {order.delivery.note && <p>הערה למשלוח: {order.delivery.note}</p>}
                </div>
            )}
            {order.note && (
                <div className='orderNote orderNote-readonly'>
                    <span className='label'>הערה להזמנה</span>
                    <p>{order.note}</p>
                </div>
            )}
        </div>
    )
}

export default OrderFinish
