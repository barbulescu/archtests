package com.example.shop;

import com.example.shop.application.PlaceOrder;
import com.example.shop.infrastructure.InMemoryOrderRepository;
import com.example.shop.web.OrderController;

/** The composition root: the only class that knows every layer. */
public final class ShopApplication {

    private ShopApplication() {
    }

    public static OrderController wire() {
        return new OrderController(new PlaceOrder(new InMemoryOrderRepository()));
    }
}
