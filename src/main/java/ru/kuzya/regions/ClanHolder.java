package ru.kuzya.regions;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** Метка для меню кланов и улучшений. */
public final class ClanHolder implements InventoryHolder {
    public final String type;
    public final UUID ref;
    public final List<UUID> ids = new ArrayList<>();
    public final List<String> keys = new ArrayList<>();
    private Inventory inv;

    public ClanHolder(String type, UUID ref) {
        this.type = type;
        this.ref = ref;
    }

    public void setInventory(Inventory inv) {
        this.inv = inv;
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }
}
