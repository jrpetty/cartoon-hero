package com.jrpetty.aztecabyss.worldgen;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** The murals, a block to the letter. Written by {@code tools/art/murals.py}; change them there. */
final class MuralArt {

    static final int SIZE = 48;

    private MuralArt() {
    }

    /** The block a letter stands for, or null where the bare wall shows. */
    static Block block(char letter) {
        return switch (letter) {
            case 'a' -> Blocks.BLACK_CONCRETE;
            case 'b' -> Blocks.NETHER_WART_BLOCK;
            case 'c' -> Blocks.REDSTONE_BLOCK;
            case 'd' -> Blocks.RED_CONCRETE;
            case 'e' -> Blocks.HONEYCOMB_BLOCK;
            case 'f' -> Blocks.END_STONE_BRICKS;
            case 'g' -> Blocks.YELLOW_CONCRETE;
            case 'h' -> Blocks.SMOOTH_QUARTZ;
            case 'i' -> Blocks.ORANGE_CONCRETE;
            case 'j' -> Blocks.PACKED_ICE;
            case 'k' -> Blocks.LIGHT_BLUE_CONCRETE;
            case 'l' -> Blocks.LAPIS_BLOCK;
            case 'm' -> Blocks.GOLD_BLOCK;
            case 'n' -> Blocks.BLUE_TERRACOTTA;
            case 'o' -> Blocks.RAW_GOLD_BLOCK;
            case 'p' -> Blocks.ORANGE_TERRACOTTA;
            case 'q' -> Blocks.SNOW_BLOCK;
            case 'r' -> Blocks.SANDSTONE;
            case 's' -> Blocks.MUD_BRICKS;
            case 't' -> Blocks.DARK_PRISMARINE;
            case 'u' -> Blocks.EMERALD_BLOCK;
            case 'v' -> Blocks.LIME_CONCRETE;
            case 'w' -> Blocks.GREEN_CONCRETE;
            case 'x' -> Blocks.YELLOW_TERRACOTTA;
            case 'y' -> Blocks.COPPER_BLOCK;
            case 'z' -> Blocks.RED_NETHER_BRICKS;
            case 'A' -> Blocks.WHITE_TERRACOTTA;
            case 'B' -> Blocks.RED_TERRACOTTA;
            case 'C' -> Blocks.PINK_TERRACOTTA;
            case 'D' -> Blocks.AMETHYST_BLOCK;
            case 'E' -> Blocks.BROWN_CONCRETE;
            case 'F' -> Blocks.PURPLE_CONCRETE;
            case 'G' -> Blocks.BLUE_CONCRETE;
            case 'H' -> Blocks.GRAY_CONCRETE;
            case 'I' -> Blocks.DIAMOND_BLOCK;
            case 'J' -> Blocks.CYAN_CONCRETE;
            case 'K' -> Blocks.WARPED_WART_BLOCK;
            default -> null;
        };
    }

