// Dessert cups are ordered per kind: the first add puts DESSERT_CUP_MIN in the
// cart (the smallest batch that is made), every further add is one more.
// Keep DESSERT_CUP_MIN equal to dessert-cups.min in the users-service
// application.yaml - the server is the one that enforces it.
export const DESSERT_CUP_CATEGORY = 'dessert-cup';
export const DESSERT_CUP_MIN = 10;
export const isDessertCup = (item) => item?.category === DESSERT_CUP_CATEGORY;
