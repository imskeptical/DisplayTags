package me.itsskeptical.displaytags.listeners;

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListener;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import me.itsskeptical.displaytags.DisplayTags;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.AbstractHorse;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTameEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Vanilla tamed animals (TamableAnimal: wolf, cat, parrot) inherit their owner's
 * scoreboard team, including its name tag visibility. DisplayTags hides a player's
 * vanilla name tag with a team whose visibility is NEVER, so without this fix the
 * owner's pets lose their vanilla name tags as well.
 *
 * This listener removes the owner UUID from the pet metadata sent to clients, so
 * TamableAnimal#getTeam() falls back to the pet's own team (normally none) and the
 * pet keeps its vanilla name tag. The server still knows the owner; only the
 * client-side packet is changed.
 */
public class PetNametagListener implements PacketListener, Listener {
    private static final double RESEND_RANGE_SQUARED = 64.0 * 64.0;

    private final DisplayTags plugin;
    private final Set<Integer> ownerTeamPets = ConcurrentHashMap.newKeySet();
    private PacketListenerCommon packetListener;

    public PetNametagListener(DisplayTags plugin) {
        this.plugin = plugin;
    }

    public void register() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                track(entity);
            }
        }

        packetListener = PacketEvents.getAPI().getEventManager()
                .registerListener(this, PacketListenerPriority.NORMAL);
    }

    public void unregister() {
        if (packetListener != null) {
            PacketEvents.getAPI().getEventManager().unregisterListener(packetListener);
            packetListener = null;
        }
        ownerTeamPets.clear();
    }

    /**
     * Re-sends pet metadata with the owner UUID removed. This is needed for pets
     * that were already tracked by clients before this plugin (re)loaded.
     */
    public void refresh() {
        if (!isEnabled()) return;

        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (!ownerTeamPets.contains(entity.getEntityId())) continue;

                List<EntityData<?>> metadata = stripOwner(
                        SpigotConversionUtil.getEntityMetadata(entity)
                );

                for (Player viewer : world.getPlayers()) {
                    if (viewer.getLocation().distanceSquared(entity.getLocation()) <= RESEND_RANGE_SQUARED) {
                        WrapperPlayServerEntityMetadata packet = new WrapperPlayServerEntityMetadata(
                                entity.getEntityId(),
                                metadata
                        );
                        PacketEvents.getAPI().getPlayerManager().sendPacket(viewer, packet);
                    }
                }
            }
        }
    }

    @EventHandler
    public void onEntityAdd(EntityAddToWorldEvent event) {
        track(event.getEntity());
    }

    @EventHandler
    public void onEntityRemove(EntityRemoveFromWorldEvent event) {
        ownerTeamPets.remove(event.getEntity().getEntityId());
    }

    @EventHandler
    public void onEntityDeath(EntityDeathEvent event) {
        ownerTeamPets.remove(event.getEntity().getEntityId());
    }

    @EventHandler
    public void onEntityTame(EntityTameEvent event) {
        track(event.getEntity());
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (!isEnabled()) return;
        if (event.getPacketType() != PacketType.Play.Server.ENTITY_METADATA) return;

        WrapperPlayServerEntityMetadata packet = new WrapperPlayServerEntityMetadata(event);
        if (!ownerTeamPets.contains(packet.getEntityId())) return;

        List<EntityData<?>> original = packet.getEntityMetadata();
        List<EntityData<?>> filtered = stripOwner(original);
        if (filtered.size() == original.size()) return;

        packet.setEntityMetadata(filtered);
        event.markForReEncode(true);
    }

    private void track(Entity entity) {
        if (isOwnerTeamPet(entity)) {
            ownerTeamPets.add(entity.getEntityId());
        }
    }

    private boolean isOwnerTeamPet(Entity entity) {
        if (!(entity instanceof Tameable tameable) || !tameable.isTamed()) return false;
        // AbstractHorse also implements Tameable, but it does not override getTeam().
        return !(entity instanceof AbstractHorse);
    }

    private List<EntityData<?>> stripOwner(List<EntityData<?>> metadata) {
        List<EntityData<?>> filtered = new ArrayList<>(metadata.size());
        for (EntityData<?> data : metadata) {
            if (data.getType() == EntityDataTypes.OPTIONAL_UUID) continue;
            filtered.add(data);
        }
        return filtered;
    }

    private boolean isEnabled() {
        return plugin.config().getNametagConfig().isFixPetNametags();
    }
}