    static final String[] SUN = {
            "................................................",
            "................................................",
            "...............a................a...............",
            "..............aba..............aba..............",
            "..............abba............abba..............",
            "..............abbca....aa....acbba..............",
            "..............acccca..adda..acccca..............",
            "..............accceeaaaddaaaeeccca..............",
            "..............aceeeffgggffgggeeeca..............",
            "..........a...aeeggffgggffgggffeea...a..........",
            ".........adaa.afgggbbbbbbbbbbfggga.aada.........",
            "..........addagffbbbggggggggbbbggfadda..........",
            "..........adcgggbbgffffffffffgbbfffcda..........",
            "...........afgbbgffffffffffffffgbbgga...........",
            "...aaaaaaaaffbbgffffffffffffffffgbbggaaaaaaaa...",
            "..abbbcceeggfbgfccccccffffccccccfgbgffeeccbbba..",
            "...abccceeeebefcccccccffffcccccccfebfeeecccba...",
            "....acceefebbffffffffffffffffffffffbbeeeecca....",
            ".....aceeffbefffaaaaaaffffaaaaaafffebeeeeca.....",
            "......aeeebbffffaahhhaeeeeahhhaaffffbbffea......",
            ".......aeebeffffaahccaeeeeacchaaffffebffa.......",
            ".......aeebeggggaahccaeeeeacchaaggggebeea.......",
            "......aaffbeggggaaaaaaeeeeaaaaaaggggebeeaa......",
            ".....adcffbffffgggggggeeeegggggggffffbeecda.....",
            ".....adceebffffgggggggeeeegggggggffffbffcda.....",
            "......aaccbffffggggggccccccggggggffffbffaa......",
            ".......accbffffggggggccccccggggggffffbcca.......",
            ".......affbcggggggggggggggggggggggggcbcca.......",
            "......aeffbbgggggghhhhhhhhhhhhggggggbbccea......",
            ".....aceeccbceeeeeahaaiiiiaahaeeeeecbffeeca.....",
            "....acceeccbbeeeeeaaaaiiiiaaaaeeeeebbcfeecca....",
            "...abcceeecfbceeeeaaaaiiiiaaaaeeeecbcceeeccba...",
            "..abbccceeffcbceeeaaaaccccaaaaeeecbfcceecccbba..",
            "...aaaaaaaaccbbceeeeeecccceeeeeecbbffaaaaaaaa...",
            "...........accbbceeeeecccceeeeecbbcfa...........",
            "..........accfffbbbeeeddddeeebbbbbbcca..........",
            "..........adcafbbbbbbbddddbbbbbffbacda..........",
            ".........adaa.abbbfbbbddddbbbbbbfa.aada.........",
            "..........a...aeeffbbbffbbbffbbeea...a..........",
            "..............aeeeebbbffbbbffeeeea..............",
            "..............aceeeeaaaccaaaeeeeca..............",
            "..............acccea..adda..aeccca..............",
            "..............accca....aa....accca..............",
            "..............abba............abba..............",
            "..............aba..............aba..............",
            "...............a................a...............",
            "................................................",
            "................................................"
    };

    static final String[] STORM = {
            ".............aajjjhahhhhahhhhhjjjaa.............",
            "...........aajjahhhjjjjjajjjahhhhajaa...........",
            "..........ajjhhajjjjajjjajjjajjjhhhjja..........",
            ".........aakhhkkakkkakkkakkkakkkakhhkka.........",
            "........akhahkkkakkkakkkakkkkkkkkkkhhaka........",
            ".......akhhkakkkkkkkkkkkakkakkkakkkkahhka.......",
            "......aahhkkkakkkakkkkkkakkakkkkkkkakkhhka......",
            ".....allallllllllllllallllllllalllallllhaa......",
            ".....alhhallllalllallalllllllllllllllllahla.....",
            "....alhhllallllalllllalllllllallllllllalhhla....",
            "....alhmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmhlla...",
            "...anaammmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmhha....",
            "...anhnooooooooooooooooooooooooooooooooooahna...",
            "..anhhnppppppppppppppppppppppppppppppppppnhhna..",
            "...aaaaaajjjjaaaaaaajjjjjjjjaaaaaaajjjjaaaaaa...",
            "........ajjjaqqqqqqqajqqqqjaqqqqqqqajjja........",
            "........akkaqqqqlqqqqaqqqqaqqqqlqqqqakka........",
            "........akaqqqlllllqqqqqqqqqqlllllqqqaka........",
            "........akaqqlhhhhhlqqqqqqqqlhhhhhlqqaka........",
            "........aaqqlhhhahhhlqqqqqqlhhhahhhlqqaa........",
            "........aaqqlhhaaahhlqjjjjqlhhaaahhlqqaa........",
            "........aaqqlhhaaahhlqjjjjqlhhaaahhlqqaa........",
            "........aaqqlhhhahhhlqjjjjqlhhhahhhlqqaa........",
            "........akaqqlhhhhhlqqjjjjqqlhhhhhlqqaka........",
            "........akaqqqlllllqqqkkkkqqqlllllqqqaka........",
            "........almmmmqqlqqqqakkkkaqqqqlqqmmmmla........",
            "........ammaammqqqqqalkkkklaqqqqqmmaamma........",
            "........ammaammaaaaallkkkkllaaaaammaamma........",
            "........aooaaooooooooooooooooooooooaaooa........",
            "......aaaooooooooooooooooooooooooooooooaaa......",
            ".....arrrlpppppppppppppppppppppppppppplrrra.....",
            ".....arrraapphhhphhhphhhhhhphhhphhhppaarrra.....",
            "....aarrraallhhhlhhhlhhhhhhlhhhlhhhllaarrraa....",
            "...arraaa.annrrrnhhhnhhhhhhnhhhnrrrnna.aaarra...",
            "...arra...annnrnnrrrnrrrrrrnrrrnnrnnna...arra...",
            "...arraaa..aaaraaaraarrrrrraaraaaraaa..aaarra...",
            "....aarrra...asa.ara.araara.ara.asa...arrraa....",
            ".....arrra...asa.ara.araara.ara.asa...arrra.....",
            "....aarrra....a..asa.araara.asa..a....arrraa....",
            "...ajjaaa........asa.asaasa.asa........aaajja...",
            "...ajja...........a..asaasa..a...........ajja...",
            "...ajjaaa............asaasa............aaajja...",
            "....aajjja............a..a............ajjjaa....",
            "......aaa..............................aaa......",
            "................................................",
            "................................................",
            "................................................",
            "................................................"
    };

