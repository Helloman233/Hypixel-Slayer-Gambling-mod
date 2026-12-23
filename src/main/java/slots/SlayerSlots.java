package slots;

import java.util.*;
import java.util.regex.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class SlayerSlots implements ClientModInitializer {
    record Drop(String name, int tier) {}
    record Held(Component msg, Drop drop, long time) {}

    static final Pattern DROP = Pattern.compile("^\\s*(PRAY RNGESUS|CRAZY RARE|VERY RARE|INSANE|RARE) DROP!\\s+(.+?)\\s*(?:\\(\\+[^)]*Magic Find[^)]*\\))?\\s*$");
    static final int[] COLORS = {0xFF777777, 0xFFB0C3D9, 0xFF4B69FF, 0xFFA335EE, 0xFFEB4B4B, 0xFFFFD700};
    // one list per slayer, ordered roughly common -> rare (that order sets the colors)
    // highest-tier boss odds in percent, from the Hypixel SkyBlock Wiki (December 2026), before Magic Find
    static final Map<String, String> POOLS = Map.of(
        "Zombies", "Foul Flesh=10|Revenant Viscera=10|Undead Catalyst=1|Revenant Shard=1|Revenant Catalyst=.5|Pestilence Rune=.25|Smite VI=.25|Paragon Shard=.2|Scythe Blade=.2|Snake Rune=.15|Beheaded Horror=.1|Festering Maggot=.1|Shredded Sinew=.1|Severed Hand=.075|Warden Heart=.02|Matcha Dye=.001",
        "Spiders", "Toxic Arrow Poison=5|Tarantula Silk=5|Spider Catalyst=1|Primordial Shard=1|Tarantula Catalyst=.5|Bite Rune=.25|Bane of Arthropods VI=.25|Fly Swatter=.25|Tarantula Talisman=.25|Darkness Within Rune=.25|Paragon Shard=.2|Shriveled Wasp=.2|Vial of Venom=.1|Digested Mosquito=.1|Ensnared Snail=.075|Primordial Eye=.02|Brick Red Dye=.001",
        "Wolves", "Golden Tooth=10|Hamster Wheel=5|Furball=1|Packmaster Shard=1|Spirit Rune=.25|Critical VI=.25|Butcher VI=.25|Red Claw Egg=.2|Paragon Shard=.2|Slayen't Ring=.15|Couture Rune=.15|Ever Regenerating Heart=.15|Overflux Capacitor=.1|Bowl of Fresh Air=.1|Grizzly Salmon=.1|Nature Spirit=.075|Pointy Eye=.075|Soul of the Omega=.03|Plasma Nucleus=.02|Celeste Dye=.001",
        "Endermen", "Twilight Arrow Poison=5|Null Atom=5|Mana Steal I=2.5|Transmission Tuner=2.5|Smarty Pants I=2|Summoning Eye=1|Hazmat Enderman=1|Pocket Espresso Machine=.5|End Rune=.5|Etherwarp Merger=.5|Endersnake Rune=.25|Big Brain III=.25|Handy Blood Chalice=.25|Sinful Dice=.25|Void Conqueror Enderman Skin=.25|Paragon Shard=.1|Enchant Rune=.075|End Stone Idol=.075|Judgement Core=.075|Exceedingly Rare Ender Artifact Upgrade=.05|Byzantium Dye=.0004",
        "Blazes", "Enchanted Blaze Powder=5|Bundle of Magma Arrows=5|Gabagool Distillate=5|Wisp's Ice-Flavored Water=2.5|Lavatears Rune=2.5|Mana Disintegrator=2.5|Kelvin Inverter=2.5|Scorched Power Crystal=2.5|Fine Opal Gemstone=2.5|Inferno Demonlord Shard=2|Duplex I=2|Scorched Books=1|Archfiend Dice=1|Smoldering VI=.25|Fiery Burst Rune=.25|High Class Archfiend Dice=.25|Paragon Shard=.1|Subzero Inverter=.1|Wilson's Engineering Plans=.1|Sharpness VII=.05|Flame Dye=.0004",
        "Vampires", "Enchanted Book Bundle (Quantum III)=10|Soultwist Rune=10|Bubba Blister=7.5|Fang-tastic Chocolate Chip=7.5|Guardian Lucky Block=5|McGrubber's Burger=2.5|Enchanted Book Bundle (The One)=1.75|Unfanged Vampire Part=1|Sangria Dye=.02");
    // drops first available at boss tier I, II, III, IV and V (Hypixel SkyBlock Wiki, December 2026)
    static final Map<String, String[]> TIERS = Map.of(
        "Zombies", new String[]{"Matcha Dye",
            "Foul Flesh|Undead Catalyst|Revenant Catalyst|Pestilence Rune",
            "Revenant Shard|Smite VI|Beheaded Horror",
            "Paragon Shard|Snake Rune|Festering Maggot|Scythe Blade",
            "Revenant Viscera|Shredded Sinew|Severed Hand|Warden Heart"},
        "Spiders", new String[]{"Brick Red Dye",
            "Toxic Arrow Poison|Spider Catalyst|Bite Rune",
            "Tarantula Catalyst|Bane of Arthropods VI|Fly Swatter|Tarantula Talisman",
            "Paragon Shard|Darkness Within Rune|Vial of Venom|Digested Mosquito",
            "Tarantula Silk|Primordial Shard|Shriveled Wasp|Ensnared Snail|Primordial Eye"},
        "Wolves", new String[]{"Celeste Dye",
            "Hamster Wheel|Spirit Rune",
            "Furball|Critical VI|Butcher VI|Red Claw Egg|Slayen't Ring",
            "Paragon Shard|Couture Rune|Overflux Capacitor|Bowl of Fresh Air|Grizzly Salmon",
            "Golden Tooth|Packmaster Shard|Ever Regenerating Heart|Nature Spirit|Pointy Eye|Soul of the Omega|Plasma Nucleus"},
        "Endermen", new String[]{"Byzantium Dye",
            "Twilight Arrow Poison|Summoning Eye|Endersnake Rune",
            "Mana Steal I|Transmission Tuner|Null Atom|Hazmat Enderman|Big Brain III",
            "Smarty Pants I|Pocket Espresso Machine|End Rune|Etherwarp Merger|Handy Blood Chalice|Sinful Dice|Void Conqueror Enderman Skin|Paragon Shard|Enchant Rune|End Stone Idol|Judgement Core|Exceedingly Rare Ender Artifact Upgrade"},
        "Blazes", new String[]{"Flame Dye",
            "Enchanted Blaze Powder|Bundle of Magma Arrows|Wisp's Ice-Flavored Water|Lavatears Rune|Mana Disintegrator|Scorched Books|Gabagool Distillate|Kelvin Inverter|Inferno Demonlord Shard",
            "Scorched Power Crystal|Archfiend Dice|Smoldering VI",
            "Fine Opal Gemstone|Paragon Shard|Duplex I|Fiery Burst Rune|High Class Archfiend Dice|Subzero Inverter|Wilson's Engineering Plans|Sharpness VII"},
        "Vampires", new String[]{"Sangria Dye",
            "Enchanted Book Bundle (Quantum III)|Soultwist Rune|Bubba Blister|Fang-tastic Chocolate Chip",
            "Guardian Lucky Block",
            "McGrubber's Burger|Unfanged Vampire Part",
            "Enchanted Book Bundle (The One)"});
    static final String[] ROMAN = {"I", "II", "III", "IV", "V"};

    static final String[] RARITY = {"", "COMMON", "RARE", "EPIC", "MYTHIC", "GOLD"};

    record Loot(String name, double chance) {}

    static List<Loot> table(String slayer) {
        return Arrays.stream(POOLS.get(slayer).split("\\|"))
            .map(e -> e.split("="))
            .map(e -> new Loot(e[0], Double.parseDouble(e[1]))).toList();
    }

    static int tierOf(double chance) {
        return chance < 0.1 ? 5 : chance < 0.2 ? 4 : chance < 1 ? 3 : chance < 5 ? 2 : 1;
    }

    static String clean(String name) {
        return name.toLowerCase(Locale.ROOT).replace("◆", "").replace("enchanted book", "")
            .replace("(", "").replace(")", "").trim().replaceAll("^\\d+x ", "");
    }

    /** Colors a real drop by its odds; keeps the chat rarity if the item isn't in the table. */
    Drop grade(Drop d) {
        String name = clean(d.name());
        List<Loot> loot = table(slayer);
        Loot match = loot.stream().filter(l -> clean(l.name()).equals(name)).findFirst()
            .orElseGet(() -> loot.stream().filter(l -> name.startsWith(clean(l.name())))
                .max(Comparator.comparingInt(l -> l.name().length())).orElse(null));
        return match == null ? d : new Drop(d.name(), tierOf(match.chance()));
    }

    final Random random = new Random();
    final List<Held> held = new ArrayList<>();
    final List<Held> showing = new ArrayList<>();
    final List<List<Drop>> reels = new ArrayList<>();
    String slayer = "Zombies";
    boolean questActive = true;
    boolean resolved;
    long start;           // start of the running animation, 0 = idle
    // per reel: 1 = slides past then rolls back, -1 = stops short then creeps on, 0 = honest
    int[] lastIndex;
    boolean[] stopped;
    int fanfare;

    static final int LANDING = 40, ROW = 60, W = 120, GAP = 8;
    static final long COLLECT = 1500;
    static final Drop NOTHING = new Drop("Nothing", 0);

    @Override
    public void onInitializeClient() {
        ClientReceiveMessageEvents.ALLOW_GAME.register((msg, overlay) -> overlay || onChat(msg));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> tick());
        ClientSendMessageEvents.ALLOW_COMMAND.register(cmd -> {
            if (cmd.equals("slotspeed") || cmd.startsWith("slotspeed ")) {
                setSpeed(cmd.substring("slotspeed".length()).trim());
                return false;
            }
            if (cmd.startsWith("slotslayer ")) {
                String wanted = cmd.substring("slotslayer ".length()).trim();
                for (String[] boss : BOSSES)
                    if (boss[1].equalsIgnoreCase(wanted)) slayer = boss[0];
                var player = Minecraft.getInstance().player;
                if (player != null) player.sendSystemMessage(Component.literal("Slot slayer: " + slayer));
                return false;
            }
            if (cmd.equals("sloticons")) {
                reportIcons();
                return false;
            }
            if (cmd.equals("slayerslots")) {
                openMenu = true;   // opened next tick, after the chat box has closed
                return false;
            }
            String[] words = cmd.split(" ");
            boolean forced = words[0].equals("slotbait");
            if (!forced && !words[0].equals("slottest")) return true;
            if (start != 0) return false;
            // "/slottest 2" tests two drops; with no number it picks 0 to 3
            int count = words.length > 1 && words[1].matches("[0-5]") ? Integer.parseInt(words[1]) : random.nextInt(4);
            begin();
            forceBait = forced;
            List<Loot> loot = table(slayer);
            for (int i = 0; i < count; i++) {
                Loot pick = loot.get(random.nextInt(loot.size()));
                showing.add(new Held(null, new Drop(pick.name(), tierOf(pick.chance())), 0));
            }
            return false;
        });
        try { speed = clamp(Float.parseFloat(java.nio.file.Files.readString(speedFile).trim())); }
        catch (Exception ignored) { }   // no saved speed yet
        loadItemList();
        loadHeads();
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("slayerslots", "reels"), this::render);
    }

    static float clamp(float v) { return Float.isFinite(v) ? Math.max(0.5f, Math.min(3f, v)) : 1f; }

    void setSpeed(String arg) {
        String reply;
        try {
            if (!arg.isEmpty()) {
                speed = clamp(Float.parseFloat(arg));
                java.nio.file.Files.writeString(speedFile, Float.toString(speed));
            }
            reply = "Slot speed: " + speed + "x (use /slotspeed 0.5 to 3)";
        } catch (NumberFormatException e) {
            reply = "Type a number, like /slotspeed 1.5";
        } catch (java.io.IOException e) {
            reply = "Slot speed: " + speed + "x (couldn't save it)";
        }
        var player = Minecraft.getInstance().player;
        if (player != null) player.sendSystemMessage(Component.literal(reply));
    }

    /** Returns false to hide the line until the reels reveal it. */
    boolean onChat(Component msg) {
        String s = msg.getString().replaceAll("§.", "").trim();
        for (String key : POOLS.keySet())
            if (s.startsWith("» Slay") && s.contains(key)) { slayer = key; questActive = true; }
        if (s.startsWith("SLAYER QUEST STARTED")) questActive = true;
        if (s.startsWith("SLAYER QUEST FAILED")) { questActive = false; flush(held); }
        if (s.startsWith("NICE! SLAYER BOSS SLAIN") || s.startsWith("SLAYER QUEST COMPLETE")) {
            questActive = false;
            if (start == 0) begin();
        }
        Matcher m = DROP.matcher(s);
        for (String[] boss : BOSSES)
            if (s.startsWith(boss[1] + " Slayer LVL")) slayer = boss[0];
        boolean collecting = start != 0 && !resolved;
        if (!m.matches() || !(questActive || collecting)) return true;
        int tier = switch (m.group(1)) {
            case "RARE" -> 1; case "VERY RARE" -> 2; case "CRAZY RARE" -> 3;
            case "INSANE" -> 4; default -> 5;
        };
        String name = m.group(2);
        if (name.startsWith("(") && name.endsWith(")")) name = name.substring(1, name.length() - 1);
        if (!isBossDrop(name)) return true;
        Held h = new Held(msg, new Drop(name, tier), System.currentTimeMillis());
        (collecting ? showing : held).add(h);
        return false;
    }

    static String key(String name) {
        return name.replaceAll("§.", "").replace("◆", "").trim()
            .replaceAll("^\\d+x ", "").replaceAll(" [IVX]+$", "").toLowerCase(Locale.ROOT);
    }

    static String text(com.google.gson.JsonObject o, String field) {
        return o.has(field) && o.get(field).isJsonPrimitive() ? o.get(field).getAsString() : null;
    }

    /** Public Hypixel list (no API key): item name to vanilla item, pack model and head skin. */
    void loadItemList() {
        var request = java.net.http.HttpRequest.newBuilder(java.net.URI.create("https://api.hypixel.net/v2/resources/skyblock/items")).build();
        java.net.http.HttpClient.newHttpClient()
            .sendAsync(request, java.net.http.HttpResponse.BodyHandlers.ofString())
            .thenAccept(response -> {
                var root = com.google.gson.JsonParser.parseString(response.body()).getAsJsonObject();
                for (var element : root.getAsJsonArray("items")) {
                    var item = element.getAsJsonObject();
                    String name = text(item, "name");
                    if (name == null) continue;
                    String skin = text(item, "skin");
                    if (skin == null && item.has("skin") && item.get("skin").isJsonObject())
                        skin = text(item.getAsJsonObject("skin"), "value");
                    if (text(item, "id") != null) apiIds.putIfAbsent(key(name), text(item, "id"));
                    apiLooks.putIfAbsent(key(name), new Look(text(item, "material"), text(item, "item_model"), skin));
                }
            })
            .exceptionally(error -> null);   // offline: keep the plain icons
    }

    final Map<String, Look> heads = new java.util.concurrent.ConcurrentHashMap<>();   // dye and rune head textures
    static final Pattern SKIN = Pattern.compile("Value:\\s*\"([A-Za-z0-9+/=]+)\"");

    /** Downloads the head textures from the community NotEnoughUpdates item repository. */
    void loadHeads() {
        loadHead("Void Conqueror Enderman Skin", "PET_SKIN_ENDERMAN");
        for (String dye : new String[]{"Matcha", "Brick Red", "Celeste", "Byzantium", "Flame", "Sangria"})
            loadHead(dye + " Dye", "DYE_" + dye.toUpperCase(Locale.ROOT).replace(' ', '_'));
        for (String rune : new String[]{"Pestilence", "Snake", "Bite", "Darkness Within", "Spirit", "Couture",
                "Endersnake", "End", "Enchant", "Lavatears", "Fiery Burst", "Soultwist"}) {
            String id = rune.equals("Pestilence") ? "ZOMBIE_SLAUGHTER" : rune.toUpperCase(Locale.ROOT).replace(' ', '_');
            loadHead(rune + " Rune", id + "_RUNE%3B1");
        }
    }

    void loadHead(String name, String id) {
        var url = java.net.URI.create("https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/items/" + id + ".json");
        java.net.http.HttpClient.newHttpClient()
            .sendAsync(java.net.http.HttpRequest.newBuilder(url).build(), java.net.http.HttpResponse.BodyHandlers.ofString())
            .thenAccept(response -> {
                if (response.statusCode() != 200) return;
                var item = com.google.gson.JsonParser.parseString(response.body()).getAsJsonObject();
                String tag = text(item, "nbttag");
                String shown = text(item, "displayname");
                if (tag == null || shown == null || !shown.replaceAll("§.", "").contains(name)) return;   // wrong item
                Matcher m = SKIN.matcher(tag);
                if (m.find()) heads.put(key(name), new Look(null, null, m.group(1)));
            })
            .exceptionally(error -> null);
    }

    // chat word, then the boss names that appear over its head
    static final String[][] BOSSES = {
        {"Zombies", "Zombie", "Revenant Horror", "Atoned Horror"},
        {"Spiders", "Spider", "Tarantula Broodfather", "Conjoined Brood"},
        {"Wolves", "Wolf", "Sven Packmaster", "Packmaster Soul"},
        {"Endermen", "Enderman", "Voidgloom Seraph"},
        {"Blazes", "Blaze", "Inferno Demonlord"},
        {"Vampires", "Vampire", "Riftstalker Bloodfiend"}};
    int bossTimer;

    /** Reads the name tags around your own boss ("Spawned by: you") to know which slayer it is. */
    void detectBoss() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || start != 0 || ++bossTimer % 10 != 0) return;
        String mine = "Spawned by: " + mc.player.getName().getString();
        for (var tag : mc.level.entitiesForRendering()) {
            if (!tag.getName().getString().replaceAll("§.", "").endsWith(mine)) continue;
            for (var other : mc.level.entitiesForRendering()) {
                if (other.distanceToSqr(tag) > 9) continue;
                String name = other.getName().getString();
                for (String[] boss : BOSSES)
                    for (int i = 2; i < boss.length; i++)
                        if (name.contains(boss[i])) { slayer = boss[0]; questActive = true; }
            }
        }
    }

    /** Only items on this slayer's list count as boss drops; armor from ordinary mobs stays in chat. */
    boolean isBossDrop(String drop) {
        String name = clean(drop);
        return name.isEmpty() || table(slayer).stream().anyMatch(l -> name.startsWith(clean(l.name())));
    }

    final Map<String, String> apiIds = new java.util.concurrent.ConcurrentHashMap<>();
    final Map<String, Identifier> packModels = new HashMap<>();   // item models found in loaded resource packs
    final com.google.gson.JsonObject savedItems = new com.google.gson.JsonObject();
    final java.nio.file.Path itemFile = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("slayerslots-items.json");
    boolean savedLoaded;

    void indexPack() {
        packModels.clear();
        var found = Minecraft.getInstance().getResourceManager().listResources("items", id -> id.getPath().endsWith(".json"));
        for (Identifier file : found.keySet()) {
            String path = file.getPath().substring("items/".length(), file.getPath().length() - ".json".length());
            var model = Identifier.fromNamespaceAndPath(file.getNamespace(), path);
            // skip menu graphics, then vanilla's own items
            if (file.getNamespace().equals("skyblock_gui") || file.getNamespace().equals("fsr_generated")) continue;
            if (file.getNamespace().equals("minecraft") && net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(model)) continue;
            String last = path.substring(path.lastIndexOf('/') + 1);
            packModels.put(path.contains("rune") && !last.contains("rune") ? last + "_rune" : last, model);
        }
    }

    // drops whose name in Hypixel's pack differs from the in-game name
    static final Map<String, String> PACK_NAMES = Map.of(
        "exceedingly rare ender artifact upgrade", "exceedingly_rare_ender_artifact_upgrader",
        "wilson's engineering plans", "wilson_engineering_plans",
        "fine opal gemstone", "fine_opal_gem");

    Identifier packModel(String k) {
        String slug = k.replace("'", "").replaceAll("[^a-z0-9]+", "_");
        List<String> tries = new ArrayList<>(List.of(PACK_NAMES.getOrDefault(k, slug), slug));
        String id = apiIds.get(k);
        if (id != null) tries.add(id.toLowerCase(Locale.ROOT));
        if (slug.endsWith("_rune")) tries.add("rune_" + slug.substring(0, slug.length() - 5));
        for (String t : tries)
            if (packModels.containsKey(t)) return packModels.get(t);
        return null;
    }

    /** /sloticons: says which items still have placeholders and saves the pack's model names. */
    void reportIcons() {
        indexPack();
        var file = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("slayerslots-pack-models.txt");
        String missing = table(slayer).stream().map(Loot::name)
            .filter(n -> !seen.containsKey(key(n)) && packModel(key(n)) == null && !heads.containsKey(key(n))
                && (apiLooks.get(key(n)) == null || apiLooks.get(key(n)).skin() == null))
            .collect(java.util.stream.Collectors.joining(", "));
        try {
            java.nio.file.Files.write(file, packModels.values().stream().map(Object::toString).sorted().toList());
        } catch (java.io.IOException e) {
            missing += " (could not save the list)";
        }
        var player = Minecraft.getInstance().player;
        if (player != null) player.sendSystemMessage(Component.literal(
            "No pack texture for: " + (missing.isEmpty() ? "nothing" : missing) + ". Found " + packModels.size() + " pack models and " + heads.size() + " of 19 downloaded heads."));
    }

    /** Exact items you have seen are kept between game sessions. */
    void loadSaved() {
        var level = Minecraft.getInstance().level;
        if (savedLoaded || level == null) return;
        savedLoaded = true;
        try {
            var ops = level.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
            var root = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(itemFile)).getAsJsonObject();
            for (var entry : root.entrySet()) {
                savedItems.add(entry.getKey(), entry.getValue());
                ItemStack.CODEC.parse(ops, entry.getValue()).result().ifPresent(stack -> seen.put(entry.getKey(), stack));
            }
        } catch (Exception ignored) { }   // nothing saved yet
    }

    void remember(String name, ItemStack stack) {
        boolean onAList = POOLS.keySet().stream().anyMatch(sl -> table(sl).stream().anyMatch(l -> key(l.name()).equals(name)));
        if (!onAList || savedItems.has(name)) return;
        var ops = Minecraft.getInstance().level.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        ItemStack.CODEC.encodeStart(ops, stack).result().ifPresent(json -> {
            savedItems.add(name, json);
            try { java.nio.file.Files.writeString(itemFile, savedItems.toString()); }
            catch (java.io.IOException ignored) { }
        });
    }

    void scanItems() {
        loadSaved();
        var player = Minecraft.getInstance().player;
        if (player == null || start != 0 || ++scanTimer % 10 != 0) return;
        for (var slot : player.containerMenu.slots) {
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            String name = key(stack.getHoverName().getString());
            if (!name.equals("enchanted book") && !seen.containsKey(name)) {
                seen.put(name, stack.copy());
                remember(name, stack);
            }
        }
    }

    ItemStack icon(String name) {
        String k = keys.computeIfAbsent(name, SlayerSlots::key);
        ItemStack exact = seen.get(k);
        if (exact != null) return exact;
        Identifier model = packModel(k);
        if (model != null) return built.computeIfAbsent(k, unused -> build(new Look(null, model.toString(), null), name));
        Look head = heads.get(k);
        if (head != null) return built.computeIfAbsent(k, unused -> build(head, name));
        Look look = apiLooks.get(k);
        if (look == null) return built.computeIfAbsent(k, unused -> fallback(name));
        return built.computeIfAbsent(k, unused -> build(look, name));
    }

    static ItemStack build(Look look, String name) {
        if (look.model() != null) {
            var model = Identifier.tryParse(look.model().toLowerCase(Locale.ROOT));
            if (model != null) {
                ItemStack stack = new ItemStack(Items.PAPER);
                stack.set(net.minecraft.core.component.DataComponents.ITEM_MODEL, model);
                return stack;
            }
        }
        if (look.skin() != null) {
            var texture = new com.mojang.authlib.properties.Property("textures", look.skin());
            var properties = new com.mojang.authlib.properties.PropertyMap(com.google.common.collect.ImmutableMultimap.of("textures", texture));
            var profile = new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(look.skin().getBytes()), "slot", properties);
            ItemStack stack = new ItemStack(Items.PLAYER_HEAD);
            stack.set(net.minecraft.core.component.DataComponents.PROFILE, net.minecraft.world.item.component.ResolvableProfile.createResolved(profile));
            return stack;
        }
        if (look.material() != null) {
            var id = Identifier.tryParse(look.material().toLowerCase(Locale.ROOT));
            var item = id == null ? null : net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            if (item != null) return new ItemStack(item);
        }
        return fallback(name);
    }

    void tick() {
        if (openMenu) {
            openMenu = false;
            Minecraft.getInstance().gui.setScreen(new Menu());
        }
        scanItems();
        detectBoss();
        long now = System.currentTimeMillis();
        if (start != 0) {
            if (!resolved && now - start >= COLLECT) resolve();
        } else {
            // drops that were not from a boss: never hide them longer than 15s
            List<Held> old = new ArrayList<>(held.stream().filter(h -> now - h.time() > 15000).toList());
            held.removeAll(old);
            flush(old);
        }
    }

    void flush(List<Held> list) {
        var player = Minecraft.getInstance().player;
        for (Held h : list)
            if (player != null && h.msg() != null) player.sendSystemMessage(h.msg());
        if (list == held) held.clear();
    }

    /** Opens the reels right away; the real results are filled in while they are still spinning. */
    void begin() {
        showing.clear();
        showing.addAll(held);
        held.clear();
        reels.clear();
        resolved = false;
        forceBait = false;
        fanfare = 0;
        lastTick = 0;
        impactAt = 0;
        start = System.currentTimeMillis();
        built.clear();   // picks up items learned since last spin
        indexPack();
        // opening sting as the screen cuts to black
        sound(SoundEvents.BEACON_ACTIVATE, 1.8f, 0.8f);
        sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.4f, 1f);
        sound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6f, 1f);
    }

    /** Runs after a short black pause: one reel per drop, and always at least one. */
    void resolve() {
        resolved = true;
        int n = Math.max(1, Math.min(MAX_REELS, showing.size()));
        List<Drop> pool = table(slayer).stream().map(l -> new Drop(l.name(), tierOf(l.chance()))).toList();
        reels.clear();
        for (int r = 0; r < n; r++) {
            List<Drop> strip = new ArrayList<>();
            for (int i = 0; i < LANDING + 12; i++)
                strip.add(random.nextFloat() < 0.2f ? NOTHING : pool.get(random.nextInt(pool.size())));
            strip.set(LANDING, r < showing.size() ? grade(showing.get(r).drop()) : NOTHING);
            reels.add(strip);
        }
        stops = new float[n][];
        holds = new long[n][];
        for (int r = 0; r < n; r++) plan(r, forceBait || random.nextFloat() < 0.3f);
        lastIndex = new int[n];
        stopped = new boolean[n];
        appeared = new boolean[n];
        spinFrom = appearAt(n > 1 ? 1 : 0) + 900;
        for (int r = 0; r < n; r++) spinFrom = Math.max(spinFrom, appearAt(r) + 900);
        startNanos = System.nanoTime();
    }

    /**
     * Where a reel rests, relative to the real result, ending on 0. A bait rests three or six
     * items away, so the real result is never peeking out above or below it.
     */
    void plan(int r, boolean baiting) {
        int fakes = !baiting ? 0 : random.nextFloat() < 0.3f ? 2 : 1;
        int side = random.nextBoolean() ? 1 : -1;
        stops[r] = new float[fakes + 1];
        holds[r] = new long[fakes + 1];
        List<Loot> loot = table(slayer);
        List<Loot> rare = loot.stream().filter(l -> tierOf(l.chance()) >= 4).toList();
        for (int i = 0; i <= fakes; i++) {
            int offset = (fakes - i) * 3 * side;
            // every stop is a little off-centre, so a real landing looks like a bait at first
            stops[r][i] = i < fakes || fakes == 0 ? offset + random.nextFloat() * 0.6f - 0.3f : 0;
            holds[r][i] = 200 + random.nextInt(900);
            if (offset == 0) continue;
            List<Loot> from = rare.isEmpty() || random.nextBoolean() ? loot : rare;
            Loot tease = from.get(random.nextInt(from.size()));
            reels.get(r).set(LANDING + offset, new Drop(tease.name(), tierOf(tease.chance())));
        }
        if (fakes == 0) {   // plain landing: drift, pause, then settle onto the line
            stops[r] = new float[]{stops[r][0], 0};
            holds[r] = new long[]{holds[r][0], 0};
        }
    }

    /** Reels teleport in from the outside towards the middle: left, right, next left... */
    long appearAt(int i) {
        int n = reels.size();
        int rank = i < (n + 1) / 2 ? 2 * i : 2 * (n - 1 - i) + 1;
        return 300 + rank * 600L;
    }

    long spinFrom;       // set once the number of reels is known
    boolean forceBait;
    float[][] stops;
    long[][] holds;
    static final int MAX_REELS = 5;
    static final long MOVE = 650;
    float speed = 1f;     // whole animation, set with /slotspeed
    final java.nio.file.Path speedFile = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("slayerslots-speed.txt");
    record Look(String material, String model, String skin) {}
    final Map<String, Look> apiLooks = new java.util.concurrent.ConcurrentHashMap<>();   // from Hypixel's item list
    final Map<String, ItemStack> seen = new HashMap<>();    // exact items spotted in your inventory and menus
    final Map<String, ItemStack> built = new HashMap<>();
    final Map<String, String> keys = new HashMap<>();
    long startNanos;     // fine-grained clock for smooth motion
    int scanTimer;
    boolean[] appeared;

    static long duration(int reel) { return 7000 + reel * 2000L; }
    long lastTick;
    long impactAt;       // when the last reel landed

    long settleTime(int reel) {
        long time = spinFrom + duration(reel);
        for (int i = 0; i + 1 < stops[reel].length; i++) time += holds[reel][i] + MOVE;
        return time;
    }

    float position(int reel, long t) {
        float[] path = stops[reel];
        float p = Math.max(0f, Math.min(1f, (t - spinFrom) / (float) duration(reel)));
        float pos = (LANDING + path[0]) * (1 - (float) Math.pow(1 - p, 3.2));   // long, slow roll to a stop
        long after = t - spinFrom - duration(reel);
        for (int i = 0; i + 1 < path.length && after > holds[reel][i]; i++) {
            after -= holds[reel][i];
            float q = smooth(after / (float) MOVE);
            pos = LANDING + path[i] + (path[i + 1] - path[i]) * q;
            after -= MOVE;
        }
        return pos;
    }

    static float smooth(float x) {
        x = Math.max(0f, Math.min(1f, x));
        return x * x * (3 - 2 * x);
    }

    static void sound(SoundEvent e, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, pitch, volume));
    }

    static ItemStack fallback(String n) {
        Item item = n.equals("Nothing") ? Items.BARRIER
            : n.matches(".* (I|III|VI|VII)") && !n.contains("Rune") ? Items.ENCHANTED_BOOK
            : n.contains("Rune") ? Items.MAGMA_CREAM
            : n.contains("Book") ? Items.ENCHANTED_BOOK
            : n.contains("Shard") ? Items.AMETHYST_SHARD
            : n.contains("Powder") ? Items.BLAZE_POWDER
            : n.contains("Arrows") ? Items.ARROW
            : n.contains("Flesh") ? Items.ROTTEN_FLESH
            : n.contains("Blade") ? Items.DIAMOND_HOE
            : n.contains("Catalyst") || n.contains("Core") ? Items.NETHER_STAR
            : n.contains("Poison") || n.contains("Water") ? Items.EXPERIENCE_BOTTLE
            : n.contains("Eye") ? Items.ENDER_EYE
            : n.contains("Heart") ? Items.HEART_OF_THE_SEA
            : Items.EMERALD;
        return new ItemStack(item);
    }

    /** Rounded rectangle at 2x resolution; rows with the same inset are drawn as one strip. */
    static void rounded(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int radius, int color) {
        g.pose().pushMatrix();
        g.pose().scale(0.5f, 0.5f);
        int r = radius * 2, left = x1 * 2, right = x2 * 2, top = y1 * 2, bottom = y2 * 2;
        g.fill(left, top + r, right, bottom - r, color);
        for (int row = 0; row < r; ) {
            int inset = inset(r, row), next = row + 1;
            while (next < r && inset(r, next) == inset) next++;
            g.fill(left + inset, top + row, right - inset, top + next, color);
            g.fill(left + inset, bottom - next, right - inset, bottom - row, color);
            row = next;
        }
        g.pose().popMatrix();
    }

    static int inset(int r, int row) {
        double dy = r - row - 0.5;
        return (int) Math.round(r - Math.sqrt(r * r - dy * dy));
    }

    static int argb(float alpha, int rgb) {
        return (Math.max(0, Math.min(255, (int) (alpha * 255))) << 24) | rgb;
    }

    /** Light pouring from the ceiling onto a reel, with a glow around it. Drawn behind the reel. */
    static void beam(GuiGraphicsExtractor g, int mid, int top, int bottom, long age) {
        float light = 0.75f + 0.25f * (1 - smooth(age / 700f));
        int ceiling = top - 260, floor = bottom + 30;
        for (int y = ceiling; y < floor; y += 8) {
            float down = (y - ceiling) / (float) (floor - ceiling);
            float fade = 1 - 0.55f * down;
            for (int layer = 0; layer < 3; layer++) {
                int spread = (int) ((14 + down * (W / 2f + 22)) * (1 - layer * 0.28f));
                g.fill(mid - spread, y, mid + spread, y + 8, argb(0.18f * light * fade, layer < 2 ? 0xFFE9A8 : 0xFFFBEA));
            }
        }
        for (int glow = 3; glow >= 1; glow--)
            rounded(g, mid - W / 2 - glow * 8, top - glow * 8, mid + W / 2 + glow * 8, bottom + glow * 8, 10 + glow * 8, argb(0.1f * light, 0xFFE9A8));
    }

    /** A warm wash over the reel so it looks lit; strongest the moment it arrives. */
    static void wash(GuiGraphicsExtractor g, int mid, int top, int bottom, long age) {
        float flash = 1 - smooth(age / 700f);
        g.fillGradient(mid - W / 2, top, mid + W / 2, bottom, argb(0.22f + 0.6f * flash, 0xFFFBEA), argb(0.5f * flash, 0xFFFBEA));
    }

    void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        if (start == 0) return;
        if (!resolved) {
            if (System.currentTimeMillis() - start < COLLECT) {   // black while the drops arrive
                g.nextStratum();
                g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0xFF000000);
                return;
            }
            resolve();
        }
        int n = reels.size();
        var font = Minecraft.getInstance().font;
        long t = (long) ((System.nanoTime() - startNanos) / 1_000_000.0 * speed);
        long end = 0;
        for (int i = 0; i < n; i++) end = Math.max(end, settleTime(i));
        long finished = end;
        if (t > end + 4500) { start = 0; flush(showing); showing.clear(); return; }

        boolean done = t >= end;
        int width = n * (W + GAP) - GAP;
        int legendWidth = Math.max(width, 376);
        int half = ROW * 3 / 2;
        float scale = Math.min(g.guiWidth() * 0.96f / legendWidth, g.guiHeight() * 0.94f / (half * 2 + 100));
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        int best = done ? reels.stream().mapToInt(r -> r.get(LANDING).tier()).max().orElse(0) : 0;

        // camera cuts straight to each reel, then jumps to the next shortly after it lands
        float zoom = 0, focus = 0;
        if (t >= spinFrom && t < finished + 800) {
            int watching = 0;
            while (watching < n - 1 && t >= settleTime(watching) + 500) watching++;
            zoom = 1;
            focus = -width / 2f + watching * (W + GAP) + W / 2f;
        }

        g.nextStratum();   // above the rest of the HUD
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0xFF000000);
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale(scale * (1 + 0.7f * zoom), scale * (1 + 0.7f * zoom));
        g.pose().translate(-focus * zoom, 0);
        g.centeredText(font, done ? (best > 0 ? "YOU GOT" : "NO RARE DROP") : "SLAYER SLOTS", 0, -half - 46, 0xFFFFFFFF);

        for (int i = 0; i < n; i++) {
            float pos = position(i, t);
            int index = Math.round(pos);
            boolean settled = t >= settleTime(i);
            if (index != lastIndex[i] && !settled && t > spinFrom && t - lastTick >= 65) {
                lastIndex[i] = index;
                lastTick = t;   // one shared rattle, so three fast reels don't turn into noise
                sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.4f, 0.7f);
            }
            if (settled && !stopped[i]) {
                stopped[i] = true;
                impactAt = System.nanoTime();
                // landing: heavy thud, bass hit and a chime
                sound(SoundEvents.ANVIL_LAND, 0.6f, 0.5f);
                sound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.5f, 1f);
                sound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.9f + i * 0.25f, 1f);
            }
            int x = -width / 2 + i * (W + GAP);
            long age = t - appearAt(i);
            if (age < 0) continue;              // not teleported in yet
            if (!appeared[i]) {
                appeared[i] = true;
                sound(SoundEvents.ENDERMAN_TELEPORT, 1.2f, 0.8f);
                sound(SoundEvents.NOTE_BLOCK_HAT.value(), 0.5f, 1f);   // lamp click
            }
            // teleport: starts as a tall thin streak and snaps into shape
            float in = smooth(age / 220f);
            beam(g, x + W / 2, -half, half, age);
            g.pose().pushMatrix();
            g.pose().translate(x + W / 2f, 0);
            g.pose().scale(0.05f + 0.95f * in, 1.5f - 0.5f * in);
            g.pose().translate(-(x + W / 2f), 0);
            int border = settled ? COLORS[reels.get(i).get(LANDING).tier()] : 0xFF555566;
            rounded(g, x - 3, -half - 3, x + W + 3, half + 3, 13, border);
            rounded(g, x, -half, x + W, half, 10, 0xFF14141C);
            g.enableScissor(x, -half + 6, x + W, half - 6);
            for (int k = (int) Math.floor(pos) - 2; k <= (int) Math.floor(pos) + 3; k++) {
                                // once a reel stops, only what you actually got stays visible
                if (settled && k != LANDING) continue;
                Drop d = reels.get(i).get(k >= 0 && k < reels.get(i).size() ? k : Math.floorMod(k, 30));
                g.pose().pushMatrix();
                g.pose().translate(x + W / 2f, (pos - k) * ROW);   // float position = smooth scrolling
                int color = COLORS[d.tier()];
                g.fill(-W / 2 + 4, -ROW / 2 + 2, W / 2 - 4, ROW / 2 - 2, (color & 0xFFFFFF) | 0x50000000);
                g.fill(-W / 2 + 4, ROW / 2 - 5, W / 2 - 4, ROW / 2 - 2, color);
                g.pose().pushMatrix();
                g.pose().translate(-20, -26);
                g.pose().scale(2.5f, 2.5f);
                g.item(icon(d.name()), 0, 0);
                g.pose().popMatrix();
                float shrink = Math.min(1f, (W - 12f) / font.width(d.name()));
                g.pose().pushMatrix();
                g.pose().translate(0, 17);
                g.pose().scale(shrink, shrink);
                g.centeredText(font, d.name(), 0, 0, COLORS[d.tier()]);
                g.pose().popMatrix();
                g.pose().popMatrix();
            }
            // soft fade where items roll in and out
            g.fillGradient(x, -half + 6, x + W, -half + 34, 0xFF14141C, 0x0014141C);
            g.fillGradient(x, half - 34, x + W, half - 6, 0x0014141C, 0xFF14141C);
            g.disableScissor();
            g.fill(x - 6, -1, x + 4, 1, 0xFFFFFFFF);
            g.fill(x + W - 4, -1, x + W + 6, 1, 0xFFFFFFFF);
            g.pose().popMatrix();
            wash(g, x + W / 2, -half, half, age);
        }

        double[] sums = new double[6];
        for (Loot l : table(slayer)) sums[tierOf(l.chance())] += l.chance();
        for (int tier = 5; tier >= 1 && t >= spinFrom; tier--) {
            int x = -legendWidth / 2 + (5 - tier) * legendWidth / 5 + legendWidth / 10;
            g.fill(x - 30, half + 10, x + 30, half + 13, COLORS[tier]);
            g.centeredText(font, RARITY[tier], x, half + 17, COLORS[tier]);
            String percent = sums[tier] == 0 ? "-" : new java.math.BigDecimal(sums[tier])
                .round(new java.math.MathContext(3)).stripTrailingZeros().toPlainString() + "%";
            g.centeredText(font, percent, x, half + 28, 0xFFFFFFFF);
        }

        if (done) {
            long since = t - end;
            float[] notes = {0.7f, 0.9f, 1.05f, 1.4f, 1.6f, 1.8f, 2.0f};
            int count = best == 0 ? 0 : Math.min(notes.length, 2 + best);
            if (fanfare < count && since > fanfare * 110L) {
                sound(SoundEvents.NOTE_BLOCK_PLING.value(), notes[fanfare], 1f);
                if (++fanfare == count) sound(best >= 3 ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP, 1f, 1f);
            }
            // more than five drops: list the rest underneath
            for (int i = n; i < showing.size(); i++) {
                Drop d = grade(showing.get(i).drop());
                g.centeredText(font, "+ " + d.name(), 0, half + 42 + (i - n) * 10, COLORS[d.tier()]);
            }
        }
        g.pose().popMatrix();

        // impact frame: a hard white frame, a hard dark one, then straight back
        long hit = impactAt == 0 ? Long.MAX_VALUE : (System.nanoTime() - impactAt) / 1_000_000;
        if (hit < 90) {
            g.nextStratum();
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), hit < 50 ? 0xFFFFFFFF : 0xC0000000);
        }

        if (done && best > 0) {
            float s = (t - end) / 1000f;
            Random r = new Random(7);
            for (int i = 0; i < 30 * best; i++) {
                double angle = r.nextDouble() * Math.PI * 2, speed = 80 + r.nextDouble() * 300;
                g.pose().pushMatrix();
                g.pose().translate((float) (cx + Math.cos(angle) * speed * s), (float) (cy + Math.sin(angle) * speed * s + 90 * s * s));
                g.fill(0, 0, 4, 4, COLORS[1 + r.nextInt(5)]);
                g.pose().popMatrix();
            }
        }
    }

    boolean openMenu;

    /** The /slayerslots menu: speed control plus every slayer's drops and odds. */
    class Menu extends Screen {
        String shown = slayer;

        Menu() { super(Component.literal("Slayer Slots")); }

        void changeSpeed(float by) {
            speed = clamp(speed + by);
            try { java.nio.file.Files.writeString(speedFile, Float.toString(speed)); }
            catch (java.io.IOException ignored) { }   // still applies until you restart
        }

        @Override
        protected void init() {
            int mid = (width - side()) / 2;
            addRenderableWidget(Button.builder(Component.literal("-"), b -> changeSpeed(-0.25f)).bounds(mid - 100, 22, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal("+"), b -> changeSpeed(0.25f)).bounds(mid + 30, 22, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(mid + 60, 22, 50, 20).build());
            int tab = Math.min(62, (width - side() - 8) / BOSSES.length);
            int left = mid - tab * BOSSES.length / 2;
            for (int i = 0; i < BOSSES.length; i++) {
                String[] boss = BOSSES[i];
                Button button = Button.builder(Component.literal(boss[1]), b -> { shown = boss[0]; rebuildWidgets(); })
                    .bounds(left + i * tab, 46, tab - 2, 20).build();
                button.active = !shown.equals(boss[0]);   // the open tab is greyed out
                addRenderableWidget(button);
            }
        }

        /** Room kept free on the right for the command list. */
        int side() { return Math.max(96, Math.min(130, width / 5)); }

        /** Each command, then what it does in short lines. */
        static final String[][] COMMANDS = {
            {"/slayerslots", "Opens this menu"},
            {"/slottest [0-5]", "Test spin with that", "many drops"},
            {"/slotbait [0-5]", "Test spin where", "every reel baits"},
            {"/slotspeed 0.5-3", "Sets animation speed.", "No number shows it"},
            {"/slotslayer <name>", "Picks the slayer:", "zombie, spider, wolf,", "enderman, blaze,", "vampire"},
            {"/sloticons", "Lists missing item", "textures"}};

        void commandList(GuiGraphicsExtractor g) {
            int left = width - side() + 1;
            float scale = Math.min(0.8f, (side() - 10) / 132f);   // small text
            int rows = 1;
            for (String[] command : COMMANDS) rows += command.length + 1;
            box(g, left, 3, width - 2, 12 + (int) (rows * 10 * scale));
            g.pose().pushMatrix();
            g.pose().translate(left + 5, 8);
            g.pose().scale(scale, scale);
            g.text(font, "Commands", 0, 0, 0xFF55FFFF);
            int y = 16;
            for (String[] command : COMMANDS) {
                g.text(font, command[0], 0, y, 0xFFFFD700);
                for (int i = 1; i < command.length; i++) g.text(font, command[i], 0, y + i * 10, 0xFFFFFFFF);
                y += command.length * 10 + 8;
            }
            g.pose().popMatrix();
        }

        /** A light gray frame with a dark middle, so the colored text stays readable. */
        void box(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2) {
            g.fill(x1, y1, x2, y2, 0xFFC6C6C6);
            g.fill(x1 + 2, y1 + 2, x2 - 2, y2 - 2, 0xFF2B2B2B);
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            int mid = (width - side()) / 2;
            int tab = Math.min(62, (width - side() - 8) / BOSSES.length);
            int column = Math.min(62, (width - side() - 8) / 5);
            int half = Math.min(200, (width - side() - 12) / 2);
            // one line per header (no odds) or drop, grouped by the lowest boss tier that gives it
            List<Loot> loot = table(shown).stream().sorted(Comparator.comparingDouble(Loot::chance)).toList();
            List<Loot> lines = new ArrayList<>();
            String[] tiers = TIERS.get(shown);
            for (int tier = 0; tier < tiers.length; tier++) {
                List<String> names = Arrays.asList(tiers[tier].split("\\|"));
                lines.add(new Loot("Tier " + ROMAN[tier] + "+ boss", -1));
                for (Loot l : loot) if (names.contains(l.name())) lines.add(l);
            }
            int rows = (lines.size() + 1) / 2;
            if (lines.get(rows - 1).chance() < 0) rows--;    // no header stranded at the bottom
            int tallest = Math.max(rows, lines.size() - rows);
            int rowHeight = Math.max(9, Math.min(12, (height - 104) / Math.max(1, tallest)));
            // backgrounds go first so the buttons sit on top of them
            box(g, mid - 112, 3, mid + 122, 44);
            g.fill(mid - tab * BOSSES.length / 2 - 3, 44, mid + tab * BOSSES.length / 2 + 1, 68, 0xFFC6C6C6);
            for (int tier = 5; tier >= 1; tier--) {
                int x = mid + (3 - tier) * column;
                box(g, x - column / 2 + 1, 69, x + column / 2 - 1, 93);
            }
            box(g, mid - half - 4, 93, mid + half + 4, 100 + tallest * rowHeight);
            super.extractRenderState(g, mouseX, mouseY, delta);
            commandList(g);
            g.centeredText(font, "Slayer Slots", mid, 8, 0xFFFFFFFF);
            g.centeredText(font, "Speed " + speed + "x", mid - 25, 28, 0xFFFFFFFF);

            double[] sums = new double[6];
            for (Loot l : loot) sums[tierOf(l.chance())] += l.chance();
            for (int tier = 5; tier >= 1; tier--) {
                int x = mid + (3 - tier) * column;
                g.centeredText(font, RARITY[tier], x, 72, COLORS[tier]);
                g.centeredText(font, sums[tier] == 0 ? "-" : percent(sums[tier]), x, 82, COLORS[tier]);
            }

            for (int i = 0; i < lines.size(); i++) {
                Loot l = lines.get(i);
                int x = i < rows ? mid - half : mid + 4;
                int y = 97 + (i < rows ? i : i - rows) * rowHeight;
                if (l.chance() < 0) {
                    g.text(font, l.name(), x, y, 0xFF55FFFF);
                    continue;
                }
                String odds = percent(l.chance());
                int room = half - 14 - font.width(odds) - 6;
                String name = font.width(l.name()) > room ? font.plainSubstrByWidth(l.name(), room - 8) + ".." : l.name();
                g.text(font, name, x + 6, y, COLORS[tierOf(l.chance())]);
                g.text(font, odds, x + half - 8 - font.width(odds), y, 0xFFFFFFFF);
            }
        }
    }

    /** Light gray frame with a dark inside so colored text stays readable. */
    static void box(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2) {
        g.fill(x1, y1, x2, y2, 0xFFC6C6C6);
        g.fill(x1 + 2, y1 + 2, x2 - 2, y2 - 2, 0xFF2A2A30);
    }

    static String percent(double chance) {
        return new java.math.BigDecimal(chance).round(new java.math.MathContext(3)).stripTrailingZeros().toPlainString() + "%";
    }
}
