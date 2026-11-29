package ch.barbulescu.archtests.fixtures.spring.invalid.service;

@org.springframework.transaction.annotation.Transactional public class OrderService { ch.barbulescu.archtests.fixtures.spring.invalid.persistence.OrderRepository orders; ch.barbulescu.archtests.fixtures.spring.invalid.persistence.CustomerRepository customers; }
