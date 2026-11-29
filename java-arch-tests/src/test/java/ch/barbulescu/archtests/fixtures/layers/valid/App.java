package ch.barbulescu.archtests.fixtures.layers.valid;

public class App { ch.barbulescu.archtests.fixtures.layers.valid.application.PlaceOrder wire() { return new ch.barbulescu.archtests.fixtures.layers.valid.application.PlaceOrder(new ch.barbulescu.archtests.fixtures.layers.valid.infrastructure.InMemoryOrders()); } }
