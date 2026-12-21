package dev.kuonrei;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ServerLevelAccessor;

public final class ReiPig extends Pig {
    private static final TagKey<Block> GROUND = TagKey.create(Registries.BLOCK,
        ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, "rei_pig_spawnable_on"));
    private static final TagKey<Block> NETHER_GROUND = TagKey.create(Registries.BLOCK,
        ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, "rei_pig_nether_spawnable_on"));
    private static final TagKey<Block> END_GROUND = TagKey.create(Registries.BLOCK,
        ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, "rei_pig_end_spawnable_on"));

    static boolean canSpawnAt(ServerLevelAccessor world, BlockPos pos, MobSpawnType reason) {
        if (!world.getFluidState(pos).isEmpty()) return false;
        var dimension = world.getLevel().dimension();
        var ground = world.getBlockState(pos.below());
        if (dimension == Level.NETHER) return ground.is(NETHER_GROUND);
        if (dimension == Level.END) return ground.is(END_GROUND);
        return dimension == Level.OVERWORLD && ground.is(GROUND)
            && (MobSpawnType.ignoresLightRequirements(reason) || isBrightEnoughToSpawn(world, pos));
    }

    @Override public boolean checkSpawnRules(LevelAccessor world, MobSpawnType reason) {
        // PathfinderMob also rejects dark positions via walk-target scoring. Avoid that
        // second light gate only for natural spawns on valid Nether / End terrain.
        if ((reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION)
                && world instanceof ServerLevelAccessor server) {
            var dimension = server.getLevel().dimension();
            if (dimension == Level.NETHER || dimension == Level.END)
                return canSpawnAt(server, blockPosition(), reason);
        }
        return super.checkSpawnRules(world, reason);
    }
    private static final TagKey<Item> FOOD = TagKey.create(Registries.ITEM,
        ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, "rei_pig_food"));
    @Override public boolean isFood(ItemStack stack){return stack.is(FOOD);}
    @Override protected void usePlayerItem(Player player, InteractionHand hand, ItemStack stack) {
        boolean burger = stack.is(KuonReiMod.BURGER.get());
        super.usePlayerItem(player, hand, stack);
        if (burger && level() instanceof ServerLevel world && world.getGameTime() >= nextBurgerQuote) {
            nextBurgerQuote = world.getGameTime() + 100;
            quietUntil = Math.max(quietUntil, nextBurgerQuote);
            BurgerItem.playQuote(this);
        }
    }
    private long nextBurgerQuote;
    @Override protected void registerGoals(){
        super.registerGoals();
        // Pig hardcodes its temptation items independently of isFood().
        goalSelector.removeAllGoals(TemptGoal.class::isInstance);
        goalSelector.addGoal(4,new TemptGoal(this,1.2D,this::isFood,false));
    }
    private int danceTicks,petCooldown;
    private static final byte DANCE=71;
    public ReiPig(EntityType<? extends ReiPig> type,Level level){super(type,level);}
    private long quietUntil;
    @Override public int getAmbientSoundInterval(){return 20 * 25;}
    @Override protected SoundEvent getAmbientSound(){return KuonReiMod.PIG_AMBIENT.get();}

    @Override public void playAmbientSound(){
        if (!(level() instanceof ServerLevel world) || isSilent() || hurtTime > 0 || dancing()) return;
        long now = world.getGameTime();
        if (now < quietUntil || !world.hasNearbyAlivePlayer(getX(), getY(), getZ(), 16)) return;
        // Keep the original voice pitch and the vanilla friendly-creature category.
        // Nearby pigs share a short pause so a crowded pen doesn't talk over itself.
        var nearby = world.getEntitiesOfClass(ReiPig.class, getBoundingBox().inflate(16));
        for (ReiPig pig : nearby) pig.quietUntil = now + 12 * 20;
        playSound(getAmbientSound(), .72f, 1.0f);
    }
    @Override protected SoundEvent getHurtSound(DamageSource damage){return KuonReiMod.PIG_HURT.get();}
    @Override protected SoundEvent getDeathSound(){return KuonReiMod.PIG_DEATH.get();}
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override public boolean isSaddleable(){return false;}
    @Override public ReiPig getBreedOffspring(ServerLevel level,AgeableMob mate){return KuonReiMod.PIG.get().create(level);}
    public boolean dancing(){return danceTicks>0;}
    @Override public void handleEntityEvent(byte event){
        if(event==DANCE)danceTicks=60; else super.handleEntityEvent(event);
    }
    private void dance(ServerLevel world){
        danceTicks=60;
        world.broadcastEntityEvent(this,DANCE);
        world.sendParticles(ParticleTypes.NOTE,getX(),getY()+1.45,getZ(),4,.3,.08,.3,.5);
    }
    @Override public void tick(){
        super.tick();
        if(petCooldown>0)petCooldown--;
        if(danceTicks>0)danceTicks--;
        if(level() instanceof ServerLevel world && (tickCount+getId())%60==0 && !dancing() && !isNoAi()
            && !world.getEntitiesOfClass(Zombie.class,getBoundingBox().inflate(6),z->z.isAlive() && distanceToSqr(z)<=36 && hasLineOfSight(z)).isEmpty()) dance(world);
    }
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand){
        if(KuonReiMod.reserveCarryGesture(player)) return InteractionResult.PASS;
        if(hand==InteractionHand.MAIN_HAND && player.getItemInHand(hand).isEmpty() && player.getOffhandItem().isEmpty()){
            if(level() instanceof ServerLevel world && petCooldown==0){
                petCooldown=60; dance(world);
                player.displayClientMessage(Component.translatable("message.kuonreicraft.pet."+random.nextInt(4)),true);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(player,hand);
    }
}
