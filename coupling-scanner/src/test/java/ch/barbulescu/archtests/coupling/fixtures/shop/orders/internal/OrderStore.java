package ch.barbulescu.archtests.coupling.fixtures.shop.orders.internal;

import ch.barbulescu.archtests.coupling.fixtures.shop.orders.api.OrderApi;

// Uses the API package that uses it: a package-level tangle inside the orders slice.
public class OrderStore {
    OrderApi api;
}
