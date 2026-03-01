package net.trollyloki.murdermystery.game;

import net.trollyloki.minigames.library.managers.Game;
import net.trollyloki.minigames.library.managers.MiniGameManager;
import net.trollyloki.minigames.library.managers.Party;
import net.trollyloki.minigames.library.utils.MiniGameUtils;
import net.trollyloki.murdermystery.MurderMysteryPlugin;
import org.bukkit.*;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.EulerAngle;

import java.util.*;
import java.util.function.Predicate;

public class MurderMysteryGame extends Game {

    public static final String MUTE_CHANNEL = "murdermystery:mute";

    private final MurderMysteryPlugin plugin;
    private boolean running = false;
    private Map map = null;
    private HashSet<UUID> alive = null;
    private HashMap<UUID, Role> roles = null;
    private int time = 0, graceTime = 0, potatoTime = 0;
    private String formattedTime = "0:00";

    private boolean hotPotatoMode = false, invisMode = false, speedMode = false;
    private ItemStack sword, bow, potato;

    private UUID potatoVictim = null;
    private ArmorStand droppedBow;
    private boolean potatoCooldown = false;
    private HashMap<UUID, Integer> arrowTimes;


    public MurderMysteryGame(MiniGameManager manager, MurderMysteryPlugin plugin) {
        super(manager);
        this.plugin = plugin;
    }


    public MurderMysteryPlugin getPlugin() {
        return plugin;
    }

    /**
     * 将整个队伍的所有在线玩家添加到游戏中
     *  @param party 要添加的队伍对象
     *  @return 添加的玩家数量
     */
    @Override
    public int addAll(Party party) {
        Set<Player> players = party.getOnlinePlayers();
        String title = plugin.getConfigString("scoreboard.title");
        for (Player player : players) {
            add(player.getUniqueId());
            getScoreboard().add(player.getUniqueId(), player.getName());
            getScoreboard().getPlayerScoreboard(player.getUniqueId()).setTitle(title);
        }
        return players.size();
    }

    public boolean isRunning() {
        return running;
    }


    public Map getMap() {
        return map;
    }

    public Set<UUID> getAlivePlayers() {
        if (alive == null)
            return null;
        else
            return Collections.unmodifiableSet(alive);
    }

    public int getAlivePlayerCount() {
        return alive == null ? 0 : alive.size();
    }


    public boolean isAlive(Player player) {
        return alive.contains(player.getUniqueId());
    }

    public Role getRole(Player player) {
        return roles != null ? roles.get(player.getUniqueId()) : null;
    }

    /**
     * 为制定玩家设置角色
     *
     * @param player
     * @param role
     * @return 玩家之前的角色，如果之前没有角色则返回null
     */
    public Role setRole(Player player, Role role) {
        if (roles == null)
            return null;

        Role previous;
        if (role != null) {
            previous = roles.put(player.getUniqueId(), role);
            player.addScoreboardTag(role.name().toLowerCase());
        } else
            previous = roles.remove(player.getUniqueId());

        if (previous != null)
            player.removeScoreboardTag(previous.name().toLowerCase());
        return previous;
    }

    public int getTimeLeft() {
        return time;
    }

    public String getFormattedTimeLeft() {
        return formattedTime;
    }


    public boolean isGracePeriod() {
        return graceTime >= 0;
    }

