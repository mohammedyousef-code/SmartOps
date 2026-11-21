package com.smartops.interventionservice.support;

import java.util.LinkedHashMap;
import java.util.Map;

public final class Events {

    private Events() {
    }

    /** Construit une Map ordonnée qui accepte les valeurs null (contrairement à Map.of). */
    public static Map<String, Object> data(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }
}
