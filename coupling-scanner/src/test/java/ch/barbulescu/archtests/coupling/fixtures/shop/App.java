package ch.barbulescu.archtests.coupling.fixtures.shop;

import ch.barbulescu.archtests.coupling.fixtures.shop.orders.OrderService;

// In the root package itself: part of no top-level slice.
public class App {
    OrderService orders;
}
