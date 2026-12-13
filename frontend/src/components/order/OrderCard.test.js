import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import OrderCard from './OrderCard';

const baseOrder = {
    id: 7, status: 'OPEN', order_date: '2026-12-14', total_price: '200.00', order_items: [],
};
const noop = () => {};

function renderCard(order, extra = {}) {
    return render(
        <OrderCard order={order} remove={noop} add={noop} removeBox={noop} editBox={noop}
                   deleteOrder={noop} sendOrder={noop} applyCoupon={jest.fn().mockResolvedValue(null)}
                   removeCoupon={noop} {...extra} />
    );
}

test('shows a coupon box when no coupon is applied and sends the typed code', async () => {
    const applyCoupon = jest.fn().mockResolvedValue(null);
    renderCard(baseOrder, { applyCoupon });
    fireEvent.change(screen.getByPlaceholderText('הזינו קוד'), { target: { value: 'OPENWEB' } });
    fireEvent.click(screen.getByRole('button', { name: 'הפעלה' }));
    await waitFor(() => expect(applyCoupon).toHaveBeenCalledWith('OPENWEB'));
});

test('shows the sentence the server gave when the coupon is refused', async () => {
    renderCard(baseOrder, { applyCoupon: jest.fn().mockResolvedValue('הקופון פג תוקף') });
    fireEvent.change(screen.getByPlaceholderText('הזינו קוד'), { target: { value: 'OLD' } });
    fireEvent.click(screen.getByRole('button', { name: 'הפעלה' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('הקופון פג תוקף');
});

test('shows the price before and after the discount once a coupon is applied', () => {
    renderCard({ ...baseOrder, total_price: '180.00', subtotal_price: '200.00', coupon_code: 'OPENWEB', discount_percent: 10 });
    expect(screen.getByText('OPENWEB')).toBeInTheDocument();
    expect(screen.getByText('סכום לפני הנחה: ₪200.00')).toBeInTheDocument();
    expect(screen.getByText('הנחת קופון: -₪20.00')).toBeInTheDocument();
    expect(screen.queryByPlaceholderText('הזינו קוד')).not.toBeInTheDocument();
});
