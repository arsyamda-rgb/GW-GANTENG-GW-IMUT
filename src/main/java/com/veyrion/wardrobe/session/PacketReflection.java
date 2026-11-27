package com.veyrion.wardrobe.session;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.ProtocolManager;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.wrappers.EnumWrappers;
import com.comphenix.protocol.wrappers.PlayerInfoData;
import com.comphenix.protocol.wrappers.WrappedAttribute;
import com.comphenix.protocol.wrappers.WrappedChatComponent;
import com.comphenix.protocol.wrappers.WrappedDataValue;
import com.comphenix.protocol.wrappers.WrappedDataWatcher;
import com.comphenix.protocol.wrappers.WrappedGameProfile;
import com.comphenix.protocol.wrappers.WrappedSignedProperty;
import com.veyrion.wardrobe.config.PluginSettings;
import com.veyrion.wardrobe.skin.SkinTexture;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

/**
 * Refleksi TUBUH PENUH: pemain palsu berbasis packet (ProtocolLib), hanya dikirim ke pemain yang membuka
 * wardrobe. Tidak ada entity server-side, jadi tidak terlihat pemain lain dan tidak bisa disakiti.
 *
 * Mode (mirror.reflection.type):
 *  - full-body-front : figur diperkecil (atribut scale) dan ditaruh tepat di depan kaca.
 *  - full-body-behind: figur ukuran asli di posisi pantulan geometris (di belakang bidang cermin);
 *                      hanya terlihat jika bagian kaca pada model Anda transparan.
 *
 * STATUS VERIFIKASI (jujur): struktur packet ditulis dari pengetahuan ProtocolLib 5.x untuk 1.21.1
 * (PLAYER_INFO + SPAWN_ENTITY(PLAYER) + ENTITY_METADATA(WrappedDataValue index 17) + ENTITY_HEAD_ROTATION +
 * ENTITY_LOOK + UPDATE_ATTRIBUTES + ENTITY_DESTROY + PLAYER_INFO_REMOVE). Contoh kode resmi tidak bisa dibaca
 * saat pengembangan dan belum dijalankan di server. Jika ada packet yang gagal, sesi otomatis memakai kepala 3D.
 * Batasan: figur tidak dibalik kiri-kanan (entity pemain tidak bisa di-mirror).
 */
public final class PacketReflection implements Reflection {

    private static final int SKIN_PARTS_INDEX = 17; // Player#DATA_PLAYER_MODE_CUSTOMISATION pada 1.21.x

    private final JavaPlugin plugin;
    private final PluginSettings settings;
    private final Player viewer;
    private final Vector front;
    private final Location base;
    private final ProtocolManager pm = ProtocolLibrary.getProtocolManager();

    private final int entityId = ThreadLocalRandom.current().nextInt(1_500_000_000, 2_000_000_000);
    private UUID fakeId = UUID.randomUUID();
    private boolean spawned;
    private boolean behind;
    private double x;
    private double y;
    private double z;
    private float bodyYaw;
    private float lastHeadYaw = Float.NaN;
    private float lastPitch = Float.NaN;

    public PacketReflection(JavaPlugin plugin, PluginSettings settings, Player viewer, Vector front, Location base) {
        this.plugin = plugin;
        this.settings = settings;
        this.viewer = viewer;
        this.front = front;
        this.base = base;
        computePosition();
        spawn(null);
    }

    private void computePosition() {
        behind = settings.reflectionType().equals("full-body-behind");
        if (behind) {
            // Pantulan geometris pemain yang berdiri stand-distance di depan bidang kaca (0.25 dari tengah blok).
            double along = 0.25 - (settings.standDistance() - 0.25);
            x = base.getX() + front.getX() * along;
            z = base.getZ() + front.getZ() * along;
            y = base.getY();
        } else {
            x = base.getX() + front.getX() * settings.reflectionForward();
            z = base.getZ() + front.getZ() * settings.reflectionForward();
            y = base.getY() + settings.reflectionFeetOffset();
        }
        bodyYaw = (float) Math.toDegrees(Math.atan2(-front.getX(), front.getZ())); // menghadap pemain
    }

    private static byte angle(float deg) {
        return (byte) Math.floor(deg * 256.0f / 360.0f);
    }

    private void send(PacketContainer p) {
        try {
            pm.sendServerPacket(viewer, p);
        } catch (Exception e) {
            throw new IllegalStateException("Gagal mengirim packet " + p.getType(), e);
        }
    }

    private WrappedGameProfile profileFor(SkinTexture t) {
        WrappedGameProfile profile = new WrappedGameProfile(fakeId, viewer.getName());
        if (t != null) {
            profile.getProperties().put("textures", new WrappedSignedProperty("textures", t.value(), t.signature()));
        } else {
            profile.getProperties().putAll(WrappedGameProfile.fromPlayer(viewer).getProperties());
        }
        return profile;
    }

