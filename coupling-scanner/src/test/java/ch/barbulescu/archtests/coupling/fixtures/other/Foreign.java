package ch.barbulescu.archtests.coupling.fixtures.other;

import ch.barbulescu.archtests.coupling.fixtures.shop.orders.OrderService;

// Outside the scanned root. Its dependency back into the shop must not create a tangle.
public class Foreign {
    OrderService orders;
}
