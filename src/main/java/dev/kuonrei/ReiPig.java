package dev.kuonrei;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.time.LocalDate;
import java.time.ZoneId;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.minecraft.core.particles.ParticleTypes;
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
import net.minecraft.world.level.entity.EntityTypeTest;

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
        super.usePlayerItem(player, hand, stack);
        if(level() instanceof ServerLevel server)happy(server);
    }
    // A pig shared by several players speaks once and finishes when the last holder leaves.
    private final java.util.Set<java.util.UUID> chorusHolders = new java.util.HashSet<>();
    private static final byte ASK=72, END=73, STOP=74;
    private byte burgerCue;
    void joinChorus(java.util.UUID holder){
        if(chorusHolders.add(holder) && chorusHolders.size()==1){
            quietUntil=Math.max(quietUntil,level().getGameTime()+100);
            level().broadcastEntityEvent(this,ASK);
        }
    }
    void leaveChorus(java.util.UUID holder, boolean ending){
        if(!chorusHolders.remove(holder) || !chorusHolders.isEmpty() || isRemoved() || !isAlive())return;
        if(ending)quietUntil=Math.max(quietUntil,level().getGameTime()+60);
        level().broadcastEntityEvent(this,ending?END:STOP);
    }
    public int takeBurgerCue(){
        int cue=burgerCue;burgerCue=0;
        return cue==ASK?1:cue==END?2:cue==STOP?3:0;
    }
    public enum Mood { NORMAL, HAPPY, SWEATING, HURT, HUNGRY, ANGRY, SLEEPING, COLD, DANCING, SCARED, SURPRISED }
    private static final Mood[] MOODS = Mood.values();
    private static final EntityDataAccessor<Byte> EXPRESSION = SynchedEntityData.defineId(ReiPig.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> EXTRAS = SynchedEntityData.defineId(ReiPig.class,EntityDataSerializers.BYTE);
    private static final ZoneId CHINA=ZoneId.of("Asia/Shanghai");
    private static final ResourceLocation POT=ResourceLocation.fromNamespaceAndPath("kaleidoscope_cookery","stockpot");
    private static final ResourceLocation BELT=ResourceLocation.fromNamespaceAndPath("create","belt");
    private static final boolean COOKERY=ModList.get().isLoaded("kaleidoscope_cookery");
    private static final boolean CREATE=ModList.get().isLoaded("create");
    private static final EntityTypeTest<Entity, ServerPlayer> PLAYERS=EntityTypeTest.forClass(ServerPlayer.class);
    private static final EntityTypeTest<Entity, Zombie> ZOMBIES=EntityTypeTest.forClass(Zombie.class);
    private static final int BEAN_COOLDOWN=120*20, SWEAT_WINDOW=5*20;
    private static final String BEAN_READY_AT="KuonReiBeanReadyAt";
    private static long checkedMinute=Long.MIN_VALUE;
    private static boolean holiday;
    private int happyUntil, hurtUntil, surprisedUntil, angerUntil, nextShot, nextReaction, nextColdLine;
    private long beanReadyAt, sweatUntil;
    private boolean hungry, armed, chilly, baited;
    private Vec3 danger, pot;
    private ServerPlayer culprit;

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(EXPRESSION,(byte)0);
        builder.define(EXTRAS,(byte)0);
    }
    /** Preview actors only: never mutate a server-side animal from a tutorial. */
    public void previewMood(Mood preview) {
        if (level().isClientSide && isNoAi()) entityData.set(EXPRESSION, (byte)preview.ordinal());
    }
    public Mood mood(){return MOODS[entityData.get(EXPRESSION)];}
    public boolean onBelt(){return (entityData.get(EXTRAS)&1)!=0;}
    public boolean birthday(){return (entityData.get(EXTRAS)&2)!=0;}
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);
        if(beanReadyAt>0)tag.putLong(BEAN_READY_AT,beanReadyAt);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);
        beanReadyAt=tag.getLong(BEAN_READY_AT);
        sweatUntil=0;
    }
    private boolean canWorkUpSweat(long now){
        return !isBaby() && !isNoAi() && now>=beanReadyAt;
    }
    private boolean harvestableSweat(long now){
        return isAlive() && canWorkUpSweat(now) && now<sweatUntil
            && danger==null && !retaliating() && tickCount>=hurtUntil && tickCount>=surprisedUntil;
    }
    private static boolean isBirthday(){
        long minute=System.currentTimeMillis()/60000;
        if(minute!=checkedMinute){
            checkedMinute=minute;
            LocalDate date=LocalDate.now(CHINA);
            holiday=date.getMonthValue()==12 && date.getDayOfMonth()==18;
        }
        return holiday;
    }
    private void happy(ServerLevel world){
        happyUntil=tickCount+45;
        world.sendParticles(ParticleTypes.HEART,getX(),getY()+getBbHeight()+.15,getZ(),3,.23,.09,.23,0);
        updateExpression();
    }
    private void react(SoundEvent line){
        if(isSilent() || tickCount<nextReaction || !(level() instanceof ServerLevel world))return;
        for(ReiPig other:world.getEntitiesOfClass(ReiPig.class,getBoundingBox().inflate(12))){
            other.nextReaction=other.tickCount+120;
            other.quietUntil=Math.max(other.quietUntil,world.getGameTime()+100);
        }
        playSound(line,.72f,1f);
    }
    void witnessedKill(ServerPlayer killer){
        culprit=killer; angerUntil=tickCount+120; nextShot=tickCount+15+random.nextInt(12);
        updateExpression();
    }
    void surprised(){surprisedUntil=tickCount+60;updateExpression();}
    void awkwardDeath(){react(KuonReiMod.EMBARRASSED.get());}
    private boolean retaliating(){
        return culprit!=null && tickCount<angerUntil && culprit.level()==level() && culprit.isAlive()
            && !culprit.isCreative() && !culprit.isSpectator() && !isAlliedTo(culprit)
            && distanceToSqr(culprit)<20*20 && level().getDifficulty()!=Difficulty.PEACEFUL;
    }
    private boolean resting(){
        return level().dimension()==Level.OVERWORLD && level().isNight() && onGround() && !onBelt()
            && !isPassenger() && !isVehicle() && !isLeashed() && !isInWaterOrBubble() && !isInLava() && !isOnFire()
            && !isInLove() && !baited && !armed && tickCount>=happyUntil && tickCount>=hurtUntil
            && !dancing() && tickCount>=surprisedUntil && !retaliating() && danger==null;
    }
    private void updateExpression(){
        Mood previous=mood();
        Mood current;
        if(tickCount<hurtUntil)current=Mood.HURT;
        else if(danger!=null)current=Mood.SCARED;
        else if(retaliating())current=Mood.ANGRY;
        else if(tickCount<surprisedUntil)current=Mood.SURPRISED;
        else if(tickCount<happyUntil)current=Mood.HAPPY;
        else if(harvestableSweat(level().getGameTime()))current=Mood.SWEATING;
        else if(dancing())current=Mood.DANCING;
        else if(hungry)current=Mood.HUNGRY;
        else if(armed)current=Mood.SWEATING;
        else if(resting())current=Mood.SLEEPING;
        else if(chilly)current=Mood.COLD;
        else current=Mood.NORMAL;
        if(current==previous)return;
        entityData.set(EXPRESSION,(byte)current.ordinal());
        if(current==Mood.COLD && !isNoAi() && tickCount>=nextColdLine){
            nextColdLine=tickCount+1200;
            react(KuonReiMod.COLD.get());
        }
        if(current==Mood.SCARED)react(KuonReiMod.SCARED.get());
    }
    private boolean onConveyor(ServerLevel world){
        if(!CREATE)return false;
        BlockPos pos=blockPosition();
        return BuiltInRegistries.BLOCK.getKey(world.getBlockState(pos).getBlock()).equals(BELT)
            || BuiltInRegistries.BLOCK.getKey(world.getBlockState(pos.below()).getBlock()).equals(BELT);
    }
    // Only inspect block entities in the loaded chunks intersecting the five-block radius.
    private Vec3 closestPot(ServerLevel world){
        int x=getBlockX(),z=getBlockZ();double best=25;Vec3 found=null;
        for(int cx=(x-5)>>4;cx<=((x+5)>>4);cx++)for(int cz=(z-5)>>4;cz<=((z+5)>>4);cz++){
            var chunk=world.getChunkSource().getChunkNow(cx,cz);
            if(chunk==null)continue;
            for(BlockPos pos:NearbyProps.positions(chunk,world.getGameTime())){
                double distance=pos.distToCenterSqr(position());
                if(distance<best && BuiltInRegistries.BLOCK.getKey(chunk.getBlockState(pos).getBlock()).equals(POT)){
                    best=distance;found=Vec3.atCenterOf(pos);
                }
            }
        }
        return found;
    }
    private static boolean holdsWeapon(ServerPlayer player){
        return player.isHolding(s->s.is(ItemTags.SWORDS)||s.is(ItemTags.AXES)
            || s.is(Items.BOW)||s.is(Items.CROSSBOW)||s.is(Items.TRIDENT)||s.is(Items.MACE)
            || s.is(BeanContent.BEAN_LAUNCHER.get()));
    }
    private void sense(ServerLevel world,List<ServerPlayer> nearby,int cycle){
        hungry=armed=baited=false;
        if(nearby.isEmpty()){
            danger=pot=null;chilly=false;updateExpression();return;
        }
        long now=world.getGameTime();
        boolean lookForThreat=canWorkUpSweat(now);
        Vec3 soup=null;
        double soupDistance=Double.POSITIVE_INFINITY;
        for(ServerPlayer p:nearby){
            double distance=distanceToSqr(p);
            if(distance>100)continue;
            if(distance<soupDistance && p.isHolding(KuonReiMod.SOUP.get())){
                soup=p.position();soupDistance=distance;
            }
            if(p.isHolding(BurgerItem::isBurger))hungry=true;
            if(p.isHolding(this::isFood))baited=true;
            if(distance<36 && (!armed || lookForThreat) && holdsWeapon(p)){
                armed=true;
                if(lookForThreat && !p.isFakePlayer() && hasLineOfSight(p)){
                    // Leave time to put away the weapon before petting.
                    sweatUntil=now+SWEAT_WINDOW;
                    lookForThreat=false;
                }
            }
        }
        if(COOKERY && cycle%40==0)pot=closestPot(world);
        if(pot!=null){
            BlockPos pos=BlockPos.containing(pot);
            if(distanceToSqr(pot)>25 || !world.hasChunkAt(pos)
                || !BuiltInRegistries.BLOCK.getKey(world.getBlockState(pos).getBlock()).equals(POT))pot=null;
        }
        danger=soup!=null?soup:pot;
        chilly=world.getBiome(blockPosition()).value().coldEnoughToSnow(blockPosition());
        updateExpression();
        if(harvestableSweat(now)){
            world.sendParticles(ParticleTypes.FALLING_WATER,getX(),getY()+getBbHeight()+.12,getZ(),
                7,.27,.1,.27,.01);
        }else if(cycle%20==0 && (mood()==Mood.HUNGRY || mood()==Mood.SWEATING)){
            world.sendParticles(mood()==Mood.HUNGRY?ParticleTypes.FALLING_WATER:ParticleTypes.SPLASH,
                getX(),getY()+getBbHeight()*.8,getZ(),2,.22,.10,.22,.01);
        }
    }
    @Override public boolean hurt(DamageSource source,float amount){
        boolean tookDamage=super.hurt(source,amount);
        if(tookDamage && level() instanceof ServerLevel && isAlive()){
            hurtUntil=tickCount+38;updateExpression();
        }
        return tookDamage;
    }
    private final class ReactGoal extends Goal {
        private int repath;
        ReactGoal(){setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse(){return danger!=null || retaliating() || resting();}
        @Override public boolean canContinueToUse(){return canUse();}
        @Override public boolean requiresUpdateEveryTick(){return true;}
        @Override public void start(){repath=0;getNavigation().stop();}
        @Override public void stop(){getNavigation().stop();}
        @Override public void tick(){
            if(danger!=null){
                if(tickCount>=repath){
                    repath=tickCount+16;
                    Vec3 away=DefaultRandomPos.getPosAway(ReiPig.this,10,4,danger);
                    if(away!=null)getNavigation().moveTo(away.x,away.y,away.z,1.32);
                }
                return;
            }
            if(!retaliating()){getNavigation().stop();return;}
            getLookControl().setLookAt(culprit,30,30);
            double distance=distanceToSqr(culprit);
            if(distance>25 && tickCount>=repath){repath=tickCount+12;getNavigation().moveTo(culprit,1.12);}
            if(distance<=25)getNavigation().stop();
            if(tickCount<nextShot || distance>144 || !hasLineOfSight(culprit))return;
            nextShot=tickCount+50;
            var bean=new AwkwardBall(level(),ReiPig.this);
            bean.setPos(getX(),getEyeY(),getZ());
            bean.shoot(culprit.getX()-getX(),culprit.getY(.55)-getEyeY()+Math.sqrt(distance)*.12,
                culprit.getZ()-getZ(),1.3f,4f);
            if(level().addFreshEntity(bean))playSound(SoundEvents.SNOWBALL_THROW,.38f,1f);
        }
    }
    @Override protected void registerGoals(){
        super.registerGoals();
        // Pig hardcodes its temptation items independently of isFood().
        goalSelector.removeAllGoals(TemptGoal.class::isInstance);
        goalSelector.addGoal(2,new ReactGoal());
        goalSelector.addGoal(4,new TemptGoal(this,1.2D,this::isFood,false));
    }
    private int danceTicks,petCooldown;
    private static final byte DANCE=71;
    public ReiPig(EntityType<? extends ReiPig> type,Level level){super(type,level);}
    private long quietUntil;
    private YakumoSayori partyGuest;
    private int partyUntil;
    void faceGuest(YakumoSayori guest) {
        partyGuest=guest;
        partyUntil=tickCount+50;
    }
    @Override public int getAmbientSoundInterval(){return 20 * 25;}
    @Override protected SoundEvent getAmbientSound(){return KuonReiMod.PIG_AMBIENT.get();}

    @Override public void playAmbientSound(){
        if (!(level() instanceof ServerLevel world) || isSilent() || hurtTime > 0 || dancing() || mood()==Mood.SLEEPING || hungry || danger!=null || retaliating()) return;
        long now = world.getGameTime();
        if (now < quietUntil || world.players().isEmpty()) return;
        var listeners = new ArrayList<ServerPlayer>(1);
        world.getEntities(PLAYERS,getBoundingBox().inflate(16),
            p->p.isAlive() && !p.isSpectator() && distanceToSqr(p)<256,listeners,1);
        if (listeners.isEmpty()) return;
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
        if(event==DANCE)danceTicks=60;
        else if(event==ASK || event==END || event==STOP)burgerCue=event;
        else super.handleEntityEvent(event);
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
        if(!(level() instanceof ServerLevel world) || !isAlive())return;
        int cycle=tickCount+getId();
        if(tickCount==1 || cycle%(CREATE?5:200)==0){
            byte bits=(byte)((onConveyor(world)?1:0)|(isBirthday()?2:0));
            if(bits!=entityData.get(EXTRAS))entityData.set(EXTRAS,bits);
        }
        if(culprit!=null && !retaliating())culprit=null;
        if(partyGuest!=null){
            if(tickCount>=partyUntil || !partyGuest.isAlive() || partyGuest.level()!=world)partyGuest=null;
            else if(!isNoAi() && !retaliating() && danger==null)lookAt(partyGuest,45,35);
        }
        if(isNoAi())return;
        if(cycle%10==0){
            // One indexed local player query serves all senses and dance witnesses.
            List<ServerPlayer> nearby=world.players().isEmpty()?List.of():world.getEntities(PLAYERS,
                getBoundingBox().inflate(32),p->p.isAlive() && !p.isSpectator() && distanceToSqr(p)<32*32);
            sense(world,nearby,cycle);
            if(!nearby.isEmpty() && cycle%60==0 && !dancing() && danger==null && !retaliating() && seesZombie(world)){
                dance(world);updateExpression();
                for(ServerPlayer p:nearby)if(distanceToSqr(p)<=16*16 && p.hasLineOfSight(this))ReiProgress.award(p,"dance");
            }
        }
    }
    private boolean seesZombie(ServerLevel world){
        var zombies=new ArrayList<Zombie>(1);
        world.getEntities(ZOMBIES,getBoundingBox().inflate(6),
            z->z.isAlive() && distanceToSqr(z)<=36 && hasLineOfSight(z),zombies,1);
        return !zombies.isEmpty();
    }
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand){
        if(KuonReiMod.reserveCarryGesture(player)) return InteractionResult.PASS;
        if(hand==InteractionHand.MAIN_HAND && player.getItemInHand(hand).isEmpty() && player.getOffhandItem().isEmpty()){
            if(level() instanceof ServerLevel world){
                long now=world.getGameTime();
                if(player instanceof ServerPlayer sp && !sp.isFakePlayer() && sp.isAlive()
                    && !sp.isSpectator() && harvestableSweat(now)){
                    // Spend the per-pig window before awarding, even if both players click together.
                    beanReadyAt=now+BEAN_COOLDOWN;
                    sweatUntil=0;
                    petCooldown=60;
                    sp.getInventory().placeItemBackInInventory(new ItemStack(KuonReiMod.AWKWARD_BALL.get(),1+random.nextInt(2)));
                    happy(world);
                    ReiProgress.award(sp,"pet");
                }else if(petCooldown==0){
                    petCooldown=60; dance(world); happy(world);
                    if(player instanceof ServerPlayer sp)ReiProgress.award(sp,"pet");
                    if (random.nextInt(4)==0) SayoriFeedback.bubble(this,"pet"+random.nextInt(4));
                }
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(player,hand);
    }
}
