package ch.barbulescu.archtests.coupling.fixtures.suggest.xa;

import ch.barbulescu.archtests.coupling.fixtures.suggest.xb.OrderFailed;

// Catches an exception of xb: the one edge that closes the xa <-> xb tangle.
public class Caller {
    Own own;

    void call() {
        try {
            own.toString();
        } catch (OrderFailed e) {
            throw new IllegalStateException(e);
        }
    }
}
