package com.mechgaming.lootr4rlcraft.cart;

import com.mechgaming.lootr4rlcraft.Settings;
import com.mechgaming.lootr4rlcraft.container.IntentionalDestruction;
import com.mechgaming.lootr4rlcraft.loot.ChestLootData;
import com.mechgaming.lootr4rlcraft.loot.RetiredLoot;
import java.util.function.BiPredicate;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityMinecartChest;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.ExplosionEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

public final class CartEvents {
    static final String MARKER = "lootr4rlcraft:cart";
    private final BiPredicate<WorldServer, Entity> generated;

    public CartEvents(BiPredicate<WorldServer, Entity> generated) { this.generated = generated; }

    private static boolean managed(Entity entity) {
        return entity instanceof EntityMinecartChest && entity.getEntityData().getBoolean(MARKER);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void join(EntityJoinWorldEvent event) {
        if (!(event.getWorld() instanceof WorldServer) || event.getEntity().getClass() != EntityMinecartChest.class) return;
        WorldServer world = (WorldServer) event.getWorld();
        EntityMinecartChest cart = (EntityMinecartChest) event.getEntity();
        if (RetiredLoot.get(world).contains(cart.getUniqueID())) {
            event.setCanceled(true);
            return;
        }
        CartRecords records = CartRecords.get(world);
        boolean marked = managed(cart);
        if (marked || records.contains(cart.getUniqueID())) {
            records.restore(cart, marked);
            protect(cart);
        } else if (!managed(cart) && Settings.registerNewChests && Settings.blockAllowed("minecraft:chest_minecart", "cart")
                && generated.test(world, cart) && (cart.getLootTable() != null || Settings.generatedFixedChests && !cart.isEmpty())) {
            convert(world, cart, cart.getLootTable() == null);
        }
    }

    private static void protect(EntityMinecartChest cart) {
        cart.getEntityData().setBoolean(MARKER, true);
        cart.setEntityInvulnerable(true);
    }

    public static String convert(WorldServer world, EntityMinecartChest cart, boolean fixed) {
        if (cart.getClass() != EntityMinecartChest.class || managed(cart) || cart.isDead || cart.world != world
                || !Settings.blockAllowed("minecraft:chest_minecart", "cart")) {
            throw new IllegalArgumentException("Minecart is already enrolled, unavailable, or excluded.");
        }
        if (fixed != (cart.getLootTable() == null)) throw new IllegalArgumentException("Use convert for retained tables and convert-fixed for physical slots.");
        CartRecords.get(world).enroll(cart);
        protect(cart);
        Settings.debug("Registered chest minecart {} in dimension {}", cart.getUniqueID(), cart.dimension);
        for (net.minecraft.entity.player.EntityPlayer watcher : world.getEntityTracker().getTrackingPlayers(cart)) {
            if (watcher instanceof EntityPlayerMP) sync((EntityPlayerMP) watcher, cart);
        }
        return "Registered minecart " + cart.getUniqueID() + " with 27 private slots.";
    }

    public static String inspect(WorldServer world, EntityMinecartChest cart) {
        return "Minecart " + cart.getUniqueID() + ": " + (managed(cart)
                ? (CartRecords.get(world).contains(cart.getUniqueID()) ? "managed, 27 private slots." : "missing saved record; access suspended.")
                : (cart.getLootTable() != null ? "native table " + cart.getLootTable() : "physical inventory"));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void carry(PlayerInteractEvent.EntityInteract event) {
        if (!event.getWorld().isRemote && managed(event.getTarget()) && event.getEntityPlayer().getEntityData().getBoolean("carryOnKeyPressed")
                && event.getEntityPlayer().getHeldItemMainhand().isEmpty() && event.getEntityPlayer().getHeldItemOffhand().isEmpty()) {
            event.setCanceled(true);
            event.setCancellationResult(EnumActionResult.FAIL);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void open(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntityPlayer() instanceof EntityPlayerMP) || !managed(event.getTarget())) return;
        EntityPlayerMP player = (EntityPlayerMP) event.getEntityPlayer();
        EntityMinecartChest cart = (EntityMinecartChest) event.getTarget();
        event.setCanceled(true);
        event.setCancellationResult(EnumActionResult.FAIL);
        CartRecords records = CartRecords.get(player.getServerWorld());
        if (!Settings.privateLootEnabled || player.isSpectator() || player instanceof FakePlayer || event.getHand() != EnumHand.MAIN_HAND
                || !cart.isUsableByPlayer(player) || !records.contains(cart.getUniqueID())) return;
        IInventory menu = records.open(cart, player);
        if (menu == null) return;
        player.displayGUIChest(menu);
        sync(player, cart);
        event.setCancellationResult(EnumActionResult.SUCCESS);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void protectAttack(AttackEntityEvent event) {
        if (!event.getEntityPlayer().world.isRemote && managed(event.getTarget())
                && !IntentionalDestruction.allowed(event.getEntityPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void attack(AttackEntityEvent event) {
        if (event.isCanceled() || event.getEntityPlayer().world.isRemote || !managed(event.getTarget())) return;
        if (!IntentionalDestruction.allowed(event.getEntityPlayer())) {
            event.setCanceled(true);
            return;
        }
        event.setCanceled(true);
        EntityPlayerMP player = (EntityPlayerMP) event.getEntityPlayer();
        EntityMinecartChest cart = (EntityMinecartChest) event.getTarget();
        WorldServer world = player.getServerWorld();
        if (cart.world != world || cart.isDead || !cart.isUsableByPlayer(player)) return;
        CartRecords records = CartRecords.get(world);
        if (!records.contains(cart.getUniqueID())) return;
        cart.setLootTable(null, 0L);
        // Let only this synchronous melee hit through the native invulnerability check.
        cart.setEntityInvulnerable(false);
        try {
            cart.attackEntityFrom(DamageSource.causePlayerDamage(player), 1.0F);
        } finally {
            cart.setEntityInvulnerable(true);
            if (cart.isDead) records.destroy(world, cart);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void explosion(ExplosionEvent.Detonate event) {
        if (!event.getWorld().isRemote) event.getAffectedEntities().removeIf(CartEvents::managed);
    }

    private static void sync(EntityPlayerMP player, EntityMinecartChest cart) {
        ChestLootData loot = CartRecords.get((WorldServer) cart.world).find(cart);
        CartViews.send(player, cart, loot != null, loot != null && loot.hasOpened(player));
    }

    @SubscribeEvent
    public void start(PlayerEvent.StartTracking event) {
        if (event.getEntityPlayer() instanceof EntityPlayerMP && managed(event.getTarget()))
            sync((EntityPlayerMP) event.getEntityPlayer(), (EntityMinecartChest) event.getTarget());
    }

    @SubscribeEvent
    public void stop(PlayerEvent.StopTracking event) {
        if (event.getEntityPlayer() instanceof EntityPlayerMP && managed(event.getTarget()))
            CartViews.send((EntityPlayerMP) event.getEntityPlayer(), (EntityMinecartChest) event.getTarget(), false, false);
    }
}
