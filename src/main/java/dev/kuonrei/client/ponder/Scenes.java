package dev.kuonrei.client.ponder;

import dev.kuonrei.KuonReiMod;
import dev.kuonrei.ReiPig;
import dev.kuonrei.ReiPlushBlock;
import dev.kuonrei.SayoriContent;
import dev.kuonrei.YakumoSayori;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.element.ElementLink;
import net.createmod.ponder.api.element.EntityElement;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Scripted demonstrations only: never invoke real player interactions or server gameplay. */
final class Scenes {
    private static final BlockPos CENTER = new BlockPos(2, 1, 2);
    private static final Vec3 HEAD = new Vec3(2.5, 2.2, 2.5);
    private static final Vec3 LEFT = new Vec3(1, 1.9, 2.5);
    private static final Vec3 RIGHT = new Vec3(4, 1.9, 2.5);

    private static ItemStack item(String name) {
        return new ItemStack(BuiltInRegistries.ITEM.get(FieldGuide.id(name)));
    }

    private static Block block(String name) {
        return BuiltInRegistries.BLOCK.get(FieldGuide.id(name));
    }

    private static void start(SceneBuilder s, String id, String title) {
        s.title(id, title);
        s.configureBasePlate(0, 0, 5);
        s.showBasePlate();
        s.idle(16);
    }

    private static void place(SceneBuilder s, SceneBuildingUtil u, BlockPos pos, Block block) {
        s.world().setBlock(pos, block.defaultBlockState(), false);
        s.world().showSection(u.select().position(pos), Direction.DOWN);
        s.idle(16);
    }

    private static ElementLink<EntityElement> mob(SceneBuilder s, EntityType<? extends Mob> type, double x, double z) {
        return s.world().createEntity(level -> {
            Mob actor = type.create(level);
            actor.moveTo(x, 1, z, 35, 0);
            actor.setYHeadRot(35);
            actor.setYBodyRot(35);
            actor.setSilent(true);
            actor.setNoAi(true);
            actor.setNoGravity(true);
            return actor;
        });
    }

    private static void particles(SceneBuilder s, Vec3 at, ParticleOptions type) {
        s.effects().emitParticles(at, s.effects().simpleParticleEmitter(type, new Vec3(0, .04, 0)), .5f, 14);
    }

    private static void use(SceneBuilder s, Vec3 at, ItemStack stack) {
        var input = s.overlay().showControls(at, Pointing.DOWN, 45).rightClick();
        if (!stack.isEmpty()) input.withItem(stack);
    }

    private static void show(SceneBuilder s, Vec3 at, ItemStack stack) {
        s.overlay().showControls(at, Pointing.DOWN, 45).withItem(stack);
    }

    private static void note(SceneBuilder s, String text) {
        s.overlay().showText(85).text(text).independent(12).attachKeyFrame();
    }

    private static ElementLink<EntityElement> result(SceneBuilder s, Vec3 at, ItemStack stack) {
        return s.world().createItemEntity(at, new Vec3(-.025, .12, .065), stack);
    }

    private static void slide(SceneBuilder s, ElementLink<EntityElement> actor, Vec3 from, Vec3 to, int ticks) {
        for (int i = 1; i <= ticks; i++) {
            Vec3 next = from.lerp(to, (double) i / ticks);
            s.world().modifyEntity(actor, e -> e.setPos(next));
            s.idle(1);
        }
    }

