import { allowGuestClick, GUEST_DOUBLE_CLICK_MS } from './guestClickGuard';

test('second click on same item within window is ignored', () => {
    expect(allowGuestClick(901, 1000)).toBe(true);
    expect(allowGuestClick(901, 1100)).toBe(false);
    expect(allowGuestClick(902, 1100)).toBe(true);
    expect(allowGuestClick(901, 1000 + GUEST_DOUBLE_CLICK_MS)).toBe(true);
});
