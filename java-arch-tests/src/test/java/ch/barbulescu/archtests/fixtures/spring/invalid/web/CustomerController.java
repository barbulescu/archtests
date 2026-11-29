package ch.barbulescu.archtests.fixtures.spring.invalid.web;

@org.springframework.stereotype.Controller public class CustomerController { ch.barbulescu.archtests.fixtures.spring.invalid.persistence.CustomerRepository customers; @org.springframework.transaction.annotation.Transactional void update() {} }
