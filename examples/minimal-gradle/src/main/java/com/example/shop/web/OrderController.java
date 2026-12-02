package com.example.shop.web;

import com.example.shop.application.PlaceOrder;
import com.example.shop.domain.Order;

public class OrderController {

    private final PlaceOrder placeOrder;

    public OrderController(PlaceOrder placeOrder) {
        this.placeOrder = placeOrder;
    }

    public Order post(String id, long amountInCents) {
        return placeOrder.place(id, amountInCents);
    }
}
