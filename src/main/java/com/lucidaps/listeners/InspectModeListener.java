package com.lucidaps.listeners;

import com.lucidaps.ProtectCore;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.InventoryHolder;

public class InspectModeListener implements Listener {
    /** Right-clicking an armor stand fires two events (interact-at + interact); show one result. */
    private static final long ENTITY_DEDUP_MS = 400L;

    private final ProtectCore plugin;
    private final Map<UUID, Long> lastEntityInspect = new ConcurrentHashMap<>();

    public InspectModeListener(ProtectCore protectCore) {
        this.plugin = protectCore;
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent playerInteractEvent) {
        if (playerInteractEvent.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Player player = playerInteractEvent.getPlayer();
        if (!this.plugin.isInspectModeEnabled(player)) {
            return;
        }
        Block block = playerInteractEvent.getClickedBlock();
        if (block == null) {
            return;
        }
        playerInteractEvent.setCancelled(true);
        if (playerInteractEvent.getAction() == Action.LEFT_CLICK_BLOCK) {
            player.performCommand("po inspect left x:" + block.getX() + " y:" + block.getY() + " z:" + block.getZ() + " page:1");
        } else if (playerInteractEvent.getAction() == Action.RIGHT_CLICK_BLOCK) {
            if (block.getState() instanceof InventoryHolder) {
                player.performCommand("po inspect right x:" + block.getX() + " y:" + block.getY() + " z:" + block.getZ() + " page:1");
            } else if (playerInteractEvent.getBlockFace() != null) {
                Block relative = block.getRelative(playerInteractEvent.getBlockFace());
                player.performCommand("po inspect left x:" + relative.getX() + " y:" + relative.getY() + " z:" + relative.getZ() + " page:1");
            } else {
                player.performCommand("po inspect left x:" + block.getX() + " y:" + block.getY() + " z:" + block.getZ() + " page:1");
            }
        }
    }

    /*
     * Entities (armor stands, item frames, paintings, minecarts...). These handlers run at LOWEST and
     * cancel the event, so region plugins such as WorldGuard (ignoreCancelled) never see it and never
     * answer "you can't harm that here", and the staff member does not change the entity.
     */

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        Player player = event.getPlayer();
        if (!this.plugin.isInspectModeEnabled(player) || !isInspectable(event.getRightClicked())) {
            return;
        }
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        inspectEntity(player, event.getRightClicked());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onArmorStandManipulate(PlayerArmorStandManipulateEvent event) {
        if (this.plugin.isInspectModeEnabled(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamageEntity(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) {
            return;
        }
        if (!this.plugin.isInspectModeEnabled(player) || !isInspectable(event.getEntity())) {
            return;
        }
        event.setCancelled(true);
        inspectEntity(player, event.getEntity());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onHangingBreak(HangingBreakByEntityEvent event) {
        if (!(event.getRemover() instanceof Player player)) {
            return;
        }
        if (!this.plugin.isInspectModeEnabled(player)) {
            return;
        }
        event.setCancelled(true);
        inspectEntity(player, event.getEntity());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        this.lastEntityInspect.remove(event.getPlayer().getUniqueId());
    }

    private static boolean isInspectable(Entity entity) {
        if (entity instanceof Player) {
            return false;
        }
        return entity instanceof ArmorStand
            || entity instanceof Hanging
            || entity instanceof Vehicle
            || !(entity instanceof LivingEntity);
    }

    private void inspectEntity(Player player, Entity entity) {
        long now = System.currentTimeMillis();
        Long last = this.lastEntityInspect.put(player.getUniqueId(), now);
        if (last != null && now - last < ENTITY_DEDUP_MS) {
            return;
        }
        // Same anchor PlayerActionListener logs with: item frames and paintings at the block they hang on,
        // everything else (armor stand items, place/break/death) at the entity's own block.
        Location loc = entity instanceof Hanging hanging
            ? hanging.getLocation().getBlock().getRelative(hanging.getAttachedFace()).getLocation()
            : entity.getLocation();
        player.performCommand("po inspect entity x:" + loc.getBlockX() + " y:" + loc.getBlockY() + " z:" + loc.getBlockZ()
            + " page:1 type:" + entity.getType().name().toLowerCase(java.util.Locale.ROOT));
    }
}