    static final String[] WIND = {
            "................................................",
            "................................................",
            ".....................a........a.................",
            "....................ama......ata................",
            ".............a......amma.....ama................",
            "............ata.....atta....amma................",
            "............amma....atta....atta......a.........",
            ".............atta...atta...atta......ata........",
            ".............atta...atttaa.atta.....ama.........",
            "......a......attta.aauuuadattta....atma.........",
            ".....ataa.....atttadauuuadauuuaa..atta..........",
            "......amma....atuuadauuuacauuuadaattta..........",
            ".......attaa..auuuuccuuuccuuuudaautta...........",
            ".......attttaadauuuccuvvccuuuacauuua......aa....",
            "........atttuadmmuuvccvvccvvvccmmuua....aamma...",
            ".........attuuammmmffffffffffmmmmuada.aattma....",
            ".........aauuuummmmmmffffffmmmmmmacdaatttta.....",
            "..aaaa..adaauuuffpppppffffpppppffccauuttta......",
            ".ammttaaaaddcuuffffpppffffpppffffcuuuutaa.......",
            "..aattttttaccccffftttpffffptttfffvuuuuaa........",
            "....aatttuuucccftttfffffffffftttfvuuuadda.......",
            "......attuuuuvctaaaaavvvvvvaaaaatvcccdaaaaaaaaa.",
            ".......aaauuuvvvamamatvvvvtamamavicccuuttttttmma",
            "......addddcccivamamavvvvvvamamavicuuuuttttttaa.",
            "....aaaaaaccccivaaaaavvvvvvaaaaavvvuuuutttaaa...",
            "aaaatttttuuuccitvvvvvvvvvvvvvvvvticccuaaaa......",
            "tmtttttttuuuuvvvvvvvttvvvvttvvvvvicccdddda......",
            "aaaatttttuuucccvvvtttvvvvvvtttvvvccccuaaaa......",
            "....aaaaaadccccutttuuuuuuuuuutttuvuuuuutttaaa...",
            "......addddcccctuuuuuuuuuuuuuuuutccuuutttttttaa.",
            ".......aaauuuuuuuuuuttuuuuttuuuuucccdutttttttmma",
            "..........aaaaauuutttuuuuuutttuuuaaaaaaaaaaaaaa.",
            "..............autttuuuuuuuuuutttua..............",
            "...............auuuuuaauuaauuuuua...............",
            "...............auuuutaauuaatuuuua...............",
            "................atttttttttttttta................",
            "................atttttttttttttta................",
            "................athhhtttttthhhta................",
            ".................ahhhaaaaaahhha.................",
            ".................aaraaaccaaaraa.................",
            "..................artttcctttra..................",
            "..................araaaccaaara..................",
            "..................asa.acca.asa..................",
            "..................asaaccccaasa..................",
            "...................aaccaaccaa...................",
            "...................acca..acca...................",
            "..................acca....acca..................",
            "...................aa......aa..................."
    };

