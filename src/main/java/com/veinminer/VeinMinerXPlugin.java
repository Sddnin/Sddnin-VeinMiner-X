package com.veinminer;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;

public final class VeinMinerXPlugin extends JavaPlugin implements Listener {

    private enum ToolType {
        PICKAXE, AXE, SHOVEL, HOE, SHEARS, ANY;

        boolean matches(Material tool) {
            return switch (this) {
                case PICKAXE -> Tag.ITEMS_PICKAXES.isTagged(tool);
                case AXE -> Tag.ITEMS_AXES.isTagged(tool);
                case SHOVEL -> Tag.ITEMS_SHOVELS.isTagged(tool);
                case HOE -> Tag.ITEMS_HOES.isTagged(tool);
                case SHEARS -> tool == Material.SHEARS;
                case ANY -> true;
            };
        }
    }

    private record Group(String name, Set<Material> blocks, ToolType tool,
                         boolean exact, boolean preferredTool, int maxBlocks,
                         boolean matureOnly, boolean replant, boolean consumeSeed,
                         boolean keepBase) {}

    private record Replant(Block block, Material type) {}

    private enum GatherMode { OFF, ORIGIN, PLAYER, INVENTORY }

    private final Set<UUID> busy = new HashSet<>();
    private final List<Group> groups = new ArrayList<>();

    private NamespacedKey disabledKey;

    private boolean requireSneak;
    private boolean stopBeforeBreak;
    private boolean freeDurability;
    private GatherMode gatherMode = GatherMode.ORIGIN;
    private int defaultMaxBlocks;
    private int maxDistance;
    private Set<String> disabledWorlds = new HashSet<>();

