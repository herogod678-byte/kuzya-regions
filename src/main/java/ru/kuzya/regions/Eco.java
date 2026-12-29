package ru.kuzya.regions;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.UUID;
import org.bukkit.plugin.Plugin;

/** Мост к экономике KuzyaShop (коины и донат $ в центах) без общей компиляции — через рефлексию. */
final class Eco {
    private final Plugin shop;
    private final Object eco;
    private final Method coins;
    private final Method donate;
    private final Method addCoins;
    private final Method addDonate;
    private final Method takeCoins;
    private final Method takeDonate;

    Eco(Plugin shop) throws ReflectiveOperationException {
        this.shop = shop;
        this.eco = shop.getClass().getMethod("eco").invoke(shop);
        Class<?> c = eco.getClass();
        coins = c.getMethod("coins", UUID.class);
        donate = c.getMethod("donate", UUID.class);
        addCoins = c.getMethod("addCoins", UUID.class, long.class);
        addDonate = c.getMethod("addDonate", UUID.class, long.class);
        takeCoins = c.getMethod("takeCoins", UUID.class, long.class);
        takeDonate = c.getMethod("takeDonate", UUID.class, long.class);
    }

    private Object call(Method m, Object... args) {
        try {
            return m.invoke(eco, args);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("Ошибка обращения к экономике KuzyaShop: " + ex.getMessage(), ex);
        }
    }

    long coins(UUID id) { return (Long) call(coins, id); }
    long donate(UUID id) { return (Long) call(donate, id); }
    void addCoins(UUID id, long n) { call(addCoins, id, n); }
    void addDonate(UUID id, long n) { call(addDonate, id, n); }
    boolean takeCoins(UUID id, long n) { return (Boolean) call(takeCoins, id, n); }
    boolean takeDonate(UUID id, long n) { return (Boolean) call(takeDonate, id, n); }

    String coinsText(long v) {
        String sym = shop.getConfig().getString("currency.coins.symbol", "&6⛁");
        return sym + " &f" + String.format(Locale.US, "%,d", v).replace(',', ' ');
    }

    String donateText(long cents) {
        String sym = shop.getConfig().getString("currency.donate.symbol", "&a$");
        return sym + "&f" + String.format(Locale.US, "%.2f", cents / 100.0);
    }
}
