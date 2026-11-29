package ch.barbulescu.archtests.coupling.fixtures.shop.billing;

import ch.barbulescu.archtests.coupling.fixtures.shop.orders.Order;

// The single class dependency that closes the orders <-> billing tangle.
public class InvoiceService {
    Invoice bill(Order order) {
        return new Invoice();
    }
}
