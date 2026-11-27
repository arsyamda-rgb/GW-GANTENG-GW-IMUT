package com.veyrion.wardrobe.session;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.veyrion.wardrobe.config.PluginSettings;
import com.veyrion.wardrobe.skin.SkinTexture;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * "Refleksi" yang hanya terlihat oleh pemain yang membuka wardrobe: kepala 3D (item display PLAYER_HEAD)
 * di depan permukaan kaca, dicerminkan dan mengikuti arah pandang pemain.
 *
 * BATASAN JUJUR: ini BUKAN refleksi tubuh penuh dan BUKAN refleksi 3D sungguhan. Tubuh penuh
 * membutuhkan entity pemain palsu berbasis packet (NMS/ProtocolLib), yang tidak tersedia pada
 * Paper API + Maven tanpa dependency tambahan. Model Classic/Slim tidak terlihat pada kepala.
 * Posisi/rotasi/flip dapat dikalibrasi lewat config.yml (mirror.reflection.*).
 */
public final class ReflectionDisplay implements Reflection {

    private final JavaPlugin plugin;
    private final PluginSettings settings;
    private final Player viewer;
    private final Vector front;
    private ItemDisplay display;

    public ReflectionDisplay(JavaPlugin plugin, PluginSettings settings, Player viewer, Vector front) {
        this.plugin = plugin;
        this.settings = settings;
        this.viewer = viewer;
        this.front = front;
    }

    public static ItemStack headOf(Player owner, SkinTexture texture) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        PlayerProfile profile;
        if (texture == null) {
            profile = owner.getPlayerProfile();
        } else {
            profile = Bukkit.createProfile(UUID.randomUUID(), "Wardrobe");
            profile.setProperty(new ProfileProperty("textures", texture.value(), texture.signature()));
        }
        meta.setPlayerProfile(profile);
        item.setItemMeta(meta);
        return item;
    }

    public void spawn(Location mirrorBase, ItemStack head) {
        float s = (float) settings.reflectionScale();
        float sx = settings.reflectionFlip() ? -s : s;
        Location loc = mirrorBase.clone()
                .add(front.clone().multiply(settings.reflectionForward()))
                .add(0, settings.reflectionHeight(), 0);
        display = loc.getWorld().spawn(loc, ItemDisplay.class, d -> {
            d.setVisibleByDefault(false);
            d.setPersistent(false);
            d.setItemStack(head);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.HEAD);
            d.setBillboard(Display.Billboard.FIXED);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTeleportDuration(3);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(sx, s, s),
                    new AxisAngle4f()));
        });
        viewer.showEntity(plugin, display);
    }

    @Override
    public void setSkin(SkinTexture texture) {
        setHead(headOf(viewer, texture));
    }

    public void setHead(ItemStack head) {
        if (display != null && display.isValid()) {
            display.setItemStack(head);
        }
    }

    /** Memantulkan arah pandang pemain terhadap bidang cermin lalu menerapkannya ke kepala. */
    @Override
    public void update() {
        if (display == null || !display.isValid()) {
            return;
        }
        Location pl = viewer.getLocation();
        double rad = Math.toRadians(pl.getYaw());
        double dx = -Math.sin(rad);
        double dz = Math.cos(rad);
        double dot = dx * front.getX() + dz * front.getZ();
        double rx = dx - 2 * dot * front.getX();
        double rz = dz - 2 * dot * front.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-rx, rz)) + (float) settings.reflectionYawOffset();
        display.setRotation(yaw, pl.getPitch());
    }

    @Override
    public void remove() {
        if (display != null) {
            if (display.isValid()) {
                display.remove();
            }
            display = null;
        }
    }
}
