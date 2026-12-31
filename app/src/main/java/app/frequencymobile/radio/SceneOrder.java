package app.frequencymobile.radio;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Alternates between a game's loading screens and the scenes drawn for this app. */
final class SceneOrder {
    private SceneOrder() {}

    /** @return each picture once if there are as many of both, otherwise the shorter list repeats */
    static List<String> mix(List<String> screens, List<String> drawings, Random random) {
        List<String> first = new ArrayList<>(screens), second = new ArrayList<>(drawings);
        Collections.shuffle(first, random);
        Collections.shuffle(second, random);
        if (first.isEmpty()) return second;
        if (second.isEmpty()) return first;
        List<String> order = new ArrayList<>();
        for (int i = 0; i < Math.max(first.size(), second.size()); i++) {
            order.add(first.get(i % first.size()));
            order.add(second.get(i % second.size()));
        }
        return order;
    }
}
