package ru.kuzya.regions;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** Метка для наших меню. */
public final class MenuHolder implements InventoryHolder {
    public final String type;
    public final UUID owner;
    public final List<UUID> ids = new ArrayList<>();
    private Inventory inv;

    public MenuHolder(String type, UUID owner) {
        this.type = type;
        this.owner = owner;
    }

    public void setInventory(Inventory inv) {
        this.inv = inv;
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }
}
