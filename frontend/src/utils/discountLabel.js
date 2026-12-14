// "10% הנחה" for a percent coupon, "₪20 הנחה" for a fixed-amount one.
export const discountLabel = (order) => {
    if (order.discount_percent) {
        return `${order.discount_percent}% הנחה`;
    }
    if (order.discount_amount) {
        return `₪${Number(order.discount_amount)} הנחה`;
    }
    return 'הנחה';
};