    static final String[] RENEWAL = {
            "................................................",
            "................................................",
            ".......................aa.......................",
            ".........aaa..........awwa..........aaa.........",
            "........ammxa.....a...awwa...a.....ammxa........",
            ".......ammxmma...awa..awwa..awa...ammxmma.......",
            ".......amxmmxa...awa..awwa..awa...amxmmxa.......",
            "......amxmmxmma..awfaavwwvaafwa..amxmmxmma......",
            "......axmmxmmxa.afwfaavwwvaafwfa.axmmxmmxa......",
            "......aooxooxowaavwwvavwwvavwwvaawooxooxoa......",
            "......aoxooxoowvavvwvvvwwvvvwvvavwoxooxooa......",
            "......axooxooxwwvvvwvvvwwvvvwvvvwwxooxooxa......",
            "......aooxooxovwvvvwvvvwwvvvwvvvwvooxooxoa......",
            "......aoxmmmmmmmmmmmmmmmmmmmmmmmmmmmmmmooa......",
            "......axxmmmdddmmmdddmmmdddmmmdddmmmdddxxa......",
            "......axxpppdddpppdddpppdddpppdddpppdddxxa......",
            ".......axppppppppppppppppppppppppppppppxa.......",
            ".......axxxxxayyyyyyyyyyyyyyyyyyyyaxxxxxa.......",
            "........axxxayzzzzyyyyyyyyyyyyzzzzyaxxxa........",
            ".........aaaayzzzzzzzyyyyyyzzzzzzzyaaaa.........",
            "...........ayyyyyyyyzyyyyyyzyyyyyyyya...........",
            "...........ayyyyyyyyyyAAAAyyyyyyyyyya...........",
            "..........ayyyyaaaaayyAAAAyyaaaaayyyya..........",
            "..........aBBBaaaaaaaBAAAABaaaaaaaBBBa..........",
            ".........aBBBaaBBBBBaaAAAAaaBBBBBaaBBBa.........",
            ".........aBBBaBBBBBBBaAAAAaBBBBBBBaBBBa.........",
            ".......aaaBBBBBBBBBBBByyyyBBBBBBBBBBBBaaa.......",
            "......ammmBBBBBBBBBBBByyyyBBBBBBBBBBBBmmma......",
            ".....ammmmmBBAABBBBBBByyyyBBBBBBBAABBmmmmma.....",
            ".....ammmmmzzAABBBBBBByyyyBBBBBBBAAzzmmmmma.....",
            ".....apppppzzAABBBBBBByyyyBBBBBBBAAzzpppppa.....",
            "......apppBzzAABBBBBBBBBBBBBBBBBBAAzzBpppa......",
            ".......aaadzzAAddddddCCCCCCddddddAAzzdaaa.......",
            "..........azzAAdddCCCCCCCCCCCCdddAAzza..........",
            "..........azzAAddCCCaaaaaaaaCCCddAAzza..........",
            "...........azAAddCCaaaaaaaaaaCCddAAza...........",
            "...........adAAddddaaAAAAAAaaddddAAda...........",
            "............aAAdddddaaaaaaaadddddAAa............",
            "............aAAddddddddddddddddddAAa............",
            ".............adddddddddddddddddddda.............",
            "..............adddddddddddddddddda..............",
            "...............azzzzzzzzzzzzzzzza...............",
            "................aazzzzzzzzzzzzaa................",
            "..................aazzzzzzzzaa..................",
            "....................aaaaaaaa....................",
            "................................................",
            "................................................",
            "................................................"
    };

