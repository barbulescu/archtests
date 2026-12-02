package ch.barbulescu.archtests.fixtures.presets.invalid.web;

@org.springframework.web.bind.annotation.RestController public class OrderController { @org.springframework.beans.factory.annotation.Autowired ch.barbulescu.archtests.fixtures.presets.invalid.application.PlaceOrder placeOrder; void show() { System.out.println(placeOrder); } }