    static void feeding(SceneBuilder s, SceneBuildingUtil u) {
        start(s, "feeding", "A picnic for Rei Pigs");
        mob(s, KuonReiMod.PIG.get(), 1.5, 2.5);
        mob(s, KuonReiMod.PIG.get(), 3.5, 2.5);
        note(s, "Feed two adults melon slices, cocoa beans or wheat seeds to breed them.");
        for (double x : new double[]{1.5, 3.5}) {
            Vec3 head = new Vec3(x, 2.2, 2.5);
            use(s, head, new ItemStack(Items.MELON_SLICE));
            s.idle(12);
            particles(s, head, ParticleTypes.HEART);
            s.idle(18);
        }
        var baby = mob(s, KuonReiMod.PIG.get(), 2.5, 1.4);
        s.world().modifyEntity(baby, e -> ((Mob) e).setBaby(true));
        s.idle(36);
        place(s, u, new BlockPos(3, 1, 4), Blocks.FURNACE);
        note(s, "Cook a Rei Pig fragment. Craft the cooked pork with bread and a carrot.");
        show(s, new Vec3(3.5, 2, 4.5), item("rei_pig_fragment"));
        s.idle(42);
        result(s, new Vec3(3.5, 2.2, 4.5), item("burger"));
        s.idle(54);
        note(s, "Hold a burger to attract the pigs. Listen as you put it away.");
        show(s, HEAD, item("burger"));
        slide(s, baby, new Vec3(2.5, 1, 1.4), new Vec3(2.5, 1, 2.5), 20);
        s.idle(76);
    }

    static void harvest(SceneBuilder s, SceneBuildingUtil u) {
        start(s, "harvest", "Collect beans without hurting a pig");
        var pig = mob(s, KuonReiMod.PIG.get(), 2.5, 2.5);
        note(s, "Stand within six blocks of an adult. Let it see your sword, but do not swing.");
        show(s, LEFT, new ItemStack(Items.IRON_SWORD));
        s.idle(20);
        s.world().modifyEntity(pig, e -> ((ReiPig) e).previewMood(ReiPig.Mood.SWEATING));
        slide(s, pig, new Vec3(2.5, 1, 2.5), new Vec3(2.9, 1, 2.5), 8);
        for (int i = 0; i < 4; i++) {
            particles(s, HEAD.add(.3, .1, 0), ParticleTypes.FALLING_WATER);
            s.idle(16);
        }
        note(s, "When the drops appear, clear both hands and pet the pig within five seconds.");
        use(s, HEAD, ItemStack.EMPTY);
        s.idle(20);
        s.world().modifyEntity(pig, e -> ((ReiPig) e).previewMood(ReiPig.Mood.HAPPY));
        particles(s, HEAD, ParticleTypes.HEART);
        result(s, HEAD, item("awkward_ball"));
        s.idle(45);
        s.world().modifyEntity(pig, e -> ((ReiPig) e).previewMood(ReiPig.Mood.NORMAL));
        s.idle(30);
        note(s, "You receive 1–2 beans. Each pig needs 120 seconds before you can collect more.");
        show(s, HEAD, new ItemStack(Items.CLOCK));
        s.idle(96);
    }

    static void launcher(SceneBuilder s, SceneBuildingUtil u) {
        start(s, "launcher", "Firing Rei beans");
        mob(s, EntityType.ZOMBIE, 4, 2.5);
        note(s, "Hold Use to fire every four ticks. The launcher takes beans from your off hand first.");
        use(s, LEFT, item("bean_launcher"));
        s.idle(14);
        for (int i = 0; i < 4; i++) {
            var shot = s.world().createItemEntity(LEFT, new Vec3(.68, 0, 0), item("awkward_ball"));
            s.idle(4);
            s.world().modifyEntity(shot, Entity::discard);
            particles(s, RIGHT, ParticleTypes.CRIT);
        }
        s.idle(66);
        note(s, "Craft four regular beans into one concentrated bean. Put it in your off hand.");
        show(s, LEFT, item("concentrated_bean"));
        s.idle(96);
        note(s, "A damaging hit with a concentrated bean inflicts Weakness II for six seconds.");
        use(s, LEFT, item("bean_launcher"));
        s.idle(15);
        var shot = s.world().createItemEntity(LEFT, new Vec3(.37, .12, 0), item("concentrated_bean"));
        s.idle(8);
        s.world().modifyEntity(shot, Entity::discard);
        particles(s, RIGHT, ParticleTypes.WITCH);
        s.idle(74);
    }