    static final String[] NIGHT = {
            "......aDa............................aDa........",
            "......aDa............................aDDa.......",
            "......aDDa............................aDDa......",
            ".......aDDa...........................aDDa......",
            "........aDDaa.........................aDDa......",
            ".........aDDDa........................aDDa......",
            "..........aDDDa......................aDDDa......",
            "...........aDDDa....................aDDDa.......",
            "............aDDDa.................aaDDDa........",
            "............aDDDDa...............aDDDDa.........",
            "............aDDqDa.aaaaaaaaaa...aqDDaa..........",
            "............aDDqDaafffffddfffaaaqDDDa...........",
            "...........aDDqDaddfffffddfffffqqDDa............",
            "..........aDDqqfffddfEEEEEEfffddfDDa............",
            ".........aDDDfffffEEfnnnnnnfEEddfffa............",
            "........aFFFddffEfnnnnnnnnnnnnfEffffa...........",
            ".......aFFFfddEEnnnnnnnnnnnnnnnnEEffda..........",
            ".......aFFfffEfnnnnnnnnnnnnnnnnnnfEddda.........",
            "......aFFFffEfnnnnnnnnnnnnnnnnnnnnfEdfa.........",
            "......aFFfffEnnnnnnnnnnnnnnnnnnnnnnEfffa........",
            ".......addoEnnnnnnnnnnnnnnnnnnnnnnnnEoooa.......",
            ".......addEnnnnnnnnnnnnnnnnnnnnnnnnnnEooa.......",
            "......aoooEnFnnnnnnnnnnnnnnnnnnnnnnnnEddda......",
            "......aooEnnFFnnnnnaaaaaaaaaannnnnnnnnEdda......",
            "......aooEaaFFFaaaaqqqqaaqqqqaaaaaaaaaEooa......",
            "......aooEaaFFFaaqqqqqqaaqqqqqqaaaaaaaEooa......",
            "......aooEaaaFFaqqqqqqqaaqqqqqqqaaaaaaEooa......",
            ".....adddoaaaaaDDDDDDDDaaDDDDDDDDaaaaaooooa.....",
            ".....adddoaaaaaDDDDDDDaaaaDDDDDDDaaaaaoddda.....",
            ".....axxxxaaaaaFFFFFFFFaaFFFFFFFFaaaaaxddda.....",
            "......axxEaaaaaaFFFFFFFaaFFFFFFFaaaaaaExxa......",
            "......axxEaaaaaaaFFFFFFaaFFFFFFaaaaaaaExxa......",
            "......axxEaaaaaaaaaGGGGaaGGGGaaaaaaaaaExxa......",
            "......addEaaaaaaaaaaaaaaaaaaaaaaaaaaaaExxa......",
            "......adddEaaaaaaaaaaFFFaaaaaaaaaaaaaExxxa......",
            ".......axxEaaaaaaaaaaFFFFaaaaaaaaaaaaEdda.......",
            ".......axxxEaaaaaaaaaaFFFaaaaaaaaaaaExdda.......",
            "........aEEEEaaaaaaaaaaFFFaaaaaaaaaEEEEa........",
            ".........aEdEEaaaaaaaaaaFFFaaaaaaaEEEEa.........",
            ".........adddEEaaaaaaaaaaFFFaaaaaEEEEEa.........",
            "..........adEEEEaaaaaaaaaaFFFaaaEEddEa..........",
            "...........aEEEEEEaaaaaaaaaaaaEEEEdda...........",
            "............aEEEdooooooooooooooEEEEa............",
            ".............aaEdooooooooooooooEEaa.............",
            "...............aaEEEEEEEEEEEEEEaa...............",
            "................aEEEEEEEEEEEEEEa................",
            ".................aaaaaaaaaaaaaa.................",
            "................................................"
    };