    private boolean plantEnabled;
    private boolean plantRequireSneak;
    private int plantMaxBlocks;
    private int plantMaxDistance;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        disabledKey = new NamespacedKey(this, "disabled");
        loadSettings();
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("VeinMiner X " + getPluginMeta().getVersion()
                + " đang chạy trên Minecraft " + getServer().getMinecraftVersion());
    }

    private void loadSettings() {
        reloadConfig();
        requireSneak = getConfig().getBoolean("require-sneak", true);
        stopBeforeBreak = getConfig().getBoolean("stop-before-tool-breaks", true);
        freeDurability = getConfig().getBoolean("free-durability", true);
        gatherMode = switch (getConfig().getString("gather-drops", "origin").toLowerCase(Locale.ROOT)) {
            case "off", "false" -> GatherMode.OFF; // YAML đọc "off" thành false
            case "player" -> GatherMode.PLAYER;
            case "inventory" -> GatherMode.INVENTORY;
            default -> GatherMode.ORIGIN;
        };
        defaultMaxBlocks = Math.max(1, getConfig().getInt("max-blocks", 64));
        maxDistance = Math.max(1, getConfig().getInt("max-distance", 16));
        disabledWorlds = new HashSet<>(getConfig().getStringList("disabled-worlds"));

        plantEnabled = getConfig().getBoolean("planting.enabled", true);
        plantRequireSneak = getConfig().getBoolean("planting.require-sneak", true);
        plantMaxBlocks = Math.max(1, getConfig().getInt("planting.max-blocks", 128));
        plantMaxDistance = Math.max(1, getConfig().getInt("planting.max-distance", 16));

        groups.clear();
        ConfigurationSection section = getConfig().getConfigurationSection("groups");
        if (section == null) return;

        for (String key : section.getKeys(false)) {
            ConfigurationSection g = section.getConfigurationSection(key);
            if (g == null || !g.getBoolean("enabled", true)) continue;

            ToolType tool;
            try {
                tool = ToolType.valueOf(g.getString("tool", "any").toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                getLogger().warning("Nhóm '" + key + "': tool không hợp lệ, bỏ qua nhóm.");
                continue;
            }

            Set<Material> blocks = EnumSet.noneOf(Material.class);
            for (String entry : g.getStringList("blocks")) {
                resolveBlocks(key, entry, blocks);
            }
            if (blocks.isEmpty()) {
                getLogger().warning("Nhóm '" + key + "' không có block hợp lệ, bỏ qua.");
                continue;
            }

            groups.add(new Group(
                    key,
                    blocks,
                    tool,
                    g.getBoolean("exact", false),
                    g.getBoolean("require-preferred-tool", true),
                    Math.max(1, g.getInt("max-blocks", defaultMaxBlocks)),
                    g.getBoolean("mature-only", false),
                    g.getBoolean("replant", false),
                    g.getBoolean("replant-consume-seed", true),
                    g.getBoolean("keep-base", false)));
        }
        getLogger().info("Đã nạp " + groups.size() + " nhóm block.");
    }

    private void resolveBlocks(String group, String entry, Set<Material> out) {
        if (entry.startsWith("#")) {
            String name = entry.substring(1).toLowerCase(Locale.ROOT);
            Tag<Material> tag = Bukkit.getTag(Tag.REGISTRY_BLOCKS, NamespacedKey.minecraft(name), Material.class);
            if (tag == null) {
                getLogger().warning("Nhóm '" + group + "': không có tag '" + entry + "'.");
                return;
            }
            out.addAll(tag.getValues());
        } else {
            Material m = Material.matchMaterial(entry);
            if (m == null || !m.isBlock()) {
                getLogger().warning("Nhóm '" + group + "': không có block '" + entry + "'.");
                return;
            }
            out.add(m);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "toggle";

        if (sub.equals("reload")) {
            if (!sender.hasPermission("veinminer.reload")) {
                sender.sendMessage("§cBạn không có quyền.");
                return true;
            }
            loadSettings();
            sender.sendMessage("§aĐã reload config VeinMiner X (" + groups.size() + " nhóm).");
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("Lệnh này chỉ dùng trong game.");
            return true;
        }

        var pdc = player.getPersistentDataContainer();
        if (pdc.has(disabledKey, PersistentDataType.BYTE)) {
            pdc.remove(disabledKey);
            player.sendMessage("§aVein miner: §lBẬT");
        } else {
            pdc.set(disabledKey, PersistentDataType.BYTE, (byte) 1);
            player.sendMessage("§cVein miner: §lTẮT");
        }
        return true;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();

        if (busy.contains(id)) return; // block do chính plugin phá
        if (player.getGameMode() != GameMode.SURVIVAL) return;
        if (!player.hasPermission("veinminer.use")) return;
        if (requireSneak && !player.isSneaking()) return;
        if (disabledWorlds.contains(player.getWorld().getName())) return;
        if (player.getPersistentDataContainer().has(disabledKey, PersistentDataType.BYTE)) return;

        Block origin = event.getBlock();
        Material originType = origin.getType();
        ItemStack tool = player.getInventory().getItemInMainHand();

        Group group = null;
        for (Group g : groups) {
            if (!g.blocks().contains(originType)) continue;
            if (!g.tool().matches(tool.getType())) continue;
            if (g.preferredTool() && !origin.isPreferredTool(tool)) continue;
            if (g.matureOnly() && !isMature(origin)) continue;
            group = g;
            break;
        }
        if (group == null) return;

        Set<Material> match = group.exact() ? Set.of(originType) : group.blocks();
        List<Block> targets = findVein(origin, match, group.maxBlocks(),
                group.matureOnly(), group.keepBase());
        if (targets.isEmpty()) return;

        // Phá từ trên xuống để cây cao (mía, xương rồng, tre) không rụng dây chuyền.
        targets.sort((a, b) -> Integer.compare(b.getY(), a.getY()));

        List<Replant> replants = new ArrayList<>();
        if (group.replant()) replants.add(new Replant(origin, originType));
        List<Block> brokenBlocks = new ArrayList<>();
        brokenBlocks.add(origin);

        busy.add(id);
        try {
            for (Block block : targets) {
                Material type = block.getType();
                if (!match.contains(type)) continue;
                if (group.matureOnly() && !isMature(block)) continue;
                if (group.keepBase() && isBase(block)) continue;

                ItemStack current = player.getInventory().getItemInMainHand();
                if (!toolUsable(current, group.tool())) break;
                if (group.preferredTool() && !block.isPreferredTool(current)) break;

                boolean broken = freeDurability
                        ? breakWithoutDamage(player, block, current)
                        : player.breakBlock(block);
                if (broken) {
                    brokenBlocks.add(block);
                    if (group.replant()) replants.add(new Replant(block, type));
                }
            }
        } finally {
            busy.remove(id);
        }

        boolean consumeSeed = group.consumeSeed();
        GatherMode gather = gatherMode;
        boolean doGather = gather != GatherMode.OFF && brokenBlocks.size() > 1;
        if (!replants.isEmpty() || doGather) {
            Location gatherPoint = origin.getLocation().add(0.5, 0.3, 0.5);
            // Chạy ở tick sau, khi block gốc cũng đã bị phá xong và đồ đã rơi ra.
            getServer().getScheduler().runTask(this, () -> {
                // 1) Trồng lại trước (lấy hạt từ đồ rơi ngay tại chỗ từng ô)
                for (Replant r : replants) {
                    Block b = r.block();
                    if (!b.getType().isAir()) continue;
                    if (!canGrowOn(r.type(), b.getRelative(BlockFace.DOWN).getType())) continue;
                    if (consumeSeed && !takeSeed(player, b, r.type())) continue;
                    b.setType(r.type()); // tuổi mặc định = 0 (mới trồng)
                }
                // 2) Rồi mới gom đồ còn lại về một chỗ
                if (doGather) gatherDrops(player, brokenBlocks, gatherPoint, gather);
            });
        }
    }

    private static boolean isBase(Block block) {
        return block.getRelative(BlockFace.DOWN).getType() != block.getType();
    }

    private static boolean canGrowOn(Material crop, Material below) {
        return switch (crop) {
            case NETHER_WART -> below == Material.SOUL_SAND;
            case SWEET_BERRY_BUSH -> Tag.DIRT.isTagged(below);
            default -> below == Material.FARMLAND;
        };
    }

    /** Gom đồ rơi (chỉ đồ mới rơi, không phải đồ người chơi ném) về một chỗ. */
    private void gatherDrops(Player player, List<Block> blocks, Location origin, GatherMode requested) {
        GatherMode mode = (requested != GatherMode.ORIGIN && !player.isOnline())
                ? GatherMode.ORIGIN : requested;

        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (Block b : blocks) {
            minX = Math.min(minX, b.getX());
            minY = Math.min(minY, b.getY());
            minZ = Math.min(minZ, b.getZ());
            maxX = Math.max(maxX, b.getX());
            maxY = Math.max(maxY, b.getY());
            maxZ = Math.max(maxZ, b.getZ());
        }
        BoundingBox box = new BoundingBox(minX - 1.5, minY - 1.5, minZ - 1.5,
                maxX + 2.5, maxY + 2.5, maxZ + 2.5);

        for (Entity entity : origin.getWorld().getNearbyEntities(box, e -> e instanceof Item)) {
            Item item = (Item) entity;
            if (item.getTicksLived() > 10 || item.getThrower() != null) continue;

            switch (mode) {
                case ORIGIN -> moveItem(item, origin);
                case PLAYER -> moveItem(item, player.getLocation());
                case INVENTORY -> {
                    var leftover = player.getInventory().addItem(item.getItemStack());
                    if (leftover.isEmpty()) {
                        item.remove();
                    } else {
                        item.setItemStack(leftover.values().iterator().next());
                        moveItem(item, player.getLocation());
                    }
                }
                default -> { }
            }
        }
    }

    private void moveItem(Item item, Location to) {
        item.teleport(to);
        item.setVelocity(new Vector(0, 0, 0));
    }

    // ===== Gieo cả ruộng =====

    private static Material cropFor(Material seed) {
        return switch (seed) {
            case WHEAT_SEEDS -> Material.WHEAT;
            case CARROT -> Material.CARROTS;
            case POTATO -> Material.POTATOES;
            case BEETROOT_SEEDS -> Material.BEETROOTS;
            case NETHER_WART -> Material.NETHER_WART;
            default -> null;
        };
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlantInteract(PlayerInteractEvent event) {
        if (!plantEnabled) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getBlockFace() != BlockFace.UP) return;
        if (event.useInteractedBlock() == Event.Result.DENY) return;

        Player player = event.getPlayer();
        if (player.getGameMode() != GameMode.SURVIVAL) return;
        if (!player.hasPermission("veinminer.use")) return;
        if (plantRequireSneak && !player.isSneaking()) return;
        if (disabledWorlds.contains(player.getWorld().getName())) return;
        if (player.getPersistentDataContainer().has(disabledKey, PersistentDataType.BYTE)) return;

        ItemStack item = event.getItem();
        if (item == null) return;
        Material seed = item.getType();
        Material crop = cropFor(seed);
        if (crop == null) return;

        Block soil = event.getClickedBlock();
        if (soil == null || soil.getType() != soilFor(crop)) return;
        if (!soil.getRelative(BlockFace.UP).getType().isAir()) return;

        // Chờ tick sau: lúc đó game đã tự gieo ô vừa bấm và trừ 1 hạt.
        getServer().getScheduler().runTask(this, () -> plantField(player, soil, seed, crop));
    }

    private static Material soilFor(Material crop) {
        return crop == Material.NETHER_WART ? Material.SOUL_SAND : Material.FARMLAND;
    }

    private void plantField(Player player, Block originSoil, Material seed, Material crop) {
        if (!player.isOnline()) return;
        if (originSoil.getRelative(BlockFace.UP).getType() != crop) return; // ô gốc không gieo được

        Material soilType = soilFor(crop);
        BlockData cropData = Bukkit.createBlockData(crop);

        Set<Block> visited = new HashSet<>();
        Queue<Block> queue = new ArrayDeque<>();
        visited.add(originSoil);
        queue.add(originSoil);

        int ox = originSoil.getX(), oz = originSoil.getZ();
        int planted = 0;

        while (!queue.isEmpty() && planted < plantMaxBlocks) {
            Block current = queue.poll();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    Block next = current.getRelative(dx, 0, dz);
                    if (Math.abs(next.getX() - ox) > plantMaxDistance
                            || Math.abs(next.getZ() - oz) > plantMaxDistance) continue;
                    if (!visited.add(next)) continue;
                    if (next.getType() != soilType) continue;

                    queue.add(next); // đất đã có cây vẫn được đi qua để nối tới ô khác

                    Block above = next.getRelative(BlockFace.UP);
                    if (!above.getType().isAir()) continue;
                    if (!above.canPlace(cropData)) continue;

                    BlockPlaceEvent placeEvent = new BlockPlaceEvent(
                            above, above.getState(), next, new ItemStack(seed),
                            player, true, EquipmentSlot.HAND);
                    Bukkit.getPluginManager().callEvent(placeEvent);
                    if (placeEvent.isCancelled() || !placeEvent.canBuild()) continue;

                    if (!player.getInventory().removeItem(new ItemStack(seed, 1)).isEmpty()) {
                        return; // hết hạt giống
                    }
                    above.setType(crop);
                    planted++;
                    if (planted >= plantMaxBlocks) return;
                }
            }
        }
    }

    private static Material seedFor(Material crop) {
        return switch (crop) {
            case WHEAT -> Material.WHEAT_SEEDS;
            case CARROTS -> Material.CARROT;
            case POTATOES -> Material.POTATO;
            case BEETROOTS -> Material.BEETROOT_SEEDS;
            case NETHER_WART -> Material.NETHER_WART;
            case SWEET_BERRY_BUSH -> Material.SWEET_BERRIES;
            default -> null; // loại lạ: trồng lại miễn phí
        };
    }

    /** Lấy 1 hạt giống từ đồ vừa rơi quanh block, nếu không có thì lấy từ túi người chơi. */
    private boolean takeSeed(Player player, Block block, Material crop) {
        Material seed = seedFor(crop);
        if (seed == null) return true;

        var center = block.getLocation().add(0.5, 0.5, 0.5);
        for (var entity : block.getWorld().getNearbyEntities(center, 1.5, 1.5, 1.5, e -> e instanceof Item)) {
            Item item = (Item) entity;
            ItemStack stack = item.getItemStack();
            if (stack.getType() != seed) continue;
            if (stack.getAmount() <= 1) {
                item.remove();
            } else {
                stack.setAmount(stack.getAmount() - 1);
                item.setItemStack(stack);
            }
            return true;
        }
        return player.getInventory().removeItem(new ItemStack(seed, 1)).isEmpty();
    }

    private boolean isMature(Block block) {
        return block.getBlockData() instanceof Ageable ageable
                && ageable.getAge() >= ageable.getMaximumAge();
    }

    /**
     * Phá block mà không trừ độ bền công cụ (chỉ khối đầu tiên bị trừ theo cách vanilla).
     * Vẫn gọi BlockBreakEvent để plugin bảo vệ đất chặn được, và đồ rơi tính theo công cụ
     * (Fortune, Silk Touch...).
     */
    private boolean breakWithoutDamage(Player player, Block block, ItemStack tool) {
        BlockBreakEvent breakEvent = new BlockBreakEvent(block, player);
        Bukkit.getPluginManager().callEvent(breakEvent);
        if (breakEvent.isCancelled()) return false;

        if (breakEvent.isDropItems()) {
            return block.breakNaturally(tool, true, true);
        }
        block.setType(Material.AIR); // plugin khác yêu cầu không rơi đồ
        return true;
    }

    private boolean toolUsable(ItemStack tool, ToolType required) {
        if (tool == null || tool.getType().isAir()) return required == ToolType.ANY;
        if (!stopBeforeBreak || freeDurability) return true; // không trừ độ bền thì không lo vỡ
        if (tool.getItemMeta() instanceof Damageable damageable) {
            int max = damageable.hasMaxDamage()
                    ? damageable.getMaxDamage()
                    : tool.getType().getMaxDurability();
            if (max > 0) {
                return max - damageable.getDamage() > 2; // chừa lại cho block đầu tiên
            }
        }
        return true;
    }

    /** Flood-fill 26 hướng (tính cả chéo để chặt cây hết cành). */
    private List<Block> findVein(Block origin, Set<Material> match, int limit,
                                 boolean matureOnly, boolean keepBase) {
        List<Block> result = new ArrayList<>();
        Set<Block> visited = new HashSet<>();
        Queue<Block> queue = new ArrayDeque<>();

        visited.add(origin);
        queue.add(origin);

        int ox = origin.getX(), oy = origin.getY(), oz = origin.getZ();

        while (!queue.isEmpty()) {
            Block current = queue.poll();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        Block next = current.getRelative(dx, dy, dz);
                        if (Math.abs(next.getX() - ox) > maxDistance
                                || Math.abs(next.getY() - oy) > maxDistance
                                || Math.abs(next.getZ() - oz) > maxDistance) continue;
                        if (!visited.add(next)) continue;
                        if (!match.contains(next.getType())) continue;
                        if (matureOnly && !isMature(next)) continue;

                        queue.add(next); // vẫn đi xuyên qua để nối các cột cây sát nhau
                        if (keepBase && isBase(next)) continue; // chừa gốc cho cây mọc lại
                        result.add(next);
                        if (result.size() >= limit) return result;
                    }
                }
            }
        }
        return result;
    }
}
