package com.example.fortunedie;

import java.util.*;

/** Each item is priced exactly once, outward from the raw materials, so recipe loops can't drain values. */
public final class Pricing {
    public static final class Recipe<T> {
        final T out; final int count; final List<List<T>> slots;
        double total; int waiting; final boolean[] done;
        public Recipe(T out, int count, List<List<T>> slots) {
            this.out = out; this.count = count; this.slots = slots;
            this.waiting = slots.size(); this.done = new boolean[slots.size()];
        }
    }

    public static <T> Map<T, Double> solve(Map<T, Double> fixed, Map<T, Double> fallback, List<Recipe<T>> recipes) {
        Map<T, List<Object[]>> uses = new HashMap<>();
        Set<T> craftable = new HashSet<>();
        for (Recipe<T> r : recipes) {
            craftable.add(r.out);
            for (int i = 0; i < r.slots.size(); i++)
                for (T option : r.slots.get(i))
                    uses.computeIfAbsent(option, k -> new ArrayList<>()).add(new Object[]{r, i});
        }
        Map<T, Double> prices = new HashMap<>();
        PriorityQueue<Map.Entry<T, Double>> queue = new PriorityQueue<>(Map.Entry.comparingByValue());
        fixed.forEach((k, v) -> queue.add(new AbstractMap.SimpleEntry<>(k, v)));
        fallback.forEach((k, v) -> {
            if (!craftable.contains(k) && !fixed.containsKey(k)) queue.add(new AbstractMap.SimpleEntry<>(k, v));
        });
        Iterator<Map.Entry<T, Double>> leftovers = fallback.entrySet().iterator();
        while (true) {
            while (!queue.isEmpty()) {
                Map.Entry<T, Double> next = queue.poll();
                if (prices.putIfAbsent(next.getKey(), next.getValue()) != null) continue;
                for (Object[] use : uses.getOrDefault(next.getKey(), Collections.emptyList())) {
                    @SuppressWarnings("unchecked") Recipe<T> r = (Recipe<T>) use[0];
                    int slot = (Integer) use[1];
                    if (r.done[slot]) continue;
                    r.done[slot] = true;
                    r.total += next.getValue();
                    if (--r.waiting == 0 && !fixed.containsKey(r.out))
                        queue.add(new AbstractMap.SimpleEntry<>(r.out, Math.max(0.1, r.total / r.count)));
                }
            }
            // Items reachable only through a loop get their fallback price, one at a time.
            while (leftovers.hasNext() && queue.isEmpty()) {
                Map.Entry<T, Double> e = leftovers.next();
                if (!prices.containsKey(e.getKey())) queue.add(e);
            }
            if (queue.isEmpty()) return prices;
        }
    }
}