    static final String[] DEATH = {
            "....................aHa.........................",
            "....................aHa........a................",
            "....................aIa.......aHa...............",
            "...........a........aIIa.....aIIa...............",
            "..........aHa.......aHHa.....aIIa...............",
            "...........aIa......aHHa....aHHHa...............",
            "...........aIIa.....aoooa..aHHHa................",
            "...........aHHHa....aHHHa..aoooa.......a........",
            "............aHHoa...aHHHa.aHHHHa.....aaIa.......",
            "............aHooHa..aHHHaaaHHHHa...aaHIIa.......",
            ".............aHHHHaahhhhhhhhHHa...aHHHHa........",
            "....aaa......aHHHHhhhhhhhhhhhhaa.aHoHHa.........",
            "...aHHIaaa....aHhhhhhhhhhhhshhhhaHHHoa..........",
            "....aIIHHHaaa.ahhhhhhhhhhhhshhhhhHHHHa..........",
            ".....aaHHooHHahhhhhhhhhhhhhhshhhhhHHa...........",
            ".......aHoHHHhhhhhhhhhhhhhhhshhhhhha............",
            "........aoHHJhhhhhhhhhhhhhhhhshhhhha.aaaaaaaa...",
            ".........aaHrrrrrrrrrrrrrrrrrrrrrrrraHHoHHIIHa..",
            "...........arrrrraaarrrrrrrraaarrrrrJHHoHHHIa...",
            "...........arrrraaaaaarrrraaaaaarrrrJHHoHHaa....",
            ".....aaaaaarrrraaaaaaarrrraaaaaaarrrrHHaaaa.....",
            "....ayyyyyJrrrraaIIIaaarraaaIIIaarrrrayyyyya....",
            "...ayymmmyyrrrraaIqqIaarraaIqqIaarrrryymmmyya...",
            "..ayymmmmmyyrrraaIIIaaarraaaIIIaarrryymmmmmyya..",
            "..aymmaaammyrrraaaaaaarrrraaaaaaarrrymmaaammya..",
            "..aymmaaammyrrrraaaaaarrrraaaaaarrrrymmaaammya..",
            "..aymmaaammyarrrraaarrraarrraaarrrraymmaaammya..",
            "..ayymmmmmyyarrrrrrrrrraarrrrrrrrrrayymmmmmyya..",
            "...ayymmmyya.arrrrrrrrraarrrrrrrrra.ayymmmyya...",
            "....ayyyyya..arrrrrrrraaaarrrrrrrra..ayyyyya....",
            ".....aaaaa...arrrrrrrraaaarrrrrrrra...aaaaa.....",
            ".............assssssssssssssssssssa.............",
            ".............asaaaaaaaaaaaaaaaaaasa.............",
            ".............ashahahahahhahahahahsa.............",
            ".............asrararararrararararsa.............",
            "..............arararararrarararara..............",
            "..............aaaaaaaaaaaaaaaaaaaa..............",
            "..............arararararrarararara..............",
            "..............arararararrarararara..............",
            "..............asasasasassasasasasa..............",
            "...............assssssssssssssssa...............",
            "............aaaaaaaaaaaaaaaaaaaaaaaa............",
            "...........ammmmmmmmmmmmmmmmmmmmmmmma...........",
            "...........aKKmmKKmmKKmmKKmmKKmmKKmma...........",
            "...........aKKppKKppKKppKKppKKppKKppa...........",
            "...........appppppppppppppppppppppppa...........",
            "............aaaaaaaaaaaaaaaaaaaaaaaa............",
            "................................................"
    };

