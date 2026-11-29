package ch.barbulescu.archtests.coupling.fixtures.shop.orders;

import ch.barbulescu.archtests.coupling.fixtures.other.Foreign;
import ch.barbulescu.archtests.coupling.fixtures.shop.billing.Invoice;
import ch.barbulescu.archtests.coupling.fixtures.shop.catalog.Product;

public class Order {
    Product product;
    Invoice invoice;
    // Outside the root: ignored.
    Foreign foreign;
}
