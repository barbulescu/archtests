package ch.barbulescu.archtests.coupling.fixtures.suggest.va;

public class I {
    ch.barbulescu.archtests.coupling.fixtures.suggest.vb.Engine engine;
    I2 own;

    void go() {
        engine.run();
    }
}
