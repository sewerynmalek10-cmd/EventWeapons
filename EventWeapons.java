package pl.eventweapons;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class EventWeapons extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {

    // ===== USTAWIENIA - zmien wedlug uznania =====
    private static final long SWORD_COOLDOWN_MS = 2 * 60 * 1000L; // 2 minuty
    private static final int SWORD_BLIND_TICKS = 100;             // 5 sekund oslepienia

    private static final float ARROW_EXPLOSION_POWER = 2.5f;      // sila wybuchu (TNT = 4)
    private static final boolean ARROW_BREAKS_BLOCKS = false;     // czy wybuch niszczy bloki

    private static final long MACE_COOLDOWN_MS = 8 * 1000L;       // 8 sekund
    private static final double MACE_RADIUS = 6.0;                // zasieg fali (bloki)
    private static final double MACE_DAMAGE = 12.0;               // 12 = 6 serc
    private static final int MACE_FIRE_TICKS = 80;                // 4 sekundy podpalenia
    // =============================================

    private NamespacedKey weaponKey;
    private NamespacedKey arrowKey;

    private final Map<UUID, Long> swordCooldown = new HashMap<>();
    private final Map<UUID, Long> maceCooldown = new HashMap<>();

    @Override
    public void onEnable() {
        weaponKey = new NamespacedKey(this, "weapon");
        arrowKey = new NamespacedKey(this, "explosive_arrow");
        getServer().getPluginManager().registerEvents(this, this);
        getCommand("bron").setExecutor(this);
        getCommand("bron").setTabCompleter(this);
        getLogger().info("EventWeapons wlaczony!");
    }

    // ---------- Tworzenie przedmiotow ----------

    private ItemStack createWeapon(String type) {
        ItemStack item;
        Component name;
        List<Component> lore = new ArrayList<>();

        switch (type) {
            case "miecz" -> {
                item = new ItemStack(Material.NETHERITE_SWORD);
                name = Component.text("Miecz Ciemności", NamedTextColor.DARK_PURPLE, TextDecoration.BOLD);
                lore.add(Component.text("Oślepia wroga po trafieniu", NamedTextColor.GRAY));
                lore.add(Component.text("Cooldown: 2 minuty", NamedTextColor.GRAY));
            }
            case "kusza" -> {
                item = new ItemStack(Material.CROSSBOW);
                name = Component.text("Kusza Zagłady", NamedTextColor.RED, TextDecoration.BOLD);
                lore.add(Component.text("Strzały wybuchają po trafieniu", NamedTextColor.GRAY));
            }
            case "maczuga" -> {
                item = new ItemStack(Material.MACE);
                name = Component.text("Buława Płomieni", NamedTextColor.GOLD, TextDecoration.BOLD);
                lore.add(Component.text("Uderzenie wywołuje falę ognia", NamedTextColor.GRAY));
                lore.add(Component.text("Cooldown: 8 sekund", NamedTextColor.GRAY));
            }
            default -> {
                return null;
            }
        }

        ItemMeta meta = item.getItemMeta();
        meta.displayName(name.decoration(TextDecoration.ITALIC, false));
        List<Component> fixedLore = new ArrayList<>();
        for (Component c : lore) fixedLore.add(c.decoration(TextDecoration.ITALIC, false));
        meta.lore(fixedLore);
        meta.setUnbreakable(true);
        meta.setItemModel(new NamespacedKey("eventweapons", type)); // tekstura z texture packa
        meta.getPersistentDataContainer().set(weaponKey, PersistentDataType.STRING, type);
        item.setItemMeta(meta);
        return item;
    }

    private String getWeaponType(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(weaponKey, PersistentDataType.STRING);
    }

    // ---------- Komenda ----------

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length < 1) {
            sender.sendMessage(Component.text("Użycie: /bron <miecz|kusza|maczuga> [gracz]", NamedTextColor.YELLOW));
            return true;
        }

        Player target;
        if (args.length >= 2) {
            target = getServer().getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage(Component.text("Nie znaleziono gracza " + args[1], NamedTextColor.RED));
                return true;
            }
        } else if (sender instanceof Player p) {
            target = p;
        } else {
            sender.sendMessage(Component.text("Podaj nazwę gracza.", NamedTextColor.RED));
            return true;
        }

        ItemStack weapon = createWeapon(args[0].toLowerCase());
        if (weapon == null) {
            sender.sendMessage(Component.text("Nieznana broń. Dostępne: miecz, kusza, maczuga", NamedTextColor.RED));
            return true;
        }

        target.getInventory().addItem(weapon).values()
                .forEach(left -> target.getWorld().dropItemNaturally(target.getLocation(), left));
        sender.sendMessage(Component.text("Dano broń graczowi " + target.getName(), NamedTextColor.GREEN));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length == 1) return List.of("miecz", "kusza", "maczuga");
        return null;
    }

    // ---------- Miecz oslepiajacy + Maczuga ----------

    @EventHandler
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker)) return;
        String type = getWeaponType(attacker.getInventory().getItemInMainHand());
        if (type == null) return;

        if (type.equals("miecz") && event.getEntity() instanceof LivingEntity victim) {
            long now = System.currentTimeMillis();
            long readyAt = swordCooldown.getOrDefault(attacker.getUniqueId(), 0L);
            if (now < readyAt) {
                long left = (readyAt - now) / 1000;
                attacker.sendActionBar(Component.text("Miecz gotowy za " + left + "s", NamedTextColor.RED));
                return;
            }
            swordCooldown.put(attacker.getUniqueId(), now + SWORD_COOLDOWN_MS);
            victim.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, SWORD_BLIND_TICKS, 0));
            victim.getWorld().playSound(victim.getLocation(), Sound.ENTITY_WITHER_AMBIENT, 1f, 1.5f);
            victim.getWorld().spawnParticle(Particle.SMOKE, victim.getEyeLocation(), 30, 0.3, 0.3, 0.3, 0.02);
            attacker.sendActionBar(Component.text("Oślepiono wroga!", NamedTextColor.DARK_PURPLE));
        }

        if (type.equals("maczuga")) {
            long now = System.currentTimeMillis();
            long readyAt = maceCooldown.getOrDefault(attacker.getUniqueId(), 0L);
            if (now < readyAt) {
                long left = (readyAt - now) / 1000;
                attacker.sendActionBar(Component.text("Fala ognia gotowa za " + left + "s", NamedTextColor.RED));
                return;
            }
            // cooldown ustawiany PRZED zadaniem obrazen, zeby uniknac petli zdarzen
            maceCooldown.put(attacker.getUniqueId(), now + MACE_COOLDOWN_MS);
            fireWave(attacker, event.getEntity().getLocation());
        }
    }

    private void fireWave(Player attacker, Location center) {
        World world = center.getWorld();
        world.playSound(center, Sound.ITEM_FIRECHARGE_USE, 1.5f, 0.6f);
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1f, 1.2f);

        // Obrazenia dla graczy w zasiegu
        for (Entity e : world.getNearbyEntities(center, MACE_RADIUS, MACE_RADIUS, MACE_RADIUS)) {
            if (e instanceof Player p && !p.equals(attacker)) {
                if (p.getLocation().distance(center) <= MACE_RADIUS) {
                    p.setFireTicks(MACE_FIRE_TICKS);
                    p.damage(MACE_DAMAGE, attacker);
                }
            }
        }

        // Rozszerzajacy sie pierscien plomieni (wizualnie)
        new BukkitRunnable() {
            double radius = 0.5;

            @Override
            public void run() {
                if (radius > MACE_RADIUS) {
                    cancel();
                    return;
                }
                int points = (int) (radius * 14);
                for (int i = 0; i < points; i++) {
                    double angle = 2 * Math.PI * i / points;
                    Location l = center.clone().add(Math.cos(angle) * radius, 0.2, Math.sin(angle) * radius);
                    world.spawnParticle(Particle.FLAME, l, 1, 0, 0.05, 0, 0.01);
                }
                radius += 0.8;
            }
        }.runTaskTimer(this, 0L, 1L);
    }

    // ---------- Kusza z wybuchowymi strzalami ----------

    @EventHandler
    public void onShoot(EntityShootBowEvent event) {
        if (!"kusza".equals(getWeaponType(event.getBow()))) return;
        if (event.getProjectile() instanceof AbstractArrow arrow) {
            arrow.getPersistentDataContainer().set(arrowKey, PersistentDataType.BYTE, (byte) 1);
        }
    }

    @EventHandler
    public void onArrowHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof AbstractArrow arrow)) return;
        if (!arrow.getPersistentDataContainer().has(arrowKey, PersistentDataType.BYTE)) return;

        ProjectileSource shooter = arrow.getShooter();
        Entity source = shooter instanceof Entity ent ? ent : null;
        Location loc = arrow.getLocation();
        arrow.remove();
        loc.getWorld().createExplosion(loc, ARROW_EXPLOSION_POWER, false, ARROW_BREAKS_BLOCKS, source);
    }
}
