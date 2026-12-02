package com.example.shop.application;

import com.example.shop.domain.Order;
import com.example.shop.domain.OrderRepository;

public class PlaceOrder {

    private final OrderRepository orders;

    public PlaceOrder(OrderRepository orders) {
        this.orders = orders;
    }

    public Order place(String id, long amountInCents) {
        Order order = new Order(id, amountInCents);
        orders.save(order);
        return order;
    }
}
