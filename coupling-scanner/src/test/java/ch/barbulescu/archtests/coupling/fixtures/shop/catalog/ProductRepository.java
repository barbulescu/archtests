package ch.barbulescu.archtests.coupling.fixtures.shop.catalog;

public interface ProductRepository {
    Product find(String id);
}
