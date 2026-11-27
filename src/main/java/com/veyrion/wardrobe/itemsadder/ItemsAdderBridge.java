package com.veyrion.wardrobe.itemsadder;

import com.veyrion.wardrobe.config.PluginSettings;
import java.lang.reflect.Method;
import java.util.function.Consumer;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Jembatan ke API ItemsAdder lewat reflection. Hanya memakai kelas/method yang tercantum di javadoc resmi:
 * <ul>
 *   <li>dev.lone.itemsadder.api.CustomStack#getInstance(String), #getItemStack(), #byItemStack(ItemStack), #getNamespacedID()</li>
 *   <li>dev.lone.itemsadder.api.CustomFurniture#remove(Entity, boolean) (static)</li>
 *   <li>dev.lone.itemsadder.api.Events.FurniturePlacedEvent / FurnitureInteractEvent / FurnitureBreakEvent
 *       (getNamespacedID(), getBukkitEntity(), getAction() pada interact; getPlayer() dari PlayerEvent)</li>
 * </ul>
 * Tidak ada item atau model yang dibuat/diubah di sini: item yang dipakai adalah item ItemsAdder yang sudah ada.
 */
public final class ItemsAdderBridge {

    private static final String PKG = "dev.lone.itemsadder.api.";

    /** Event furniture yang sudah dibungkus: pemain, id item, entity, dan (khusus interact) action. */
    public record FurnitureCall(PlayerEvent event, Player player, String itemId, Entity entity, Action action) {
    }

    private final JavaPlugin plugin;
    private final PluginSettings settings;

    private Method csGetInstance;
    private Method csGetItemStack;
    private Method csByItemStack;
    private Method csGetNamespacedId;
    private Method cfRemove;

    private Class<? extends Event> placedClass;
    private Class<? extends Event> interactClass;
    private Class<? extends Event> breakClass;

    private final Listener marker = new Listener() { };

    public ItemsAdderBridge(JavaPlugin plugin, PluginSettings settings) {
        this.plugin = plugin;
        this.settings = settings;
    }

    /** @return false jika API ItemsAdder yang diharapkan tidak ada (plugin tidak bisa berfungsi). */
    public boolean init() {
        try {
            Class<?> cs = Class.forName(PKG + "CustomStack");
            csGetInstance = cs.getMethod("getInstance", String.class);
            csGetItemStack = cs.getMethod("getItemStack");
            csByItemStack = cs.getMethod("byItemStack", ItemStack.class);
            csGetNamespacedId = cs.getMethod("getNamespacedID");
            Class<?> cf = Class.forName(PKG + "CustomFurniture");
            cfRemove = cf.getMethod("remove", Entity.class, boolean.class);
            placedClass = Class.forName(PKG + "Events.FurniturePlacedEvent").asSubclass(Event.class);
            interactClass = Class.forName(PKG + "Events.FurnitureInteractEvent").asSubclass(Event.class);
            breakClass = Class.forName(PKG + "Events.FurnitureBreakEvent").asSubclass(Event.class);
            // Pastikan method event ada.
            placedClass.getMethod("getNamespacedID");
            placedClass.getMethod("getBukkitEntity");
            interactClass.getMethod("getNamespacedID");
            interactClass.getMethod("getBukkitEntity");
            interactClass.getMethod("getAction");
            breakClass.getMethod("getNamespacedID");
            breakClass.getMethod("getBukkitEntity");
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE,
                    "API ItemsAdder tidak sesuai harapan (versi ItemsAdder terlalu lama/baru?).", e);
            return false;
        }
    }

    // ---------------------------------------------------------------- item

    /** Salinan item Aether Mirror asli dari ItemsAdder, atau null jika ID tidak ada di registry. */
    public ItemStack createMirrorItem(int amount) {
        try {
            Object stack = csGetInstance.invoke(null, settings.mirrorItemId());
            if (stack == null) {
                return null;
            }
            ItemStack item = ((ItemStack) csGetItemStack.invoke(stack)).clone();
            item.setAmount(Math.max(1, Math.min(64, amount)));
            return item;
        } catch (ReflectiveOperationException e) {
            plugin.getLogger().log(Level.WARNING, "Gagal membuat item ItemsAdder", e);
            return null;
        }
    }

    public boolean isMirrorItem(ItemStack item) {
        if (item == null) {
            return false;
        }
        try {
            Object stack = csByItemStack.invoke(null, item);
            return stack != null && settings.mirrorItemId().equals(csGetNamespacedId.invoke(stack));
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    public boolean isMirrorId(String namespacedId) {
        return namespacedId != null && namespacedId.equals(settings.mirrorItemId());
    }

    /** Menghapus furniture lewat API ItemsAdder. */
    public boolean removeFurniture(Entity entity, boolean dropItem) {
        try {
            cfRemove.invoke(null, entity, dropItem);
            return true;
        } catch (ReflectiveOperationException e) {
            plugin.getLogger().log(Level.WARNING, "Gagal menghapus furniture", e);
            return false;
        }
    }

    // -------------------------------------------------------------- events

    public enum Kind { PLACED, INTERACT, BREAK }

    /** Mendaftarkan handler untuk event furniture. Handler hanya dipanggil untuk item mirror kita. */
    public void listen(Kind kind, EventPriority priority, boolean ignoreCancelled, Consumer<FurnitureCall> handler) {
        Class<? extends Event> cls = switch (kind) {
            case PLACED -> placedClass;
            case INTERACT -> interactClass;
            case BREAK -> breakClass;
        };
        Bukkit.getPluginManager().registerEvent(cls, marker, priority, (listener, event) -> {
            if (!cls.isInstance(event)) {
                return;
            }
            try {
                String id = (String) cls.getMethod("getNamespacedID").invoke(event);
                if (!isMirrorId(id)) {
                    return;
                }
                Entity entity = (Entity) cls.getMethod("getBukkitEntity").invoke(event);
                if (entity == null) {
                    return;
                }
                PlayerEvent pe = (PlayerEvent) event;
                Action action = null;
                if (kind == Kind.INTERACT) {
                    action = (Action) cls.getMethod("getAction").invoke(event);
                }
                handler.accept(new FurnitureCall(pe, pe.getPlayer(), id, entity, action));
            } catch (ReflectiveOperationException | RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Error menangani event furniture " + kind, e);
            }
        }, plugin, ignoreCancelled);
    }
}