    private void spawn(SkinTexture skin) {
        WrappedGameProfile profile = profileFor(skin);

        PacketContainer info = pm.createPacket(PacketType.Play.Server.PLAYER_INFO);
        info.getPlayerInfoActions().write(0, EnumSet.of(EnumWrappers.PlayerInfoAction.ADD_PLAYER));
        PlayerInfoData data = new PlayerInfoData(fakeId, 0, false, EnumWrappers.NativeGameMode.SURVIVAL, profile,
                WrappedChatComponent.fromText(viewer.getName()));
        info.getPlayerInfoDataLists().write(1, List.of(data));
        send(info);

        PacketContainer sp = pm.createPacket(PacketType.Play.Server.SPAWN_ENTITY);
        sp.getIntegers().write(0, entityId);
        sp.getUUIDs().write(0, fakeId);
        sp.getEntityTypeModifier().write(0, EntityType.PLAYER);
        sp.getDoubles().write(0, x).write(1, y).write(2, z);
        sp.getBytes().write(0, angle(0f)).write(1, angle(bodyYaw)).write(2, angle(bodyYaw));
        send(sp);

        // Lapisan skin (jaket, lengan, celana, topi) aktif semua.
        PacketContainer md = pm.createPacket(PacketType.Play.Server.ENTITY_METADATA);
        md.getIntegers().write(0, entityId);
        md.getDataValueCollectionModifier().write(0,
                List.of(new WrappedDataValue(SKIN_PARTS_INDEX, WrappedDataWatcher.Registry.get(Byte.class), (byte) 0x7F)));
        send(md);

        if (!behind) {
            try {
                PacketContainer at = pm.createPacket(PacketType.Play.Server.UPDATE_ATTRIBUTES);
                at.getIntegers().write(0, entityId);
                WrappedAttribute scale = WrappedAttribute.newBuilder().attributeKey(settings.reflectionScaleKey())
                        .baseValue(settings.reflectionBodyScale()).packet(at).build();
                at.getAttributeCollectionModifier().write(0, List.of(scale));
                send(at);
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Atribut scale refleksi gagal; figur tampil ukuran asli. "
                        + "Periksa mirror.reflection.scale-attribute-key.", e);
            }
        }
        spawned = true;
        lastHeadYaw = Float.NaN;
    }

    private void despawn() {
        if (!spawned) {
            return;
        }
        spawned = false;
        try {
            PacketContainer destroy = pm.createPacket(PacketType.Play.Server.ENTITY_DESTROY);
            destroy.getIntLists().write(0, List.of(entityId));
            send(destroy);
            PacketContainer rm = pm.createPacket(PacketType.Play.Server.PLAYER_INFO_REMOVE);
            rm.getUUIDLists().write(0, List.of(fakeId));
            send(rm);
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.FINE, "Gagal mengirim packet hapus refleksi", e);
        }
    }

    @Override
    public void setSkin(SkinTexture texture) {
        despawn();
        fakeId = UUID.randomUUID();
        spawn(texture);
    }

    /** Kepala mengikuti pantulan arah pandang pemain; badan tetap menghadap pemain. */
    @Override
    public void update() {
        if (!spawned || !viewer.isOnline()) {
            return;
        }
        Location pl = viewer.getLocation();
        double rad = Math.toRadians(pl.getYaw());
        double dx = -Math.sin(rad);
        double dz = Math.cos(rad);
        double dot = dx * front.getX() + dz * front.getZ();
        double rx = dx - 2 * dot * front.getX();
        double rz = dz - 2 * dot * front.getZ();
        float reflected = (float) Math.toDegrees(Math.atan2(-rx, rz));
        float delta = ((reflected - bodyYaw + 540f) % 360f) - 180f;
        delta = Math.max(-70f, Math.min(70f, delta));
        float headYaw = bodyYaw + delta;
        float pitch = pl.getPitch();
        if (Math.abs(headYaw - lastHeadYaw) < 1.4f && Math.abs(pitch - lastPitch) < 1.4f) {
            return; // tidak ada perubahan berarti; hemat packet
        }
        lastHeadYaw = headYaw;
        lastPitch = pitch;
        try {
            PacketContainer look = pm.createPacket(PacketType.Play.Server.ENTITY_LOOK);
            look.getIntegers().write(0, entityId);
            look.getBytes().write(0, angle(bodyYaw)).write(1, angle(pitch));
            look.getBooleans().write(0, true);
            send(look);
            PacketContainer head = pm.createPacket(PacketType.Play.Server.ENTITY_HEAD_ROTATION);
            head.getIntegers().write(0, entityId);
            head.getBytes().write(0, angle(headYaw));
            send(head);
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.FINE, "Gagal memperbarui rotasi refleksi", e);
        }
    }

    @Override
    public void remove() {
        despawn();
    }
}
