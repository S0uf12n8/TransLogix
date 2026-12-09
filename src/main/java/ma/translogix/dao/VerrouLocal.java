package ma.translogix.dao;

import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/** {@link UniteDeTravail#verrouLocal()}: units run one after the other inside this JVM. */
final class VerrouLocal implements UniteDeTravail {

    private final ReentrantLock verrou = new ReentrantLock(true);

    @Override
    public <T> T executer(Supplier<T> travail) {
        verrou.lock();
        try {
            return travail.get();
        } finally {
            verrou.unlock();
        }
    }
}
