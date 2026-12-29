package com.jrpetty.aztecabyss.network;

import com.jrpetty.aztecabyss.AztecAbyssConstants;
import com.jrpetty.aztecabyss.client.ClientAbyssState;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Registers the custom payload and provides the server-side send helper.
 * The client handler defers to {@link ClientAbyssState} (loaded only on the
 * client) to avoid touching client classes on a dedicated server.
 */
@EventBusSubscriber(modid = AztecAbyssConstants.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class ModNetworking {

    private ModNetworking() {
    }

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(
                AbyssStatePayload.TYPE,
                AbyssStatePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientAbyssState.accept(payload)));
        registrar.playToClient(
                RunRecapPayload.TYPE,
                RunRecapPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientAbyssState.openRecap(payload)));
        registrar.playToClient(
                AbyssCooldownPayload.TYPE,
                AbyssCooldownPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientAbyssState.acceptCooldown(payload)));
        registrar.playToClient(
                SquadPayload.TYPE,
                SquadPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientAbyssState.acceptSquad(payload)));
        registrar.playToClient(
                OpenMapPickerPayload.TYPE,
                OpenMapPickerPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientAbyssState.openMapPicker(payload)));
        registrar.playToServer(
                MapSelectPayload.TYPE,
                MapSelectPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer sp) {
                        // The maze is a different game, not another arena - it gets
                        // routed straight there rather than recorded as a choice.
                        if (payload.mapId() == MapSelectPayload.MAZE) {
                            com.jrpetty.aztecabyss.maze.MazeEvents.sendToMaze(sp);
                            return;
                        }
                        if (payload.mapId() >= MapSelectPayload.CUSTOM_BASE) {
                            com.jrpetty.aztecabyss.engine.PublishedMaps.playFromPicker(
                                    sp, payload.mapId() - MapSelectPayload.CUSTOM_BASE);
                            return;
                        }
                        // Creator is a mode, not a hunt - nothing is recorded as a
                        // choice, because there is no portal trip to record it for.
                        if (payload.mapId() == MapSelectPayload.CREATOR) {
                            // Locked: the door, not a chat line telling you to type
                            // the password after a command.
                            if (!com.jrpetty.aztecabyss.engine.MapCreator.mayEnter(sp)) {
                                PacketDistributor.sendToPlayer(sp, new CreatorGatePayload(false));
                                return;
                            }
                            String error = com.jrpetty.aztecabyss.engine.MapCreator.enter(sp, true);
                            if (error != null) {
                                sp.displayClientMessage(net.minecraft.network.chat.Component.literal(
                                        "§c" + error), false);
                            }
                            return;
                        }
                        int id = Math.max(0, Math.min(payload.mapId(),
                                com.jrpetty.aztecabyss.worldgen.ArenaMap.values().length - 1));
                        sp.getPersistentData().putInt("aztecabyss_chosen_map", id);
                        sp.displayClientMessage(net.minecraft.network.chat.Component.literal(
                                "§6✦ Hunt set: §e" + com.jrpetty.aztecabyss.worldgen.ArenaMap.byId(id).title()
                                        + " §7— step through the portal when you're ready."), false);
                    }
                }));
        registrar.playToClient(
                LeaderboardPayload.TYPE,
                LeaderboardPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> ClientAbyssState.openLeaderboards(payload)));
        registrar.playToServer(
                RequestLeaderboardPayload.TYPE,
                RequestLeaderboardPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer sp) {
                        sendLeaderboards(sp);
                    }
                }));
        registrar.playToClient(
                SkillTreePayload.TYPE,
                SkillTreePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> ClientAbyssState.openSkills(payload)));
        registrar.playToServer(
                SkillLearnPayload.TYPE,
                SkillLearnPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer sp) {
                        com.jrpetty.aztecabyss.maze.MazeEvents.onSkillClick(sp, payload.skillId());
                    }
                }));
        registrar.playToClient(
                MazeVictoryPayload.TYPE,
                MazeVictoryPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> ClientAbyssState.openVictory(payload)));
        registrar.playToClient(
                TradeBoardPayload.TYPE,
                TradeBoardPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> ClientAbyssState.openTradeBoard(payload)));
        registrar.playToClient(
                MazeInductionPayload.TYPE,
                MazeInductionPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> ClientAbyssState.openInduction(payload)));
        registrar.playToServer(
                TradeChoicePayload.TYPE,
                TradeChoicePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer sp) {
                        com.jrpetty.aztecabyss.maze.MazeEvents.chooseTrade(sp, payload.job());
                    }
                }));
        registrar.playToClient(
                RequisitionPayload.TYPE,
                RequisitionPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> ClientAbyssState.openRequisition(payload)));
        registrar.playToClient(
                CreatorGatePayload.TYPE,
                CreatorGatePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> ClientAbyssState.openCreatorGate(payload)));
        registrar.playToServer(
                CreatorUnlockPayload.TYPE,
                CreatorUnlockPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer sp) {
                        com.jrpetty.aztecabyss.engine.MapCreator.tryUnlock(sp, payload.attempt());
                    }
                }));
        registrar.playToClient(
                CreatorConsolePayload.TYPE,
                CreatorConsolePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> ClientAbyssState.openCreatorConsole(payload)));
        registrar.playToServer(
                CreatorActionPayload.TYPE,
                CreatorActionPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer sp) {
                        com.jrpetty.aztecabyss.engine.CreatorConsole.onAction(
                                sp, payload.action(), payload.a(), payload.b());
                    }
                }));
        registrar.playToServer(
                MazeHubActionPayload.TYPE,
                MazeHubActionPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer sp) {
                        com.jrpetty.aztecabyss.maze.MazeEvents.onHubAction(sp, payload.action());
                    }
                }));
        registrar.playToServer(
                RequisitionOrderPayload.TYPE,
                RequisitionOrderPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer sp) {
                        com.jrpetty.aztecabyss.maze.MazeEvents.onOrderClick(
                                sp, payload.id(), payload.delta());
                    }
                }));
        registrar.playToClient(
                CuePayload.TYPE,
                CuePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.jrpetty.aztecabyss.client.CombatFx.cue(payload)));
        registrar.playToClient(
                CombatFeedPayload.TYPE,
                CombatFeedPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.jrpetty.aztecabyss.client.CombatFx.feed(payload)));
        registrar.playToClient(
                BlessingOfferPayload.TYPE,
                BlessingOfferPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.jrpetty.aztecabyss.client.ClientBlessings.offer(payload)));
        registrar.playToClient(
                BlessingStatePayload.TYPE,
                BlessingStatePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.jrpetty.aztecabyss.client.ClientBlessings.accept(payload)));
        registrar.playToServer(
                BlessingChoicePayload.TYPE,
                BlessingChoicePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer sp) {
                        com.jrpetty.aztecabyss.blessing.Blessings.onChoice(sp, payload.choice());
                    }
                }));
        registrar.playToClient(
                EngineHudPayload.TYPE,
                EngineHudPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.jrpetty.aztecabyss.client.EngineHud.accept(payload)));
        registrar.playToClient(
                MazeStatePayload.TYPE,
                MazeStatePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.jrpetty.aztecabyss.client.ClientMazeState.accept(payload)));
        registrar.playToClient(
                MazeHubPayload.TYPE,
                MazeHubPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.jrpetty.aztecabyss.client.ClientMazeState.openHub(payload)));
        registrar.playToServer(
                RequestMazeHubPayload.TYPE,
                RequestMazeHubPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer sp) {
                        sendMazeHub(sp);
                    }
                }));
        registrar.playToServer(
                PingPayload.TYPE,
                PingPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof net.minecraft.server.level.ServerPlayer sp) {
                        com.jrpetty.aztecabyss.round.RoundManager.onPing(
                                sp, new net.minecraft.core.BlockPos(payload.x(), payload.y(), payload.z()));
                    }
                }));
    }

    /**
     * A player map's record for its card, as {@code "round|name"}, or empty when
     * nobody has played it yet. Solo and group boards both count: the record
     * is the furthest anybody has got, however many came along.
     */
    private static String mapRecord(net.minecraft.server.MinecraftServer server, String key) {
        var board = com.jrpetty.aztecabyss.data.Leaderboards.get(server);
        com.jrpetty.aztecabyss.data.Leaderboards.Row best = null;
        for (boolean group : new boolean[]{false, true}) {
            for (var row : board.top(key, group, 1)) {
                if (best == null || row.score() > best.score()) {
                    best = row;
                }
            }
        }
        return best == null ? "" : best.score() + "/" + best.name().replace('|', '/');
    }

    /** The trade board: one post, described in full, for the sign-up screen. */
    public static void sendTradeBoard(ServerPlayer player, String job) {
        if (player.getServer() == null) {
            return;
        }
        var jobs = com.jrpetty.aztecabyss.maze.MazeJobs.get(player.getServer());
        StringBuilder takers = new StringBuilder();
        for (ServerPlayer p : player.getServer().getPlayerList().getPlayers()) {
            if (jobs.is(p.getUUID(), job)) {
                if (!takers.isEmpty()) {
                    takers.append("§8, ");
                }
                takers.append("§f").append(p.getGameProfile().getName())
                        .append(" §8lv").append(jobs.levelOf(p.getUUID(), job));
            }
        }
        String current = jobs.jobOf(player.getUUID());
        PacketDistributor.sendToPlayer(player, new TradeBoardPayload(
                job,
                com.jrpetty.aztecabyss.maze.MazeJobs.display(job),
                com.jrpetty.aztecabyss.maze.MazeJobs.description(job),
                takers.toString(),
                current == null ? "" : com.jrpetty.aztecabyss.maze.MazeJobs.display(current)));
    }

    /**
     * The induction sheet: all four trades, for somebody who has not chosen.
     *
     * <p>Roster lines are built the same way the board's sheet builds them,
     * because "the Glade already has two Runners and nobody farming" is half
     * of the decision and the only part the client cannot know.
     */
    public static void sendInduction(ServerPlayer player) {
        if (player.getServer() == null) {
            return;
        }
        var jobs = com.jrpetty.aztecabyss.maze.MazeJobs.get(player.getServer());
        java.util.List<String> cards = new java.util.ArrayList<>();
        for (String job : com.jrpetty.aztecabyss.maze.MazeJobs.ALL) {
            StringBuilder takers = new StringBuilder();
            for (ServerPlayer p : player.getServer().getPlayerList().getPlayers()) {
                if (p != player && jobs.is(p.getUUID(), job)) {
                    if (!takers.isEmpty()) {
                        takers.append("§8, ");
                    }
                    takers.append("§f").append(p.getGameProfile().getName());
                }
            }
            cards.add(job
                    + "|" + com.jrpetty.aztecabyss.maze.MazeJobs.display(job)
                    + "|" + com.jrpetty.aztecabyss.maze.MazeJobs.blurb(job)
                    + "|" + com.jrpetty.aztecabyss.maze.MazeJobs.description(job)
                    + "|" + takers
                    + "|" + com.jrpetty.aztecabyss.maze.MazeJobs.perkLine(job, 1));
        }
        PacketDistributor.sendToPlayer(player, new MazeInductionPayload(cards));
    }

    public static void sendSkills(ServerPlayer player) {
        if (player.getServer() == null) {
            return;
        }
        var jobs = com.jrpetty.aztecabyss.maze.MazeJobs.get(player.getServer());
        var skills = com.jrpetty.aztecabyss.maze.MazeSkills.get(player.getServer());
        String job = jobs.jobOf(player.getUUID());
        if (job == null) {
            player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "§7Take a trade first — §fpick one at the four coloured stones§7 by the Box."), false);
            return;
        }
        java.util.List<String> rows = new java.util.ArrayList<>();
        for (var s : com.jrpetty.aztecabyss.maze.MazeSkills.forJob(job)) {
            StringBuilder packed = new StringBuilder();
            packed.append(s.id()).append('|').append(s.display()).append('|')
                    .append(skills.rank(player.getUUID(), s.id())).append('|')
                    .append(com.jrpetty.aztecabyss.maze.MazeSkills.MAX_RANK);
            for (String rank : s.ranks()) {
                packed.append('|').append(rank);
            }
            rows.add(packed.toString());
        }
        PacketDistributor.sendToPlayer(player, new SkillTreePayload(
                job,
                com.jrpetty.aztecabyss.maze.MazeJobs.display(job),
                skills.available(jobs, player.getUUID(), job),
                jobs.xpOf(player.getUUID(), job),
                com.jrpetty.aztecabyss.maze.MazeSkills.costPerPoint(job),
                rows));
    }

    /**
     * Sends a player the whole catalogue and their whole slate.
     *
     * <p>One packet for the lot, so opening the screen never waits and every
     * click is a single message each way. The screen is rebuilt from this rather
     * than patched, which is why adding a line can never leave the client
     * showing a balance the server does not agree with.
     */
    public static void sendOrders(ServerPlayer player) {
        if (player.getServer() == null
                || !(player.level() instanceof net.minecraft.server.level.ServerLevel level)) {
            return;
        }
        var orders = com.jrpetty.aztecabyss.maze.MazeOrders.get(level);
        var work = com.jrpetty.aztecabyss.maze.MazeDayWork.get(level);
        var mine = orders.slate(player.getUUID());

        // What the whole Glade has on order, line by line. With one shared pot
        // this is the number that decides anything - your own is a footnote.
        java.util.Map<String, Integer> glade = new java.util.HashMap<>();
        for (java.util.UUID who : orders.everyone()) {
            orders.slate(who).forEach((id, n) -> glade.merge(id, n, Integer::sum));
        }

        java.util.List<String> rows = new java.util.ArrayList<>();
        for (com.jrpetty.aztecabyss.maze.MazeOrders.Entry e
                : com.jrpetty.aztecabyss.maze.MazeOrders.catalogue()) {
            rows.add(e.group() + "|" + e.id() + "|" + e.display() + "|"
                    + e.count() + "|" + e.cost() + "|"
                    + mine.getOrDefault(e.id(), 0) + "|"
                    + glade.getOrDefault(e.id(), 0) + "|"
                    // The item's registry name, so the screen can draw the
                    // actual thing being bought rather than a line of text.
                    + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(e.item()));
        }

        String job = com.jrpetty.aztecabyss.maze.MazeJobs.get(level).jobOf(player.getUUID());
        String summary = orders.heads()
                + "|" + com.jrpetty.aztecabyss.maze.MazeOrders.fromHeads(level)
                + "|" + com.jrpetty.aztecabyss.maze.MazeDayWork.totalCredits(level)
                + "|" + orders.totalBounty()
                + "|" + work.unitsOf(player.getUUID())
                + "|" + com.jrpetty.aztecabyss.maze.MazeDayWork.quotaFor(job)
                + "|" + work.creditsOf(level, player.getUUID())
                + "|" + com.jrpetty.aztecabyss.maze.MazeDayWork.maxCredits()
                + "|" + (job == null ? "No trade"
                        : com.jrpetty.aztecabyss.maze.MazeJobs.display(job))
                + "|" + com.jrpetty.aztecabyss.maze.MazeDayWork.unitName(job);

        PacketDistributor.sendToPlayer(player, new RequisitionPayload(
                com.jrpetty.aztecabyss.maze.MazeClock.get(player.getServer()).day(),
                com.jrpetty.aztecabyss.maze.MazeOrders.pool(level),
                orders.committedTotal(),
                summary,
                rows));
    }

    public static void sendState(ServerPlayer player, boolean inRun, int round) {
        sendState(player, inRun, round, false);
    }

    public static void sendState(ServerPlayer player, boolean inRun, int round, boolean fogRound) {
        PacketDistributor.sendToPlayer(player, new AbyssStatePayload(
                inRun, round, fogRound, 0, AbyssStatePayload.pack(0, 0, -1), 0));
    }

    /** Full in-run state including the live HUD figures. */
    public static void sendHud(ServerPlayer player, int round, boolean fogRound,
                               int enemiesRemaining, int playersUp, int playersTotal, int myKills,
                               com.jrpetty.aztecabyss.worldgen.ArenaMap map, boolean boss,
                               com.jrpetty.aztecabyss.round.Omen omen) {
        PacketDistributor.sendToPlayer(player, new AbyssStatePayload(
                true, round, fogRound, enemiesRemaining,
                AbyssStatePayload.pack(playersUp, playersTotal, map.ordinal(), boss, omen.ordinal()), myKills));
    }

    /** Pushes the player's re-entry cooldown deadline so their screen can count it down. */
    public static void sendCooldown(ServerPlayer player, long cooldownUntil) {
        PacketDistributor.sendToPlayer(player, new AbyssCooldownPayload(cooldownUntil));
    }

    /** Opens the arena picker, pre-selecting their last choice and showing per-map bests. */
    public static void sendOpenMapPicker(ServerPlayer player) {
        java.util.List<Integer> bests = new java.util.ArrayList<>();
        if (player.getServer() != null) {
            com.jrpetty.aztecabyss.data.AbyssStats stats =
                    com.jrpetty.aztecabyss.data.AbyssStats.get(player.getServer());
            for (int i = 0; i < com.jrpetty.aztecabyss.worldgen.ArenaMap.values().length; i++) {
                bests.add(stats.bestRoundOnMap(player.getUUID(), i));
            }
        }
        java.util.List<String> custom = new java.util.ArrayList<>();
        if (player.getServer() != null) {
            for (com.jrpetty.aztecabyss.engine.PublishedMaps.Entry e
                    : com.jrpetty.aztecabyss.engine.PublishedMaps.ordered(player.getServer())) {
                // The three extra fields feed the player-maps browser: who made
                // it, and what game it plays - the ruleset's own title and
                // pitch, resolved here because the client cannot look them up.
                var rules = com.jrpetty.aztecabyss.engine.RulesetLoader.byId(e.ruleset());
                custom.add(e.name() + "|" + e.title() + "|" + e.difficulty() + "|" + e.blurb()
                        + "|" + e.author() + "|" + rules.displayTitle() + "|" + rules.blurb
                        + "|" + mapRecord(player.getServer(), "custom:" + e.name()));
            }
        }
        PacketDistributor.sendToPlayer(player, new OpenMapPickerPayload(
                player.getPersistentData().getInt("aztecabyss_chosen_map"), bests, custom));
    }

    /**
     * Packs every board on the server into one payload.
     *
     * <p>Flat strings, because the client has no way to look any of this up: a
     * published map is a file in the world folder that no client has heard of.
     * One list for every map and both boards, so opening the screen is one packet
     * however many maps there are.
     */
    public static void sendLeaderboards(ServerPlayer player) {
        if (player.getServer() == null) {
            return;
        }
        var board = com.jrpetty.aztecabyss.data.Leaderboards.get(player.getServer());
        java.util.List<String> rows = new java.util.ArrayList<>();
        java.util.List<String> labels = new java.util.ArrayList<>();

        java.util.LinkedHashMap<String, String> names = new java.util.LinkedHashMap<>();
        for (com.jrpetty.aztecabyss.worldgen.ArenaMap m : com.jrpetty.aztecabyss.worldgen.ArenaMap.values()) {
            names.put(m.name().toLowerCase(java.util.Locale.ROOT), m.title());
        }
        names.put("maze", "The Maze");
        for (com.jrpetty.aztecabyss.engine.PublishedMaps.Entry e
                : com.jrpetty.aztecabyss.engine.PublishedMaps.ordered(player.getServer())) {
            names.put("custom:" + e.name().toLowerCase(java.util.Locale.ROOT), e.title());
        }
        // Anything with a record but no name left - a map since unpublished -
        // still shows, under its key. Losing somebody's record because the map was
        // taken off the portal would be worse than an ugly label.
        //
        // The one exception is the retired third arena. Its boards stay on disk
        // untouched, but a records page for a map nobody can enter any more is a
        // page about nothing; the runs themselves still show in "Your runs".
        for (String key : board.mapsWithRecords()) {
            if (!key.equals("outpost")) {
                names.putIfAbsent(key, key);
            }
        }

        for (var entry : names.entrySet()) {
            String key = entry.getKey();
            labels.add(key + "|" + entry.getValue());
            boolean time = board.modeOf(key)
                    == com.jrpetty.aztecabyss.data.Leaderboards.Mode.TIME;
            for (boolean group : new boolean[]{false, true}) {
                var top = board.top(key, group, 10);
                for (int i = 0; i < top.size(); i++) {
                    var r = top.get(i);
                    String score = time
                            ? (r.seconds() / 60) + "m " + (r.seconds() % 60) + "s"
                            : "Round " + r.score();
                    rows.add(key + (group ? "#group" : "#solo") + "|" + (i + 1) + "|"
                            + r.name() + "|" + score + "|" + r.seconds() + "|" + r.party());
                }
            }
        }
        // The asker's own history rides along - see LeaderboardPayload.
        java.util.List<String> runs = new java.util.ArrayList<>();
        for (com.jrpetty.aztecabyss.data.RunHistory.Run r
                : com.jrpetty.aztecabyss.data.RunHistory.get(player.getServer())
                        .forPlayer(player.getUUID())) {
            runs.add(r.mapKey() + "|" + r.outcome() + "|" + r.score() + "|" + r.seconds()
                    + "|" + r.kills() + "|" + r.revives() + "|" + r.charted()
                    + "|" + r.party() + "|" + r.when());
        }
        PacketDistributor.sendToPlayer(player, new LeaderboardPayload(rows, labels, runs));
    }

    /** Pushes a player's squadmate list for the co-op teammate HUD. */
    public static void sendSquad(ServerPlayer player, java.util.List<TeammateInfo> teammates) {
        PacketDistributor.sendToPlayer(player, new SquadPayload(teammates));
    }

    public static void sendRecap(ServerPlayer player, int round, int kills, int revives, int survivalSeconds,
                                 int previousBest, boolean victory, boolean multiplayer, boolean extracted,
                                 int headshots, int deaths, boolean ritual,
                                 com.jrpetty.aztecabyss.worldgen.ArenaMap map) {
        PacketDistributor.sendToPlayer(player, new RunRecapPayload(
                round, kills, headshots, survivalSeconds,
                RunRecapPayload.pack(previousBest, deaths, revives),
                RunRecapPayload.packFlags(victory, multiplayer, extracted, ritual, map.ordinal())));
    }

    /**
     * The maze HUD's feed. Called from the same once-a-second loop that has
     * always updated the boss bar, so it walks nothing the bar did not.
     */
    public static void sendMazeState(ServerPlayer player, net.minecraft.server.level.ServerLevel level) {
        var server = player.getServer();
        if (server == null) {
            return;
        }
        var clock = com.jrpetty.aztecabyss.maze.MazeClock.get(level);
        var jobs = com.jrpetty.aztecabyss.maze.MazeJobs.get(server);
        var charts = com.jrpetty.aztecabyss.maze.MazeCharts.get(server);
        var orders = com.jrpetty.aztecabyss.maze.MazeOrders.get(level);
        java.util.UUID id = player.getUUID();
        String job = jobs.jobOf(id);
        PacketDistributor.sendToPlayer(player, new MazeStatePayload(
                clock.day(),
                clock.phase(),
                com.jrpetty.aztecabyss.maze.MazeClock.dayTicks(),
                com.jrpetty.aztecabyss.maze.MazeClock.nightTicks(),
                com.jrpetty.aztecabyss.maze.MazeRuntime.doorsOpen(),
                (int) Math.round(com.jrpetty.aztecabyss.maze.Griever.dayScale(level) * 10.0),
                job == null ? "" : job,
                job == null ? 0 : jobs.levelOf(id, job),
                com.jrpetty.aztecabyss.maze.MazeSting.stings(id),
                com.jrpetty.aztecabyss.maze.MazeSting.thresholdFor(level, player),
                com.jrpetty.aztecabyss.maze.MazeSting.changingSeconds(id),
                com.jrpetty.aztecabyss.maze.MazeJobs.carrying(id),
                com.jrpetty.aztecabyss.maze.MazeRuns.elapsedSeconds(level, id),
                jobs.larder(),
                orders.committedTotal(),
                com.jrpetty.aztecabyss.maze.MazeOrders.remaining(level),
                charts.gladePercent(),
                charts.myPercent(id),
                com.jrpetty.aztecabyss.maze.MazeRuntime.escapeSecondsLeft(level),
                com.jrpetty.aztecabyss.maze.MazeRaid.state(),
                com.jrpetty.aztecabyss.config.AbyssConfig.MAZE_DAY_LIMIT.get(),
                com.jrpetty.aztecabyss.maze.MazeNight.weather().ordinal(),
                com.jrpetty.aztecabyss.maze.MazeRuntime.openGate(level)));
    }

    /**
     * The hub sheet: the full chart plus who is doing what. Only ever sent in
     * answer to a request, because it is a kilobyte and a half that changes at
     * walking pace - see {@link MazeHubPayload}.
     */
    public static void sendMazeHub(ServerPlayer player) {
        var server = player.getServer();
        if (server == null
                || !player.level().dimension().equals(
                        com.jrpetty.aztecabyss.AztecAbyssConstants.MAZE_LEVEL_KEY)) {
            return;
        }
        var charts = com.jrpetty.aztecabyss.maze.MazeCharts.get(server);
        var jobs = com.jrpetty.aztecabyss.maze.MazeJobs.get(server);
        java.util.List<String> roster = new java.util.ArrayList<>();
        for (ServerPlayer p : player.serverLevel().players()) {
            String job = jobs.jobOf(p.getUUID());
            roster.add(p.getGameProfile().getName()
                    + "|" + (job == null ? "§8unsworn" : com.jrpetty.aztecabyss.maze.MazeJobs.display(job))
                    + "|" + (job == null ? 0 : jobs.levelOf(p.getUUID(), job))
                    + "|" + charts.myPercent(p.getUUID()));
        }
        // Swept against the world first, so a torch the reshape walled over
        // last midnight is not still burning on the sheet.
        var waypoints = com.jrpetty.aztecabyss.maze.MazeWaypoints.get(player.serverLevel());
        waypoints.refresh(player.serverLevel());
        PacketDistributor.sendToPlayer(player, new MazeHubPayload(
                charts.gladeBytes(),
                charts.mineBytes(player.getUUID()),
                charts.markBytes(),
                roster,
                waypoints.packedPosts()));
    }
}
