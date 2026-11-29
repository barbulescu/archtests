package ch.barbulescu.archtests.fixtures.layers.invalid;

public class App { ch.barbulescu.archtests.fixtures.layers.invalid.application.PlaceOrder wire() { return new ch.barbulescu.archtests.fixtures.layers.invalid.application.PlaceOrder(new ch.barbulescu.archtests.fixtures.layers.invalid.infrastructure.InMemoryOrders()); } }