    static void brewing(SceneBuilder s, SceneBuildingUtil u) {
        start(s, "brewing", "Bean blocks and bottles");
        place(s, u, CENTER, block("bean_block"));
        note(s, "Pack nine beans into a block. Stepping on it briefly causes Weakness.");
        var zombie = mob(s, EntityType.ZOMBIE, 2.5, 2.5);
        s.world().modifyEntity(zombie, e -> e.moveTo(2.5, 2, 2.5));
        particles(s, HEAD, ParticleTypes.WITCH);
        s.idle(96);
        s.world().modifyEntity(zombie, Entity::discard);
        s.world().setBlock(CENTER, Blocks.CRAFTING_TABLE.defaultBlockState(), false);
        note(s, "Craft two beans with one empty glass bottle.");
        show(s, HEAD, new ItemStack(Items.GLASS_BOTTLE));
        s.idle(36);
        var bottle = result(s, HEAD, item("bean_bottle"));
        s.idle(60);
        s.world().modifyEntity(bottle, Entity::discard);
        s.world().setBlock(CENTER, Blocks.BREWING_STAND.defaultBlockState(), false);
        note(s, "Brew the bottled beans with water bottles to make Potions of Weakness.");
        show(s, HEAD, item("bean_bottle"));
        s.idle(40);
        particles(s, HEAD, ParticleTypes.WITCH);
        result(s, HEAD, PotionContents.createItemStack(Items.POTION, Potions.WEAKNESS));
        s.idle(56);
    }

