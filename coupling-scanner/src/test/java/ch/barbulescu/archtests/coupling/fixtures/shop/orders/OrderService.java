package ch.barbulescu.archtests.coupling.fixtures.shop.orders;

import ch.barbulescu.archtests.coupling.fixtures.shop.billing.InvoiceService;
import ch.barbulescu.archtests.coupling.fixtures.shop.catalog.ProductRepository;

public class OrderService {
    ProductRepository products;
    InvoiceService invoices;

    Order place() {
        return new Order();
    }
}
