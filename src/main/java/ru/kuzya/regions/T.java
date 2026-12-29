package ru.kuzya.regions;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

/** Помощник для текста с цветами через &. */
final class T {
    private static final LegacyComponentSerializer L = LegacyComponentSerializer.legacyAmpersand();

    private T() {}

    /** Обычное сообщение. */
    static Component m(String s) {
        return L.deserialize(s);
    }

    /** Текст для предметов (без курсива). */
    static Component c(String s) {
        return L.deserialize(s).decoration(TextDecoration.ITALIC, false);
    }
}
