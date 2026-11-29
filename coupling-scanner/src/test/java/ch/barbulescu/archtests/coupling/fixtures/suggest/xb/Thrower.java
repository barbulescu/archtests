package ch.barbulescu.archtests.coupling.fixtures.suggest.xb;

import ch.barbulescu.archtests.coupling.fixtures.suggest.xa.Own;

public class Thrower {
    Own own;

    void fail() {
        throw new OrderFailed();
    }
}
