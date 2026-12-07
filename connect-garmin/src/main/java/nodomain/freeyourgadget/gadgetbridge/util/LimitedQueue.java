/*  Igor Connect : remplaçant minimal, au même nom, d'une classe du cœur de Gadgetbridge (voir GADGETBRIDGE.md).
    Ce fichier fait partie d'Igor Connect, sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.util;

import java.util.Iterator;
import java.util.LinkedList;
import java.util.Map;

/** Même comportement que celui de Gadgetbridge, sans android.util.Pair. */
public class LimitedQueue<K, V> {
    private final int limit;
    private final LinkedList<Map.Entry<K, V>> list = new LinkedList<>();

    public LimitedQueue(final int limit) {
        this.limit = limit;
    }

    synchronized public void add(final K id, final V obj) {
        if (list.size() > limit - 1) {
            list.removeFirst();
        }
        list.add(new java.util.AbstractMap.SimpleImmutableEntry<>(id, obj));
    }

    synchronized public void remove(final K id) {
        for (final Iterator<Map.Entry<K, V>> it = list.iterator(); it.hasNext(); ) {
            if (id.equals(it.next().getKey())) {
                it.remove();
            }
        }
    }

    synchronized public V lookup(final K id) {
        for (final Map.Entry<K, V> entry : list) {
            if (id.equals(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    synchronized public void clear() {
        list.clear();
    }
}