    static final String[] FIFTH_SUN = {
            "................................................",
            "..................aaaaaaaaaaaa..................",
            "...............aaacccmmmcccmmmaaa...............",
            ".............aammccccmaaaacmmmmccaa.............",
            "...........aacmmmaaaabbaabbaaaacccmaa...........",
            "..........accccaabbbbbbaabbbbbbaammmma..........",
            "........aamccaabbbbbbbammabbbbbbbaammcaa........",
            ".......aammmabbbIIIbbbammabbbIIIbbbacccaa.......",
            "......aammaabbbbIIIbbammmmabbIIIbbbbaacmaa......",
            "......accaabbbbbbIIbbammmmabbIIbbbbbbaamma......",
            ".....accaaaaaabbbbbbamaaaamabbbbbbaaaaaamma.....",
            "....ammcabammmaaabbaaaeaahaaabbaaammmabamcca....",
            "....ammabbammmmmmaahaeeaahhaeaammmmmmabbacca....",
            "...ammabbbammmmaahhhaeeehhhaeeeaammmmabbbacca...",
            "...acmabbbbammaaaahhaeeehhhaeeaaaammabbbbacma...",
            "..accabbbbbamaaeeahhaaaaaaaaeeahhaamabbbbbamma..",
            "..accabIIbbamaaeeeaaeeeeeeeeaahhhaamabbIIbamma..",
            "..amabbIIIbbahaaeaaeemmmmmmeeaahaaeabbIIIbbaca..",
            ".ammabbIIIbbahhhaaeemccccccmeeaaeeeabbIIIbbacca.",
            ".ammabbbbbbahhhhaeemccceecccmeeaeeeeabbbbbbacca.",
            ".ammabbbbbaaaaaaeemaaammmmaaameeaaaaaabbbbbacca.",
            ".accbbbbaamaeeeaemmahammmmahammeahhhamaabbbbmma.",
            ".acabbaammaeeeeaemmaaameemaaammeahhhhammaabbama.",
            ".acaaammmmaaaeeaemmmmmmeemmmmmmeahhaaammmmaaama.",
            ".amaaammmmaaahhaememmmccccmmmemeaeeaaammmmaaaca.",
            ".amabbaammahhhhaemmmaaaaaaaammmeaeeeeammaabbaca.",
            ".ammbbbbaamahhhaemmmahaccahammmeaeeeamaabbbbcca.",
            ".accabbbbbaaaaaaeemmaaaccaaammeeaaaaaabbbbbamma.",
            ".accabbbbbbaeeeeaeemmmaccammmeeahhhhabbbbbbamma.",
            ".accabbIIIbbaeeeaaeemmaccammeeaahhhabbIIIbbamma.",
            "..acabbIIIbbaeaahaaeemmaammeeaaeaahabbIIIbbama..",
            "..ammabIIbbamaahhhaaeeeeeeeeaaeeeaamabbIIbacca..",
            "..ammabbbbbamaahhaeeaaaaaaaahhaeeaamabbbbbacca..",
            "...amcabbbbammaaaaeeahhheeeahhaaaammabbbbamca...",
            "...accabbbammmmaaeeeahhheeeahhhaammmmabbbamma...",
            "....accabbammmmmmaaeahhaaeeahaammmmmmabbamma....",
            "....accmabammmaaabbaaahaaeaaabbaaammmabacmma....",
            ".....ammaaaaaabbbbbbamaaaamabbbbbbaaaaaacca.....",
            "......ammaabbbbbbIIbbammmmabbIIbbbbbbaacca......",
            "......aamcaabbbbIIIbbammmmabbIIIbbbbaammaa......",
            ".......aacccabbbIIIbbbammabbbIIIbbbammmaa.......",
            "........aacmmaabbbbbbbammabbbbbbbaaccmaa........",
            "..........ammmmaabbbbbbaabbbbbbaacccca..........",
            "...........aamcccaaaabbaabbaaaammmcaa...........",
            ".............aaccmmmmcaaaamccccmmaa.............",
            "...............aaammmcccmmmcccaaa...............",
            "..................aaaaaaaaaaaa..................",
            "................................................"
    };
}