    /**
     * 在指定地图上开始游戏
     *
     * @param map 游戏地图
     * @param potatoChance 热土豆模式概率(0-100)
     * @param invisChance 隐身模式概率(0-100)
     * @param speedChance 加速模式概率(0-100)
     * @throws IllegalStateException 如果游戏已在运行或在线玩家少于2人
     */
    public void start(Map map, int potatoChance, int invisChance, int speedChance) {
        if (isRunning())
            throw new IllegalStateException("Game is already running");

        Set<Player> players = getOnlinePlayers();
        if (players.size() < 2)
            throw new IllegalStateException("Less than 2 players are online");
        //初始化游戏状态
        this.running = true;
        this.map = map;
        this.time = plugin.getConfig().getInt("time.total");
        this.graceTime = plugin.getConfig().getInt("time.grace");
        this.arrowTimes = new HashMap<>();
        // 从配置中获取热土豆模式的倒计时时间
        this.potatoTime = plugin.getConfig().getInt("time.potato");
        hotPotatoMode = Math.random() < potatoChance / 100.0;
        invisMode = Math.random() < invisChance / 100.0;
        speedMode = Math.random() < speedChance / 100.0;
        // 初始化玩家状态容器
        this.alive = new HashSet<>();
        this.roles = new HashMap<>();
        ArrayList<Player> options = new ArrayList<>(players);
        if (hotPotatoMode) {
            this.potatoVictim = MiniGameUtils.getRandomElement(options).getUniqueId();
        }
        setRole(MiniGameUtils.removeRandomElement(options), Role.MURDERER);
        setRole(MiniGameUtils.removeRandomElement(options), Role.DETECTIVE);
        if (options.size() > 2)
            setRole(MiniGameUtils.removeRandomElement(options), Role.UNDERDOG);
        for (Player bystander : options)
            setRole(bystander, Role.BYSTANDER);

        getScoreboard().setNameTagVisibility(false);
        for (Player player : players) {

            player.teleport(map.getLocation());
            player.setLevel(0);
            player.getInventory().clear();
            MiniGameUtils.clearPotionEffects(player);
            player.addPotionEffect(new PotionEffect(PotionEffectType.SATURATION, time * 20, 255,
                    true, false, false));
            if (invisMode)
                player.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, time * 20, 0,
                    false, true, true));
            if (speedMode)
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, time * 20, 9,
                        false, true, true));
            player.setGameMode(GameMode.ADVENTURE);

            alive.add(player.getUniqueId());
            Role role = getRole(player);

            int slot = 1;
            if (player.getInventory().getHeldItemSlot() == slot)
                slot++;
            if (role == Role.MURDERER) {

                sword = new ItemStack(Material.IRON_SWORD);
                ItemMeta meta = sword.getItemMeta();
                meta.setDisplayName(plugin.getConfigString("items.murderer.sword_name"));
                meta.setUnbreakable(true);
                sword.setItemMeta(meta);
                player.getInventory().setItem(slot, sword);

            } else if (role == Role.DETECTIVE) {

                bow = new ItemStack(Material.BOW);
                ItemMeta meta = bow.getItemMeta();
                meta.setDisplayName(plugin.getConfigString("items.detective.bow_name"));
                meta.setUnbreakable(true);
                // meta.addEnchant(Enchantment.ARROW_INFINITE, 1, false);
                bow.setItemMeta(meta);
                player.getInventory().setItem(slot, bow);

            } else if (role == Role.UNDERDOG) {

                player.getInventory().setItem(slot, new ItemStack(Material.SNOWBALL));

            }

            if (hotPotatoMode && player.getUniqueId().equals(potatoVictim)) {

                potato = new ItemStack(Material.BAKED_POTATO);
                ItemMeta meta = potato.getItemMeta();
                meta.setDisplayName(plugin.getConfigString("items.potato.potato_name"));
                meta.setLore(Arrays.asList(plugin.getConfigString("items.potato.potato_lore")));
                potato.setItemMeta(meta);
                if (player.getInventory().getHeldItemSlot() == 3)
                    player.getInventory().setItem(4, potato);
                else
                    player.getInventory().setItem(3, potato);

            }
            player.getInventory().setItem(9, new ItemStack(Material.ARROW));

            // 显示游戏开始标题和副标题
            player.sendTitle(convertPlaceholders(plugin.getConfigString("titles.start.title"), player),
                    convertPlaceholders(plugin.getConfigString("titles.start.subtitle"), player),
                    5, 100, 10);

        }

    }

    public void stop() {
        if (!isRunning())
            throw new IllegalStateException("Game is not running");

        if (this.droppedBow != null)
            droppedBow.remove();
        this.droppedBow = null;
        this.arrowTimes = null;
        this.running = false;

        for (Player player : getOnlinePlayers()) {
            mute(player, false);
            player.setLevel(0);
            player.getInventory().clear();
            player.removePotionEffect(PotionEffectType.SATURATION);
            player.removePotionEffect(PotionEffectType.INVISIBILITY);
            player.removePotionEffect(PotionEffectType.SPEED);
            player.setGlowing(false);
            setRole(player, null);
        }

        this.alive = null;
        this.roles = null;
        close();
    }

    public String convertPlaceholders(String string, Player player) {
        Map map = getMap();
        Role role = null;
        if (isAlive(player))
            role = getRole(player);
        if (role == null)
            role = Role.DEAD;
        int alive = getAlivePlayerCount();
        String time = getFormattedTimeLeft();
        int score = plugin.getScore(player.getUniqueId());

        return string
                .replaceAll("%map%", map != null ? map.getName() : "None")
                .replaceAll("%role%", plugin.getConfigString("roles." + role.name().toLowerCase() + ".name"))
                .replaceAll("%goal%", plugin.getConfigString("roles." + role.name().toLowerCase() + ".goal"))
                .replaceAll("%alive%", String.valueOf(alive))
                .replaceAll("%time%", time)
                .replaceAll("%score%", String.valueOf(score));
    }


    public ArrayList<String> convertPlaceholders(List<String> strings, Player player) {
        ArrayList<String> list = new ArrayList<>();
        for (String string : strings)
            list.add(convertPlaceholders(string, player));
        return list;
    }


    public Role kill(Player player) {
        if (!isRunning())
            return null;

        alive.remove(player.getUniqueId());
        Role role = getRole(player);
        if (role != null) {

            player.setGameMode(GameMode.SPECTATOR);
            player.getInventory().clear();

            for (Player p : getOnlinePlayers())
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_DEATH, SoundCategory.PLAYERS, 1, 1);

            if (role == Role.MURDERER)
                end(EndReason.MURDERER_KILLED);
            else if (role == Role.DETECTIVE)
                dropBow(player.getLocation());

            if (player.getUniqueId().equals(potatoVictim)) {
                potatoVictim = null;
            }

            if (getAlivePlayerCount() <= 1)
                end(EndReason.ALL_KILLED);

        }
        if (isRunning())
            mute(player, true);
        return role;
    }

    /**
     * Attempts to change the mute status of the given player
     *
     * @param player Player
     * @param mute {@code true} to mute, or {@code false} to unmute
     */
    public void mute(Player player, boolean mute) {
        byte status = (byte) (mute ? 1 : 0);
        player.sendPluginMessage(plugin, MUTE_CHANNEL, new byte[]{status});
    }


    public void dropBow(Location location) {

        if (droppedBow != null)
            droppedBow.remove();

        droppedBow = location.getWorld().spawn(location, ArmorStand.class);
        droppedBow.setInvisible(true);
        droppedBow.setInvulnerable(true);
        droppedBow.setRightArmPose(new EulerAngle(-1.48353, 0, -0.174533));
        droppedBow.getEquipment().setItemInMainHand(bow, true);

        for (Player player : getOnlinePlayers())
            player.sendMessage(plugin.getConfigString("items.detective.bow_dropped"));

    }


    public void pickupBow(Player player) {

        if (droppedBow != null) {
            droppedBow.remove();
            droppedBow = null;
        }

        setRole(player, Role.DETECTIVE);
        player.getInventory().setItem(1, bow);

        for (Player p : getOnlinePlayers())
            p.sendMessage(plugin.getConfigString("items.detective.bow_pickedup"));

    }

    public void end(EndReason reason) {

        for (Player player : getOnlinePlayers()) {
            player.sendTitle(plugin.getConfigString("titles.end.title"),
                    plugin.getConfigString("titles.end.subtitles." + reason.name().toLowerCase()),
                    5, 100, 10);

            player.setExp(0);

            player.setGameMode(GameMode.SPECTATOR);
        }

        int score = 0;
        Predicate<UUID> winPredicate = null;
        switch (reason) {

            case MURDERER_KILLED:
            case TIME_EXPIRED:
                score = plugin.getConfig().getInt("score.default");
                winPredicate = player -> roles.get(player) != Role.MURDERER;
                break;
            case ALL_KILLED:
                score = plugin.getConfig().getInt("score.murderer");
                winPredicate = player -> roles.get(player) == Role.MURDERER;
                break;

        }

        for (UUID player : alive) {
            if (winPredicate.test(player))
                plugin.setScore(player, plugin.getScore(player) + score);
        }
        plugin.saveDatabase();

        stop();

    }

    private int tick = 0;

    /**
     * 游戏主循环方法，每tick执行一次
     * 负责处理游戏逻辑更新、计分板显示、时间控制等核心功能
     */
    @Override
    public void run() {

        // 获取当前在线的所有玩家
        Set<Player> players = getOnlinePlayers();

        // 每秒执行一次的逻辑（20 ticks = 1秒）
        if (tick % 20 == 0) {

            // 格式化剩余时间并更新到计分板
            this.formattedTime = MiniGameUtils.formatTime(this.time);

            // 从配置文件读取计分板行内容并处理颜色代码
            List<String> lines = plugin.getConfig().getStringList("scoreboard.lines");
            ListIterator<String> iter = lines.listIterator();
            while (iter.hasNext())
                iter.set(ChatColor.translateAlternateColorCodes('&', iter.next()));

            // 处理宽恕时间消息
            String graceMessage = null;
            if (isRunning() && this.graceTime >= 0 && this.graceTime <= 5) {
                if (this.graceTime == 0)
                    // 宽恕时间结束消息
                    graceMessage = plugin.getConfigString("time.grace_ended");
                else
                    // 宽恕时间警告消息
                    graceMessage = String.format(plugin.getConfigString("time.grace_warning"), this.graceTime);
            }

            // 处理热土豆模式逻辑
            String potatoMessage = null;
            // 几乎忘记检查土豆模式是否开启！如果没发现这个问题，我们会杀死一个null对象！
            // 已添加在玩家死亡时将potatoVictim设为null的逻辑
            if (isRunning() && hotPotatoMode && this.potatoTime >= 0
                    && this.potatoTime <= plugin.getConfig().getInt("time.potato_countdown")
                    && this.potatoVictim != null) {
                Player victim = Bukkit.getPlayer(potatoVictim);
                if (this.potatoTime == 0) {
                    // 土豆爆炸消息
                    potatoMessage = String.format(plugin.getConfigString("time.potato_burned"), victim.getName());
                    // 播放烟花效果
                    Firework firework = victim.getWorld().spawn(victim.getLocation(), Firework.class);
                    FireworkMeta fireMeta = firework.getFireworkMeta();
                    fireMeta.addEffect(FireworkEffect.builder().withColor(Color.RED).flicker(true).build());
                    firework.setFireworkMeta(fireMeta);
                    firework.detonate();
                    // 杀死持有土豆的玩家
                    kill(victim);
                } else {
                    // 土豆倒计时警告消息
                    potatoMessage = String.format(plugin.getConfigString("time.potato_warning"), this.potatoTime);
                }
            }

            // 检查是否到达发光时间点
            boolean glow = time == plugin.getConfig().getInt("time.glow");

            // 为每个玩家更新界面和状态
            for (Player player : players) {

                // 更新玩家的计分板显示
                getScoreboard().getPlayerScoreboard(player.getUniqueId())
                        .setLines(convertPlaceholders(lines, player));

                // 发送宽恕时间消息给所有玩家
                if (graceMessage != null)
                    player.sendMessage(graceMessage);
                // 发送土豆模式消息给所有玩家
                if (potatoMessage != null)
                    player.sendMessage(potatoMessage);

                // 处理发光效果：当到达指定时间且玩家存活时，非杀手角色获得发光效果
                if (glow && isAlive(player)) {
                    Role role = getRole(player);
                    if (role != null && role != Role.MURDERER)
                        player.setGlowing(true);
                }

            }

            // 游戏运行时的时间相关逻辑处理
            if (isRunning()) {
                // 宽恕时间倒计时
                if (this.graceTime >= 0)
                    this.graceTime--;

                // 热土豆模式倒计时
                if (this.potatoTime >= 0)
                    this.potatoTime--;

                // 检查游戏是否超时结束
                if (this.time <= 0)
                    end(EndReason.TIME_EXPIRED);
                else
                    // 游戏时间倒计时
                    this.time--;
            }

        }

        // 弓箭冷却系统处理（每次tick都检查）
        if (isRunning()) {
            for (Player player : players) {

                // 获取玩家的弓箭冷却时间
                Integer arrowTime = arrowTimes.get(player.getUniqueId());
                if (arrowTime != null) {

                    // 计算剩余冷却时间
                    int delta = arrowTime - tick;
                    if (delta <= 0) {
                        // 冷却结束，重置经验值并给予箭矢
                        player.setExp(0f);
                        arrowTimes.remove(player.getUniqueId());
                        player.getInventory().setItem(9, new ItemStack(Material.ARROW));
                    }
                    // 更新经验值条显示冷却进度
                    player.setExp((float) delta / (20 * plugin.getConfig().getInt("time.bow-cooldown")));

                }

            }
        }

        // 增加tick计数器
        tick++;

    }

    @Override
    public void onPlayerDamage(EntityDamageEvent event) {
        event.setCancelled(true);
        if (!isRunning())
            return;

        if (event.getCause() != EntityDamageEvent.DamageCause.FALL
                && event.getCause() != EntityDamageEvent.DamageCause.PROJECTILE
                && event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK)
            kill((Player) event.getEntity());
    }

    @Override
    public void onPlayerDamageByEntity(EntityDamageByEntityEvent event) {
        event.setCancelled(true);
        if (!isRunning())
            return;

        if (!isGracePeriod()) {

            Entity damager = event.getDamager();
            if (damager instanceof Projectile)
                damager = (Entity) ((Projectile) damager).getShooter(); // get projectile shooter as damager

            if (damager instanceof Player) {

                Player player = (Player) damager;
                if (player.getInventory().getItemInMainHand().getType() == Material.IRON_SWORD
                        || event.getDamager() instanceof Projectile) { // damage method is valid for kill

                    Role role = kill((Player) event.getEntity());
                    if (role != Role.MURDERER && getRole(player) != Role.MURDERER) // kill player if they killed an innocent
                        kill(player);

                }
                // Handling for if none of the above items were used to damage
                else if (player.getInventory().getItemInMainHand().getType() == Material.BAKED_POTATO) {
                	if (!potatoCooldown) {
                		player.getInventory().remove(Material.BAKED_POTATO);
                		((Player) event.getEntity()).getInventory().addItem(potato);
                		// haha funny sound
                		event.getEntity().getWorld().playSound(event.getEntity().getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 1, 1);
                		// new potato victim
                		potatoVictim = event.getEntity().getUniqueId();
                		// particles!!!!
                		event.getEntity().getWorld().spawnParticle(Particle.VILLAGER_ANGRY, event.getEntity().getLocation().add(0, 1, 0), 3, 0.3, 0, 0.3);
                		// set potato cooldown and set bukkitrunnable to remove it in a second
                		potatoCooldown = true;
                		new BukkitRunnable() {
							@Override
							public void run() {
								potatoCooldown = false;
								
							}
                		}.runTaskLater(plugin, 20);
                	}
                }

            }

        }

    }

    @Override
    public void onPlayerShootBow(EntityShootBowEvent event) {
        if (!isRunning())
            return;

        int arrowTime = tick + 20 * plugin.getConfig().getInt("time.bow-cooldown");
        arrowTimes.put(event.getEntity().getUniqueId(), arrowTime);
    }

    @Override
    public void onProjectileHit(ProjectileHitEvent event) {
        if (event.getEntity().getShooter() instanceof Player) {
            if (contains(((Player) event.getEntity().getShooter()).getUniqueId())) {
                event.getEntity().remove();
            }
        }
    }

    @Override
    public void onPlayerMove(PlayerMoveEvent event) {
        if (!isRunning())
            return;

        if (isAlive(event.getPlayer())) {
            Role role = getRole(event.getPlayer());
            if (droppedBow != null && (role == Role.BYSTANDER
                    || (role == Role.UNDERDOG && !event.getPlayer().getInventory().contains(Material.SNOWBALL)))
                    && event.getPlayer().getLocation().distanceSquared(droppedBow.getLocation()) <= 2.25)
                pickupBow(event.getPlayer());
        }
    }

    @Override
    public void onPlayerToggleFlight(PlayerToggleFlightEvent event) {
        if (isRunning() && event.isFlying())
            event.setCancelled(true);
    }

    @Override
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        if (isRunning())
            event.setCancelled(true);
    }

    @Override
    public void onPlayerQuit(PlayerQuitEvent event) {
        if (isRunning())
            kill(event.getPlayer());

        int online = 0;
        for (UUID player : getPlayers()) {
            if (!player.equals(event.getPlayer().getUniqueId()) && plugin.getServer().getPlayer(player) != null)
                online++;
        }
        if (online < 2) {
            plugin.getLogger().warning("This game is being released because less than 2 players are still online");
            close();
        }

    }

}