    static void water(SceneBuilder s, SceneBuildingUtil u) {
        start(s, "water", "Drying and reusing jellyfish blocks");
        var pool = u.select().fromTo(1, 1, 1, 3, 1, 3);
        s.world().setBlocks(pool, Blocks.WATER.defaultBlockState(), false);
        s.world().showSection(pool, Direction.DOWN);
        var jelly = mob(s, KuonReiMod.JELLY.get(), 2.5, 2.5);
        s.idle(16);
        note(s, "Jellyfish drop Wet Jellyfish. Pack nine into a wet block and smelt it to dry it.");
        show(s, HEAD, item("wet_jellyfish"));
        s.idle(45);
        s.world().modifyEntity(jelly, Entity::discard);
        place(s, u, new BlockPos(4, 1, 4), Blocks.FURNACE);
        show(s, new Vec3(4.5, 2, 4.5), item("wet_jellyfish_block"));
        s.idle(38);
        note(s, "Place the dry block in water. It drains up to 24 connected water blocks within three steps.");
        use(s, HEAD, item("dry_jellyfish_block"));
        s.idle(24);
        s.world().setBlock(CENTER, block("dry_jellyfish_block").defaultBlockState(), false);
        s.idle(12);
        for (int d = 1; d <= 2; d++) {
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                if (Math.abs(x) + Math.abs(z) == d)
                    s.world().setBlock(CENTER.offset(x, 0, z), Blocks.AIR.defaultBlockState(), false);
            }
            s.idle(8);
        }
        s.world().setBlock(CENTER, block("wet_jellyfish_block").defaultBlockState(), false);
        s.effects().indicateSuccess(CENTER);
        s.idle(45);
        note(s, "Smelt the wet block again to reuse it, or unpack a dry block into nine Dried Jellyfish.");
        show(s, HEAD, item("wet_jellyfish_block"));
        s.idle(48);
        result(s, new Vec3(4.5, 2.2, 4.5), item("dry_jellyfish_block"));
        s.idle(48);
    }

    static void plush(SceneBuilder s, SceneBuildingUtil u) {
        start(s, "plush", "Dressing a Rei plush");
        place(s, u, CENTER, block("rei_plush"));
        note(s, "Use shears to remove the beret. Use the beret on the plush to put it back.");
        use(s, HEAD, new ItemStack(Items.SHEARS));
        s.idle(18);
        var plush = u.select().position(CENTER);
        s.world().modifyBlockEntityNBT(plush, ReiPlushBlock.PlushEntity.class, tag -> tag.putInt("Outfit", 1));
        var hat = result(s, HEAD, item("beret"));
        s.idle(32);
        use(s, HEAD, item("beret"));
        s.idle(14);
        s.world().modifyEntity(hat, Entity::discard);
        s.world().modifyBlockEntityNBT(plush, ReiPlushBlock.PlushEntity.class, tag -> tag.putInt("Outfit", 0));
        s.idle(34);
        note(s, "Use a book, melon slice or burger to change the pose. Repeat to clear it.");
        use(s, HEAD, new ItemStack(Items.BOOK));
        s.idle(16);
        s.world().modifyBlockEntityNBT(plush, ReiPlushBlock.PlushEntity.class, tag -> tag.putInt("Outfit", 6));
        s.idle(80);
        note(s, "Try dye for a new color, or pet the plush with an empty hand.");
        use(s, HEAD, new ItemStack(Items.PINK_DYE));
        s.idle(16);
        s.world().modifyBlockEntityNBT(plush, ReiPlushBlock.PlushEntity.class, tag -> tag.putInt("Outfit", 62));
        s.idle(34);
        use(s, HEAD, ItemStack.EMPTY);
        particles(s, HEAD, ParticleTypes.HEART);
        s.idle(48);
    }

    static void stockings(SceneBuilder s, SceneBuildingUtil u) {
        start(s, "stockings", "Landing a stomp");
        s.scaleSceneView(.78f);
        var wearer = s.world().createEntity(level -> {
            ArmorStand stand = new ArmorStand(level, 1.5, 1, 2.5);
            stand.setNoGravity(true);
            stand.setItemSlot(EquipmentSlot.FEET, item("rei_stockings"));
            return stand;
        });
        mob(s, EntityType.ZOMBIE, 3.5, 2.5);
        note(s, "Wear the stockings on dry ground to weaken nearby enemies every five seconds.");
        show(s, LEFT, item("rei_stockings"));
        s.idle(28);
        particles(s, RIGHT, ParticleTypes.WITCH);
        s.idle(68);
        note(s, "Fall at least four blocks and sneak as you land. You still take fall damage!");
        Vec3 top = new Vec3(1.5, 5, 2.5);
        s.world().modifyEntity(wearer, e -> e.moveTo(top));
        s.idle(28);
        s.overlay().showControls(LEFT, Pointing.DOWN, 45).whileSneaking();
        slide(s, wearer, top, top.add(0, -4, 0), 12);
        particles(s, LEFT, ParticleTypes.CLOUD);
        particles(s, RIGHT, ParticleTypes.CRIT);
        s.idle(56);
    }

    static void meter(SceneBuilder s, SceneBuildingUtil u) {
        start(s, "meter", "Reading the rangefinder");
        mob(s, KuonReiMod.PIG.get(), 4, 2.5);
        note(s, "Hold the rangefinder in either hand for the direction and distance to the nearest loaded Rei Pig.");
        show(s, LEFT, item("rei_meter"));
        s.overlay().showLine(PonderPalette.GREEN, LEFT, RIGHT, 80);
        s.idle(96);
        note(s, "Use it for an immediate reading, or aim at Sayori to check her current state.");
        mob(s, SayoriContent.SAYORI.get(), 1.5, 2.5);
        use(s, LEFT, item("rei_meter"));
        s.idle(96);
    }

    static void writing(SceneBuilder s, SceneBuildingUtil u) {
        start(s, "writing", "Befriending Yakumo Sayori");
        var sayori = mob(s, SayoriContent.SAYORI.get(), 2.5, 2.5);
        note(s, "Feed wild Sayori cookies to tame her. You get a Junior Badge on success.");
        use(s, HEAD, new ItemStack(Items.COOKIE));
        s.idle(30);
        particles(s, HEAD, ParticleTypes.HEART);
        var reward = result(s, HEAD, item("yakumo_shashili_junior_badge"));
        s.idle(66);
        s.world().modifyEntity(reward, Entity::discard);
        note(s, "Give her one sheet of paper for a manuscript. Wait ten seconds before the next sheet.");
        use(s, HEAD, new ItemStack(Items.PAPER));
        s.idle(32);
        s.world().modifyEntity(sayori, e -> ((YakumoSayori) e).previewPose(YakumoSayori.State.REST));
        var paper = result(s, HEAD, item("yakumo_shashili_manuscript"));
        s.idle(64);
        s.world().modifyEntity(paper, Entity::discard);
        note(s, "As her owner, offer a completely blank Book and Quill. She finishes writing in ten seconds.");
        use(s, HEAD, new ItemStack(Items.WRITABLE_BOOK));
        s.idle(24);
        s.world().modifyEntity(sayori, e -> ((YakumoSayori) e).previewPose(YakumoSayori.State.WRITING));
        s.idle(54);
        particles(s, HEAD, ParticleTypes.ENCHANT);
        s.world().modifyEntity(sayori, e -> ((YakumoSayori) e).previewPose(YakumoSayori.State.PATROL));
        result(s, HEAD, new ItemStack(Items.WRITTEN_BOOK));
        s.idle(44);
    }

    static void badge(SceneBuilder s, SceneBuildingUtil u) {
        start(s, "badge", "Using Sayori’s badges");
        mob(s, SayoriContent.SAYORI.get(), 1, 2.5);
        note(s, "Use either badge on your Sayori to switch between staying and following.");
        use(s, LEFT, item("yakumo_shashili_junior_badge"));
        s.idle(96);
        place(s, u, CENTER, Blocks.CRAFTING_TABLE);
        note(s, "Upgrade the Junior Badge with two manuscripts, four amethyst shards and two gold ingots.");
        show(s, HEAD, item("yakumo_shashili_manuscript"));
        s.idle(42);
        result(s, HEAD, item("yakumo_shashili_badge"));
        s.idle(54);
        mob(s, EntityType.ZOMBIE, 4, 2.5);
        note(s, "Use the upgraded badge on a nearby enemy to slow and weaken it. Cooldown: 45 seconds.");
        use(s, RIGHT, item("yakumo_shashili_badge"));
        s.idle(20);
        particles(s, RIGHT, ParticleTypes.WITCH);
        s.idle(76);
    }

    static void plant(SceneBuilder s, SceneBuildingUtil u) {
        start(s, "plant", "Growing muskmelons");
        s.world().setBlock(CENTER.below(),Blocks.FARMLAND.defaultBlockState(),false);
        note(s, "Plant seeds on farmland. Keep an adjacent patch of dirt or grass clear.");
        use(s,HEAD,item("muskmelon_seeds"));
        place(s,u,CENTER,block("muskmelon_stem"));
        show(s,LEFT,new ItemStack(Items.BONE_MEAL));
        for(int i=1;i<=7;i++){
            s.world().setBlock(CENTER,block("muskmelon_stem").defaultBlockState()
                .setValue(net.minecraft.world.level.block.StemBlock.AGE,i),false);
            s.idle(9);
        }
        note(s, "The stem stays behind after harvest. Turn a slice into seeds or feed it to a Rei Pig.");
        s.world().setBlock(CENTER,block("attached_muskmelon_stem").defaultBlockState()
            .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,Direction.EAST),false);
        place(s,u,CENTER.east(),block("muskmelon"));
        s.idle(30);
        s.world().setBlock(CENTER.east(),Blocks.AIR.defaultBlockState(),false);
        s.world().setBlock(CENTER,block("muskmelon_stem").defaultBlockState().setValue(net.minecraft.world.level.block.StemBlock.AGE,7),false);
        result(s,RIGHT,item("muskmelon_slice"));s.idle(54);
    }

    static void mutation(SceneBuilder s, SceneBuildingUtil u) {
        start(s, "mutation", "A curious melon");
        place(s,u,CENTER,block("muskmelon"));
        note(s, "Use a regular Rei bean on a whole muskmelon. Each try costs one bean and has a one in four chance.");
        use(s,HEAD,item("awkward_ball"));s.idle(48);
        s.world().setBlock(CENTER,block("haji_melon").defaultBlockState()
            .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,Direction.SOUTH),false);
        particles(s,HEAD,ParticleTypes.HAPPY_VILLAGER);s.idle(48);
        note(s, "Craft a hood to reduce the distance at which Rei Pigs notice weapons, or make a fireproof slush.");
        show(s,LEFT,item("haji_hood"));s.idle(46);show(s,RIGHT,item("haji_slush"));s.idle(50);
    }

    static void soda(SceneBuilder s, SceneBuildingUtil u) {
        start(s, "soda", "Making melon soda");
        place(s,u,CENTER,Blocks.CRAFTING_TABLE);
        note(s, "Combine two muskmelon slices, sugar and a glass bottle to make melon soda.");
        show(s,LEFT,item("muskmelon_slice"));show(s,RIGHT,new ItemStack(Items.SUGAR));s.idle(48);
        show(s,HEAD,new ItemStack(Items.GLASS_BOTTLE));s.idle(48);
        note(s, "Drink it for thirty seconds of Speed, or share it with an injured Sayori.");
        var actor=mob(s,SayoriContent.SAYORI.get(),1,2.5);
        use(s,LEFT,item("muskmelon_soda"));s.idle(28);particles(s,LEFT,ParticleTypes.HEART);s.idle(68);
        note(s, "For a pie use two slices, two wheat, sugar and an egg. Try glow berries for a different drink.");
        show(s,HEAD,item("muskmelon_pie"));s.idle(46);show(s,RIGHT,item("rei_melon_drink"));s.idle(50);
    }

    // Registry IDs only: no Create classes in descriptors or in the shared structure.
    private static Block machine(String name) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", name));
    }

    static void kitchen(SceneBuilder s, SceneBuildingUtil u) {
        start(s, "kitchen", "Pressing and mixing with Create");
        s.scaleSceneView(.85f);
        place(s, u, CENTER, machine("depot"));
        place(s, u, CENTER.above(2), machine("mechanical_press"));
        note(s, "Power a Mechanical Press above a Depot to turn Wet Jellyfish into Dried Jellyfish.");
        var wet = s.world().createItemEntity(HEAD, Vec3.ZERO, item("wet_jellyfish"));
        s.idle(36);
        s.world().modifyEntity(wet, Entity::discard);
        particles(s, HEAD, ParticleTypes.CLOUD);
        var dry = result(s, HEAD, item("dried_jellyfish_head"));
        s.idle(60);
        s.world().modifyEntity(dry, Entity::discard);
        s.world().setBlock(CENTER, machine("basin").defaultBlockState(), false);
        s.world().setBlock(CENTER.above(2), machine("mechanical_mixer").defaultBlockState(), false);
        note(s, "Mix Wet Jellyfish, kelp, a carrot, a bowl and 250 mB of water in a Basin for salad.");
        show(s, HEAD, item("wet_jellyfish"));
        s.idle(40);
        var salad = result(s, HEAD, item("jellyfish_salad"));
        s.idle(56);
        s.world().modifyEntity(salad, Entity::discard);
        s.world().setBlock(CENTER.below(), machine("blaze_burner").defaultBlockState(), false);
        note(s, "For soup, heat the Basin and mix a Rei Pig fragment, potato, carrot, bowl and 250 mB of water.");
        show(s, HEAD, item("rei_pig_fragment"));
        s.idle(36);
        particles(s, HEAD, ParticleTypes.CLOUD);
        result(s, HEAD, item("pao_pig_soup"));
        s.idle(60);
    }
}
