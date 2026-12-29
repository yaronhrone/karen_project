// A guest's cart lives in the browser, so there is no server-side
// Idempotency-Key to absorb an accidental double click. Same idea as
// DOUBLE_CLICK_MS in apiService.js: a second click on the same product within
// the window is treated as part of the same double click and ignored.
export const GUEST_DOUBLE_CLICK_MS = 1200;

const lastClick = new Map();

export const allowGuestClick = (itemId, now = Date.now()) => {
    const prev = lastClick.get(itemId);
    if (prev !== undefined && now - prev < GUEST_DOUBLE_CLICK_MS) return false;
    lastClick.set(itemId, now);
    return true;
};
