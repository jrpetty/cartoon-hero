package com.jrpetty.mobtrumps.game;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * A Top Trumps battle between the player and the CPU (or two players, where
 * the challenged one sits in the CPU's seat).
 *
 * <p>The deck is dealt evenly. Whoever holds the turn picks a stat on their top
 * card; the better number wins both cards plus anything in the pot and picks
 * again. Ties send both cards to the pot. Take every card to win, or hold the
 * most when the round limit is reached.
 *
 * <p>On top of that sit two things that make a hand worth thinking about. Every
 * card has its set's {@link Ability}, which bends the round it fights in. And
 * each side has four {@link BattleItem}s to spend across the game, at most one
 * a round. Both can be switched off for the plain game.
 */
public final class Battle {

    public enum Side {
        PLAYER, CPU, NONE;

        public Side other() {
            return this == PLAYER ? CPU : this == CPU ? PLAYER : NONE;
        }
    }

    /**
     * The outcome of a single resolved round.
     *
     * @param playerValue   the number the player's card actually fought with
     * @param cpuValue      the number the other card actually fought with
     * @param playerAbility the player's card's ability had a hand in this round
     * @param cpuAbility    the other card's ability did
     * @param playerItem    the item the player used this round, or null
     * @param cpuItem       the item the other side used this round, or null
     * @param spoils        extra cards taken from the loser, over the one played
     * @param kept          the loser kept the card they lost with
     */
    public record RoundResult(int round, Side chooser, Stat stat,
                              MobCard playerCard, MobCard cpuCard, Side winner,
                              int playerValue, int cpuValue,
                              boolean playerAbility, boolean cpuAbility,
                              BattleItem playerItem, BattleItem cpuItem,
                              int spoils, boolean kept) {

        /** A round with nothing but the two numbers in it. */
        public RoundResult(int round, Side chooser, Stat stat,
                           MobCard playerCard, MobCard cpuCard, Side winner) {
            this(round, chooser, stat, playerCard, cpuCard, winner,
                    playerCard.stat(stat), cpuCard.stat(stat), false, false, null, null, 0, false);
        }
    }

    public static final int MAX_ROUNDS = 500;

    /**
     * Cards each side holds when a game starts — against the CPU, in a duel,
     * in a draft and on a campaign mission alike. Six keeps a game to a dozen
     * or so rounds, long enough for a comeback and short enough to play
     * another.
     */
    public static final int HAND_SIZE = 6;

    /**
     * Rounds before a game is called on cards held. A take-all game can swing
     * back and forth for a long time; with this, a six-card game is over in
     * ten rounds — eight on average — and whoever holds more cards wins. Level
     * on cards at the limit plays on in sudden death: the next round anybody
     * wins settles it.
     */
    public static final int ROUND_LIMIT = 10;

    /** One seat at the table: its cards, what it is holding, what it has armed. */
    private static final class Seat {
        final Deque<MobCard> deck = new ArrayDeque<>();
        final Set<BattleItem> items = EnumSet.allOf(BattleItem.class);
        /** The undead that have already come back once. */
        final Set<String> risen = new HashSet<>();
        /** The aquatic cards that have already slipped away with the pick once. */
        final Set<String> slipped = new HashSet<>();
        /** Used on the coming round; cleared when it resolves. */
        BattleItem armed;
        /** What a Supply win promised the next card. */
        int carried;
    }

    private final Seat player = new Seat();
    private final Seat cpu = new Seat();
    private final List<MobCard> pot = new ArrayList<>();
    /** Every round played, oldest first — the record the end-of-game summary reads. */
    private final List<RoundResult> history = new ArrayList<>();
    private final RandomGenerator random;
    private Difficulty difficulty = Difficulty.NORMAL;
    /** Campaign missions can hand the opponent a memory for the deck. */
    private boolean cardCounting = false;
    private boolean abilities = true;
    private Side turn = Side.PLAYER;
    private int round = 0;
    private boolean finished = false;
    private Side winner = Side.NONE;
    private int roundLimit = ROUND_LIMIT;
    private boolean onTime = false;
    /** Who won the coin flip that settled the most recent drawn round. */
    private Side lastCoin = Side.NONE;

    public Battle(int deckSize, RandomGenerator random) {
        this.random = random;
        deckSize = Math.max(4, Math.min(deckSize, MobCards.ALL.size()));
        if (deckSize % 2 != 0) deckSize--;
        List<MobCard> deck = MobCards.shuffledDeck(deckSize, random);
        for (int i = 0; i < deck.size(); i++) {
            (i < deck.size() / 2 ? player : cpu).deck.addLast(deck.get(i));
        }
    }

    /**
     * Deal explicit hands to each side (used for deck-builder battles and
     * deck-vs-deck duels). Both hands are shuffled; if one side is empty it
     * is filled with a random hand matching the other's size.
     */
    public Battle(List<MobCard> playerHand, List<MobCard> cpuHand, RandomGenerator random) {
        this.random = random;
        List<MobCard> p = new ArrayList<>(playerHand);
        List<MobCard> c = new ArrayList<>(cpuHand);
        int size = Math.max(2, Math.max(p.size(), c.size()));
        if (p.isEmpty()) p = MobCards.shuffledDeck(size, random);
        if (c.isEmpty()) c = MobCards.shuffledDeck(size, random);
        Collections.shuffle(p, java.util.Random.from(random));
        Collections.shuffle(c, java.util.Random.from(random));
        player.deck.addAll(p);
        cpu.deck.addAll(c);
    }

    // --- the rules in force -------------------------------------------------

    /** Switch card abilities off for the plain game, or back on. */
    public void setAbilities(boolean on) {
        this.abilities = on;
    }

    public boolean abilities() {
        return abilities;
    }

    /** What a side brings. An empty set plays the game without items. */
    public void setItems(Side side, Set<BattleItem> items) {
        Seat seat = seat(side);
        seat.items.clear();
        seat.items.addAll(items);
    }

    /** Who picks first. A game starts with the player unless told otherwise. */
    public void setFirstTurn(Side side) {
        if (round == 0 && side != Side.NONE) {
            this.turn = side;
        }
    }

    public void setDifficulty(Difficulty difficulty) {
        if (difficulty != null) this.difficulty = difficulty;
    }

    public Difficulty getDifficulty() {
        return difficulty;
    }

    /**
     * Give the opponent a card counter. A campaign mission is one fixed deck
     * split between both sides, so an opponent with perfect memory genuinely
     * knows what is still in your half — this is inference the situation really
     * supports, not a peek at hidden information it could never deduce.
     */
    public void setCardCounting(boolean counting) {
        this.cardCounting = counting;
    }

    // --- the state of play --------------------------------------------------

    private Seat seat(Side side) {
        return side == Side.PLAYER ? player : cpu;
    }

    public boolean isFinished() {
        return finished;
    }

    public Side getWinner() {
        return winner;
    }

    public Side getTurn() {
        return turn;
    }

    /**
     * The side that won the coin flip settling the last round, or {@link
     * Side#NONE} if that round was not a draw. Reset at the start of every
     * round, so it always describes the round just played.
     */
    public Side lastCoin() {
        return lastCoin;
    }

    public int getRound() {
        return round;
    }

    /** The round limit in force, or 0 for a game played until one side has every card. */
    public int roundLimit() {
        return roundLimit;
    }

    public void setRoundLimit(int limit) {
        this.roundLimit = Math.max(0, limit);
    }

    /** Past the limit with the cards level: the next decisive round ends it. */
    public boolean suddenDeath() {
        return !finished && roundLimit > 0 && round >= roundLimit;
    }

    /** The game ended at the round limit, on cards held, rather than by a clean sweep. */
    public boolean decidedOnTime() {
        return onTime;
    }

    public int playerCardCount() {
        return player.deck.size();
    }

    public int cpuCardCount() {
        return cpu.deck.size();
    }

    public int potCount() {
        return pot.size();
    }

    /** The player's current top card (never null while the game runs). */
    public MobCard playerTopCard() {
        return player.deck.peekFirst();
    }

    /** The CPU/opponent's current top card (used to prompt a human opponent). */
    public MobCard cpuTopCard() {
        return cpu.deck.peekFirst();
    }

    public MobCard topCard(Side side) {
        return seat(side).deck.peekFirst();
    }

    /**
     * The player's cards in the order they will be played, top card first.
     * Won cards join at the bottom, so this is also the order a hand grows in.
     */
    public List<MobCard> playerHand() {
        return List.copyOf(player.deck);
    }

    /** The opponent's cards in play order — for the side that owns them only. */
    public List<MobCard> cpuHand() {
        return List.copyOf(cpu.deck);
    }

    /** Every round played so far, oldest first. */
    public List<RoundResult> history() {
        return Collections.unmodifiableList(history);
    }

    // --- items --------------------------------------------------------------

    /** The items a side still has. */
    public Set<BattleItem> items(Side side) {
        return Collections.unmodifiableSet(seat(side).items);
    }

    /** The item a side has used on the round about to be played, or null. */
    public BattleItem armed(Side side) {
        return seat(side).armed;
    }

    public boolean canUse(Side side, BattleItem item) {
        if (finished || item == null || side == Side.NONE) {
            return false;
        }
        Seat seat = seat(side);
        if (seat.armed != null || !seat.items.contains(item)) {
            return false;
        }
        return switch (item) {
            case SPYGLASS -> turn == side;        // there is nothing to choose on their pick
            case PEARL -> seat.deck.size() > 1;   // nobody to send in instead
            case TOTEM, TNT -> true;
        };
    }

    /** Use an item on the coming round. Returns false, changing nothing, if it cannot be. */
    public boolean useItem(Side side, BattleItem item) {
        if (!canUse(side, item)) {
            return false;
        }
        Seat seat = seat(side);
        seat.items.remove(item);
        seat.armed = item;
        if (item == BattleItem.PEARL) {
            seat.deck.addLast(seat.deck.pollFirst());
        }
        return true;
    }

    /** Whether a side can see the card it is facing. */
    public boolean spied(Side side) {
        return seat(side).armed == BattleItem.SPYGLASS;
    }

    // --- a round ------------------------------------------------------------

    /** The ability a card fights with against the one it faces, or null if it has none to use. */
    private Ability active(MobCard card, MobCard facing) {
        if (!abilities) {
            return null;
        }
        Ability mine = Ability.of(card);
        return mine != Ability.DREAD && Ability.of(facing) == Ability.DREAD ? null : mine;
    }

    /**
     * What a side's top card would add to any stat this round, given who picks
     * — leaving out the card it faces, which that side cannot see. This is the
     * number a player is shown on their own card before the reveal.
     */
    public int knownBonus(Side side) {
        Seat seat = seat(side);
        MobCard top = seat.deck.peekFirst();
        return seat.carried + (abilities && top != null
                ? ownBonus(side, top, Ability.of(top), turn) : 0);
    }

    private int ownBonus(Side side, MobCard card, Ability ability, Side chooser) {
        if (ability == null) {
            return 0;
        }
        return switch (ability) {
            case HERD -> {
                int herd = -1; // the card itself is in the hand it is counted from
                for (MobCard c : seat(side).deck) {
                    if (c.category() == Category.FARM) herd++;
                }
                yield Math.max(0, Math.min(Ability.HERD_MAX, herd));
            }
            case INSTINCT -> chooser == side ? 0 : Ability.INSTINCT_BONUS;
            case AMBUSH -> chooser == side ? Ability.AMBUSH_BONUS : 0;
            case BLINK -> Ability.BLINK_BONUS;
            default -> 0;
        };
    }

    /** A stat value with a bonus applied, whichever way round that stat reads. */
    public static int withBonus(Stat stat, int value, int bonus) {
        return Math.max(0, stat.lowerWins ? value - bonus : value + bonus);
    }

    /** Play one round with the stat picked by whoever holds the turn. */
    public RoundResult playRound(Stat stat) {
        if (finished) throw new IllegalStateException("battle is already finished");
        if (stat == null) throw new IllegalArgumentException("a stat must be chosen");

        Side chooser = turn;
        MobCard playerCard = player.deck.peekFirst();
        MobCard cpuCard = cpu.deck.peekFirst();
        Ability pa = active(playerCard, cpuCard);
        Ability ca = active(cpuCard, playerCard);

        int pBonus = ownBonus(Side.PLAYER, playerCard, pa, chooser);
        int cBonus = ownBonus(Side.CPU, cpuCard, ca, chooser);
        // an ability is credited with a round only when it did something in it
        boolean pFired = pBonus != 0 || dreads(playerCard, cpuCard);
        boolean cFired = cBonus != 0 || dreads(cpuCard, playerCard);
        if (ca == Ability.SCORCH) {
            pBonus -= Ability.SCORCH_PENALTY;
            cFired = true;
        }
        if (pa == Ability.SCORCH) {
            cBonus -= Ability.SCORCH_PENALTY;
            pFired = true;
        }
        int playerValue = withBonus(stat, playerCard.stat(stat), pBonus + player.carried);
        int cpuValue = withBonus(stat, cpuCard.stat(stat), cBonus + cpu.carried);

        player.deck.pollFirst();
        cpu.deck.pollFirst();
        player.carried = 0;
        cpu.carried = 0;
        BattleItem playerItem = player.armed;
        BattleItem cpuItem = cpu.armed;
        player.armed = null;
        cpu.armed = null;
        round++;
        lastCoin = Side.NONE; // only a drawn round sets this

        // Rarity is a "lower wins" stat, so compare direction-aware scores
        int diff = stat.score(playerValue) - stat.score(cpuValue);
        if (diff == 0 && (pa == Ability.BLINK) != (ca == Ability.BLINK)) {
            diff = pa == Ability.BLINK ? 1 : -1;
        }

        Side roundWinner;
        int spoils = 0;
        boolean kept = false;
        if (diff != 0) {
            roundWinner = diff > 0 ? Side.PLAYER : Side.CPU;
            boolean p = roundWinner == Side.PLAYER;
            Seat won = seat(roundWinner);
            Seat lost = seat(roundWinner.other());
            MobCard winCard = p ? playerCard : cpuCard;
            MobCard loseCard = p ? cpuCard : playerCard;
            Ability winAbility = p ? pa : ca;
            Ability loseAbility = p ? ca : pa;
            boolean winFired = false;
            boolean loseFired = false;

            won.deck.addLast(winCard);
            List<MobCard> stakes = new ArrayList<>(pot);
            pot.clear();
            if ((p ? cpuItem : playerItem) == BattleItem.TOTEM) {
                lost.deck.addLast(loseCard);
                kept = true;
            } else if (loseAbility == Ability.UNDYING && lost.risen.add(loseCard.id())) {
                lost.deck.addLast(loseCard);
                kept = true;
                loseFired = true;
            } else {
                won.deck.addLast(loseCard);
            }
            stakes.forEach(won.deck::addLast);

            int extra = (playerItem == BattleItem.TNT ? 1 : 0) + (cpuItem == BattleItem.TNT ? 1 : 0);
            // a card that was just saved is not then taken in the same breath
            int takeable = lost.deck.size() - (kept ? 1 : 0);
            if (winAbility == Ability.RAID) {
                winFired = takeable > extra;
                extra++;
            }
            while (extra-- > 0 && takeable-- > 0) {
                won.deck.addLast(lost.deck.pollFirst());
                spoils++;
            }
            if (winAbility == Ability.SUPPLY) {
                won.carried = Ability.SUPPLY_BONUS;
                winFired = true;
            }
            // the winner picks next, unless what they beat got away with the turn
            boolean slips = loseAbility == Ability.SLIPPERY && lost.slipped.add(loseCard.id());
            loseFired |= slips;
            pFired |= p ? winFired : loseFired;
            cFired |= p ? loseFired : winFired;
            turn = slips ? roundWinner.other() : roundWinner;
        } else {
            // Tie: both cards go to the pot and nobody has earned the next pick.
            // Letting the chooser simply go again quietly rewards whoever picked
            // the drawn stat, so the turn is settled on a straight coin flip —
            // an even chance for each side. lastCoin lets the UI show it.
            roundWinner = Side.NONE;
            pot.add(playerCard);
            pot.add(cpuCard);
            turn = random.nextBoolean() ? Side.PLAYER : Side.CPU;
            lastCoin = turn;
        }

        checkEnd();
        RoundResult result = new RoundResult(round, chooser, stat, playerCard, cpuCard, roundWinner,
                playerValue, cpuValue, pFired, cFired, playerItem, cpuItem, spoils, kept);
        history.add(result);
        return result;
    }

    private boolean dreads(MobCard card, MobCard facing) {
        return abilities && Ability.of(card) == Ability.DREAD && Ability.of(facing) != Ability.DREAD;
    }

    private void checkEnd() {
        boolean playerOut = player.deck.isEmpty();
        boolean cpuOut = cpu.deck.isEmpty();
        if (playerOut && cpuOut) {
            finished = true;
            winner = Side.NONE; // everything ended up in the pot: a draw
        } else if (playerOut) {
            finished = true;
            winner = Side.CPU;
        } else if (cpuOut) {
            finished = true;
            winner = Side.PLAYER;
        } else if (roundLimit > 0 && round >= roundLimit
                && player.deck.size() != cpu.deck.size()) {
            finished = true; // time: the bigger hand takes it
            onTime = true;
            winner = player.deck.size() > cpu.deck.size() ? Side.PLAYER : Side.CPU;
        } else if (round >= MAX_ROUNDS) {
            finished = true; // stalemate: call it on cards held
            winner = player.deck.size() > cpu.deck.size() ? Side.PLAYER
                    : cpu.deck.size() > player.deck.size() ? Side.CPU : Side.NONE;
        }
    }

    // --- the CPU ------------------------------------------------------------

    /** The stat the CPU will pick on its turn, according to the difficulty. */
    public Stat cpuChoice() {
        MobCard top = cpu.deck.peekFirst();
        if (top == null) return Stat.HEALTH;
        if (spied(Side.CPU)) {
            return bestAgainst(top, List.of(player.deck.peekFirst())).stat();
        }
        if (cardCounting) {
            return bestAgainst(top, player.deck).stat();
        }
        return switch (difficulty) {
            case EASY -> Stat.values()[random.nextInt(Stat.values().length)];
            case NORMAL -> top.bestStat();
            case HARD -> hardChoice(top);
        };
    }

    private record Plan(Stat stat, double odds) {
    }

    /**
     * The stat that beats the most of {@code field}, and how often it does.
     * Ties count as half, since a drawn round only sends both cards to the pot.
     */
    private Plan bestAgainst(MobCard top, Iterable<MobCard> field) {
        int bonus = knownBonus(Side.CPU);
        Stat best = Stat.HEALTH;
        double bestScore = -1;
        for (Stat s : Stat.values()) {
            int mine = s.score(withBonus(s, top.stat(s), bonus));
            double beats = 0;
            int n = 0;
            for (MobCard theirs : field) {
                int v = s.score(theirs.stat(s));
                if (mine > v) beats += 1;
                else if (mine == v) beats += 0.5;
                n++;
            }
            double score = n == 0 ? 0 : beats / n;
            if (score > bestScore) {
                bestScore = score;
                best = s;
            }
        }
        return new Plan(best, bestScore);
    }

    /** Lead with the stat that has the best odds of beating a random card, with a little bluff. */
    private Stat hardChoice(MobCard top) {
        int bonus = knownBonus(Side.CPU);
        Stat best = Stat.HEALTH;
        Stat second = Stat.HEALTH;
        double bestOdds = -1;
        double secondOdds = -1;
        for (Stat s : Stat.values()) {
            double odds = MobCards.winOdds(s, withBonus(s, top.stat(s), bonus));
            if (odds > bestOdds) {
                second = best;
                secondOdds = bestOdds;
                best = s;
                bestOdds = odds;
            } else if (odds > secondOdds) {
                second = s;
                secondOdds = odds;
            }
        }
        // if the runner-up is nearly as strong, occasionally bluff with it so a human can't read the CPU
        if (secondOdds >= 0 && bestOdds - secondOdds < 0.15 && random.nextDouble() < 0.25) {
            return second;
        }
        return best;
    }

    /** How good a card is to hold on this side's own pick, 0 to 1: its best stat's odds. */
    private static double attack(MobCard card, int bonus) {
        double best = 0;
        for (Stat s : Stat.values()) {
            best = Math.max(best, MobCards.winOdds(s, withBonus(s, card.stat(s), bonus)));
        }
        return best;
    }

    /** How good it is on theirs: the average of its stats, since any may be called. */
    private static double defence(MobCard card, int bonus) {
        double sum = 0;
        for (Stat s : Stat.values()) {
            sum += MobCards.winOdds(s, withBonus(s, card.stat(s), bonus));
        }
        return sum / Stat.values().length;
    }

    /**
     * Let the CPU decide whether to use an item on the coming round, and use
     * it. Called once as each round opens, so the player sees it happen.
     *
     * <p>Easy barely touches them. Normal plays the obvious ones: a totem on a
     * card it would hate to lose, TNT behind a strong pick. Hard also dodges
     * bad cards with a pearl and looks before it leaps.
     */
    public BattleItem cpuUseItem() {
        MobCard top = cpu.deck.peekFirst();
        if (finished || top == null || cpu.armed != null || cpu.items.isEmpty()) {
            return null;
        }
        boolean mine = turn == Side.CPU;
        double odds = mine
                ? (cardCounting ? bestAgainst(top, player.deck).odds() : attack(top, knownBonus(Side.CPU)))
                : defence(top, knownBonus(Side.CPU));
        BattleItem choice = null;
        if (difficulty == Difficulty.EASY) {
            if (random.nextInt(8) == 0) {
                choice = random.nextBoolean() ? BattleItem.TNT : BattleItem.TOTEM;
            }
        } else {
            boolean hard = difficulty == Difficulty.HARD;
            boolean late = roundLimit > 0 && round >= roundLimit - 3;
            if (hard && canUse(Side.CPU, BattleItem.PEARL) && odds < (mine ? 0.62 : 0.34)) {
                MobCard next = cpuHand().get(1);
                double nextOdds = mine ? attack(next, cpu.carried) : defence(next, cpu.carried);
                if (nextOdds > odds + 0.12) choice = BattleItem.PEARL;
            }
            if (choice == null && hard && mine && odds < 0.80 && random.nextInt(3) != 0
                    && canUse(Side.CPU, BattleItem.SPYGLASS)) {
                choice = BattleItem.SPYGLASS;
            }
            if (choice == null && canUse(Side.CPU, BattleItem.TNT)
                    && odds > (mine ? (late ? 0.78 : 0.86) : 0.72)) {
                choice = BattleItem.TNT;
            }
            if (choice == null && !mine && canUse(Side.CPU, BattleItem.TOTEM)
                    && attack(top, 0) > (late ? 0.70 : 0.82) && odds < 0.72) {
                choice = BattleItem.TOTEM;
            }
        }
        return choice != null && useItem(Side.CPU, choice) ? choice : null;
    }
}
