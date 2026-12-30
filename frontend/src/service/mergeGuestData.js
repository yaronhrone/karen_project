import { addItemToOrder, addItemToFavorite, addBoxToOrder, getItemById } from './apiService';
import { isDessertCup, DESSERT_CUP_MIN } from '../config/dessertCups';

// Called right after a successful login/register (password or Google), once
// the JWT is already saved to localStorage. Replays whatever a guest built
// up locally (cart + favorites) onto their real account, then wipes the
// local copies so it isn't replayed again on a future login.
//
// addItemToOrder/addItemToFavorite already carry the auth header themselves
// (apiService's getAuthHeader reads the token that was just saved), and this
// is the same "call once per unit" technique ChocolateList's logged-in
// sendOrder already uses to build up an order - no new backend behavior.
//
// Each call is wrapped individually so one failed item (e.g. it was deleted
// from the catalog since it was added to the guest cart) doesn't abort the
// rest of the merge.
//
// A failure that looks temporary (no response at all, or a 5xx) is retried
// once, and if it still fails the item goes back into the guest cart instead
// of being thrown away with the rest - the cart is cleared below either way,
// so before this a single network hiccup during login silently lost items.
// A 4xx (item no longer exists, bad request) is permanent: retrying or
// keeping it would just fail again at every future login, so it is dropped.
const tryOnce = async (action, itemId) => {
  try {
    await action(itemId);
    return 'ok';
  } catch (err) {
    const transient = !err.response || err.response.status >= 500;
    return transient ? 'transient' : 'permanent';
  }
};

const mergeItem = async (action, itemId) => {
  const first = await tryOnce(action, itemId);
  return first === 'transient' ? tryOnce(action, itemId) : first;
};

const addBoxLine = (box) => addBoxToOrder(
  box.boxItemId,
  box.chocolates.map(({ id, quantity }) => ({ id, quantity })),
);

// boxes: the guest's chocolate boxes (CartContext's cartBoxes). Each becomes
// its own order line; one that keeps failing for a temporary reason goes back
// into the guest cart through addBox, like plain items do through addToCart.
export const mergeGuestDataToAccount = async (cartItems, favorites, { clearCart, clearFavorites, addToCart, boxes = [], addBox }) => {
  const hadCartItems = cartItems.length > 0 || boxes.length > 0;
  const stillFailing = [];
  const stillFailingBoxes = [];

  // The server puts a whole minimum batch in on the first add of a dessert cup,
  // so the guest's units of one must not all be replayed one by one: the first
  // call already stands for DESSERT_CUP_MIN of them. Only ids that have at
  // least that many can be dessert cups (a guest cannot hold fewer), so only
  // those are looked up.
  const skipFirst = {};
  for (const itemId of new Set(cartItems)) {
    if (cartItems.filter((id) => id === itemId).length < DESSERT_CUP_MIN) continue;
    try {
      const item = await getItemById(itemId);
      if (isDessertCup(item)) skipFirst[itemId] = DESSERT_CUP_MIN - 1;
    } catch (err) { /* unknown item: replayed like any other */ }
  }

  const started = new Set();
  for (const itemId of cartItems) {
    if (itemId in skipFirst) {
      if (started.has(itemId)) {
        // the first call already stood for the minimum batch
        if (skipFirst[itemId] > 0) { skipFirst[itemId]--; continue; }
      } else {
        started.add(itemId);
      }
    }
    if (await mergeItem(addItemToOrder, itemId) === 'transient') {
      stillFailing.push(itemId);
    }
  }

  for (const box of boxes) {
    if (await mergeItem(addBoxLine, box) === 'transient') {
      stillFailingBoxes.push(box);
    }
  }

  const uniqueFavoriteIds = [...new Set(favorites)];
  for (const itemId of uniqueFavoriteIds) {
    await mergeItem(addItemToFavorite, itemId);
  }

  clearCart();
  clearFavorites();
  if (addToCart) {
    stillFailing.forEach((itemId) => addToCart(itemId));
  }
  if (addBox) {
    stillFailingBoxes.forEach((box) => addBox(box));
  }

  return hadCartItems;
};
