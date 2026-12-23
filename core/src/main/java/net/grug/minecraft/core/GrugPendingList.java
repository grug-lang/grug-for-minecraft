package net.grug.minecraft.core;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.function.Predicate;

/**
 * A list whose iteration leaves out the elements that are not ready yet, while keeping them.
 *
 * <p>It stands in for the game's list of server connections on a version whose network tick drops a
 * connection that was added to the list but is not connected yet (#3162). The tick iterates the
 * list, so an element the iteration never returns can be neither ticked nor removed; it is returned
 * from the first iteration after it stops being pending.
 *
 * <p>{@code add} and the caller's iteration take the list's own monitor, as with {@code
 * Collections.synchronizedList}.
 */
public final class GrugPendingList<E> extends ArrayList<E> {

    private static final long serialVersionUID = 1L;

    private final transient Predicate<? super E> pending;

    public GrugPendingList(Predicate<? super E> pending) {
        this.pending = pending;
    }

    @Override
    public synchronized boolean add(E element) {
        return super.add(element);
    }

    /** The elements that are not pending. The caller holds the list's monitor while iterating. */
    @Override
    public Iterator<E> iterator() {
        return new Iterator<E>() {
            private int next = 0;
            private int current = -1;

            @Override
            public boolean hasNext() {
                while (next < size() && pending.test(get(next))) {
                    next++;
                }
                return next < size();
            }

            @Override
            public E next() {
                if (!hasNext()) {
                    throw new NoSuchElementException();
                }
                current = next++;
                return get(current);
            }

            @Override
            public void remove() {
                if (current < 0) {
                    throw new IllegalStateException();
                }
                GrugPendingList.this.remove(current);
                next = current;
                current = -1;
            }
        };
    }
}
