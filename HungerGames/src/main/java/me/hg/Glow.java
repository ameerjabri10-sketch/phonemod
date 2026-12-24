package me.hg;

import org.bukkit.entity.Player;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.List;

/** Tells ONE viewer that a player is glowing, by sending an entity data packet (Paper 1.21.11). */
final class Glow {
    static void send(Player viewer, Player target, boolean glow) throws ReflectiveOperationException {
        int flags = (target.getFireTicks() > 0 ? 0x01 : 0) | (target.isSneaking() ? 0x02 : 0)
                | (target.isSprinting() ? 0x08 : 0) | (target.isSwimming() ? 0x10 : 0)
                | (target.isInvisible() ? 0x20 : 0) | (glow || target.isGlowing() ? 0x40 : 0)
                | (target.isGliding() ? 0x80 : 0);
        Class<?> serializer = Class.forName("net.minecraft.network.syncher.EntityDataSerializer");
        Object byteType = Class.forName("net.minecraft.network.syncher.EntityDataSerializers").getField("BYTE").get(null);
        Constructor<?> value = Class.forName("net.minecraft.network.syncher.SynchedEntityData$DataValue")
                .getConstructor(int.class, serializer, Object.class);
        Object packet = Class.forName("net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket")
                .getConstructor(int.class, List.class)
                .newInstance(target.getEntityId(), List.of(value.newInstance(0, byteType, (byte) flags)));
        Object handle = viewer.getClass().getMethod("getHandle").invoke(viewer);
        Object connection = handle.getClass().getField("connection").get(handle);
        Method send = connection.getClass().getMethod("send", Class.forName("net.minecraft.network.protocol.Packet"));
        send.invoke(connection, packet);
    }
}
