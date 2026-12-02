package com.example.shop.domain;

/** A port: the domain says what it needs, infrastructure provides it. */
public interface OrderRepository {

    void save(Order order);
}
