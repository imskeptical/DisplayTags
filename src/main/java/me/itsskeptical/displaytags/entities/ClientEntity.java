package me.itsskeptical.displaytags.entities;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.type.EntityType;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.*;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import io.github.retrooper.packetevents.util.SpigotReflectionUtil;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class ClientEntity {
    private final int entityId;
    private final UUID uuid;

    private final EntityType type;
    private Location location;

    public ClientEntity(org.bukkit.entity.EntityType type, Location location) {
        this.entityId = SpigotReflectionUtil.generateEntityId();
        this.uuid = UUID.randomUUID();
        this.type = SpigotConversionUtil.fromBukkitEntityType(type);
        this.location = location;
    }

    public Location getLocation() {
        return location;
    }

    public void setLocation(Location location) {
        this.location = location;
    }

    public List<EntityData<?>> getEntityData() {
        return new ArrayList<>();
    }

    public void spawn(Player viewer) {
        WrapperPlayServerSpawnEntity packet = new WrapperPlayServerSpawnEntity(
                this.entityId,
                this.uuid,
                this.type,
                SpigotConversionUtil.fromBukkitLocation(this.location),
                this.location.getYaw(),
                0,
                null
        );
        this.sendPacket(packet, viewer);
    }

    public void update(Player viewer) {
        WrapperPlayServerEntityMetadata packet = new WrapperPlayServerEntityMetadata(
                this.entityId,
                this.getEntityData()
        );
        this.sendPacket(packet, viewer);
    }

    public void despawn(Player viewer) {
        WrapperPlayServerDestroyEntities packet = new WrapperPlayServerDestroyEntities(
                this.entityId
        );
        this.sendPacket(packet, viewer);
    }

    public void mount(Entity entity, Player viewer) {
        // SetPassengers replaces the whole passenger list on the client. Preserve the
        // target's real passengers (GSit seats, other plugins' passengers, ...) and
        // append our client-side TextDisplay instead of overwriting the list.
        List<Entity> passengers = entity.getPassengers();
        int[] passengerIds = new int[passengers.size() + 1];
        int index = 0;
        for (Entity passenger : passengers) {
            passengerIds[index++] = passenger.getEntityId();
        }
        passengerIds[index] = this.entityId;

        WrapperPlayServerSetPassengers packet = new WrapperPlayServerSetPassengers(
                entity.getEntityId(),
                passengerIds
        );
        this.sendPacket(packet, viewer);
    }

    public void teleportFor(Player viewer) {
        WrapperPlayServerEntityTeleport packet = new WrapperPlayServerEntityTeleport(
                this.entityId,
                SpigotConversionUtil.fromBukkitLocation(this.location),
                true
        );
        this.sendPacket(packet, viewer);
    }

    private void sendPacket(PacketWrapper<?> packet, Player player) {
        PacketEvents.getAPI().getPlayerManager().sendPacket(player, packet);
    }
}
