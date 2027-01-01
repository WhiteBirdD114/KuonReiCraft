package dev.kuonrei;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.kuonrei.ReiPlushBlock.PlushEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;

import static dev.kuonrei.PlushContent.*;

@EventBusSubscriber(modid=KuonReiMod.ID, value=Dist.CLIENT)
public final class PlushRenderer implements BlockEntityRenderer<PlushEntity> {
    private enum Layer {
        BODY, ARMS, HUG, BOW, DYED, BOOK, HEAD, HAT, FACE, LOVE, SMILE, SLEEP;
        final ModelResourceLocation id = ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(
            KuonReiMod.ID, "block/plush/" + name().toLowerCase(java.util.Locale.ROOT)));
    }

    @SubscribeEvent public static void layers(ModelEvent.RegisterAdditional event) {
        for (Layer layer : Layer.values()) event.register(layer.id);
    }
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(KuonReiMod.PLUSH_ENTITY.get(), PlushRenderer::new);
    }

    private final BlockEntityRendererProvider.Context ctx;
    private final ItemStack burger = new ItemStack(KuonReiMod.BURGER.get());
    private final ItemStack watermelonSlice = new ItemStack(Items.MELON_SLICE);
    // Tagged alternatives share the same cosmetic pose; never save or copy the player's stack.
    private final ItemStack muskmelon = modelStack("muskmelon", Items.MELON);
    private final ItemStack muskmelonSlice = modelStack("muskmelon_slice", Items.MELON_SLICE);
    private final ItemStack soda = new ItemStack(MelonContent.SODA.get());
    private final ItemStack hajiHat = new ItemStack(HajiMelon.FRUIT.get());
    private final ItemStack jellyfishHat = new ItemStack(KuonReiMod.WET.get());
    private PlushRenderer(BlockEntityRendererProvider.Context ctx) { this.ctx = ctx; }

    private static ItemStack modelStack(String path, Item fallback) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(
            ResourceLocation.fromNamespaceAndPath(KuonReiMod.ID, path)).orElse(fallback));
    }

    private void draw(Layer layer, PlushEntity plush, PoseStack stack, MultiBufferSource buffers, int light, int overlay) {
        int rgb = layer == Layer.DYED ? DyeColor.byId(plush.dye()).getTextureDiffuseColor() : 0xffffff;
        var model = Minecraft.getInstance().getModelManager().getModel(layer.id);
        ctx.getBlockRenderDispatcher().getModelRenderer().renderModel(stack.last(), buffers.getBuffer(Sheets.solidBlockSheet()),
            plush.getBlockState(), model, (rgb >> 16 & 255)/255f, (rgb >> 8 & 255)/255f, (rgb & 255)/255f, light, overlay);
    }

    @Override public void render(PlushEntity plush, float partial, PoseStack stack, MultiBufferSource buffers,
                                 int light, int overlay) {
        var level = plush.getLevel();
        if (level == null) return;
        var state = plush.getBlockState();
        var pos = plush.getBlockPos();
        boolean powered = state.getValue(BlockStateProperties.POWERED);
        int pose = plush.pose();
        ItemStack held = switch (pose) {
            case BURGER -> burger;
            case WATERMELON_SLICE -> watermelonSlice;
            case MUSKMELON -> muskmelon;
            case MUSKMELON_SLICE -> muskmelonSlice;
            case SODA -> soda;
            default -> ItemStack.EMPTY;
        };
        long time = level.getGameTime();
        float pet = time - plush.lastPet + partial;
        Layer expression = Layer.FACE;
        if (pet < 16) expression = held.isEmpty() ? Layer.SMILE : Layer.LOVE;
        else if (pose == EMPTY && !powered && level.isNight()) expression = Layer.SLEEP;
        else if (Math.floorMod(time + pos.asLong(), 97) < 3) expression = Layer.SLEEP;

        stack.pushPose();
        stack.translate(.5, 0, .5);
        stack.mulPose(Axis.YP.rotationDegrees(-state.getValue(BlockStateProperties.HORIZONTAL_FACING).toYRot()));
        stack.translate(-.5, 0, -.5);
        draw(Layer.BODY, plush, stack, buffers, light, overlay);
        draw(pose == EMPTY ? Layer.ARMS : Layer.HUG, plush, stack, buffers, light, overlay);
        draw(plush.dye() < 0 ? Layer.BOW : Layer.DYED, plush, stack, buffers, light, overlay);
        if (pose == BOOK) draw(Layer.BOOK, plush, stack, buffers, light, overlay);
        if (!held.isEmpty()) {
            stack.pushPose();
            stack.translate(.5, pose == SODA ? .27 : .25, pose == MUSKMELON ? .775 : .793);
            float scale = pose == MUSKMELON ? .24f : .335f;
            stack.scale(scale, scale, scale);
            ctx.getItemRenderer().renderStatic(held, ItemDisplayContext.NONE, light, overlay, stack, buffers, level, 0);
            stack.popPose();
        }
        stack.translate(.5, .41, .475);
        if (powered) stack.mulPose(Axis.YP.rotationDegrees((float)Math.sin((time % 20 + partial)*Math.PI/10)*23));
        if (pose == BOOK || pet < 16) stack.mulPose(Axis.XP.rotationDegrees((pose == BOOK ? 10 : 0)
            + (pet < 16 ? 6 * (float)Math.sin(pet*Math.PI/16) : 0)));
        stack.translate(-.5, -.41, -.475);
        draw(Layer.HEAD, plush, stack, buffers, light, overlay);
        draw(expression, plush, stack, buffers, light, overlay);
        int hat = plush.hat();
        if (hat == ORIGINAL_HAT) {
            if (!plush.bare()) draw(Layer.HAT, plush, stack, buffers, light, overlay);
        } else {
            // Anchor to the head so the cosmetic follows both redstone and pet animations.
            stack.pushPose();
            boolean haji = hat == HAJI_HAT;
            stack.translate(.52, haji ? .94 : .90, haji ? .46 : .55);
            if (!haji) stack.mulPose(Axis.ZP.rotationDegrees(-10));
            float scale = haji ? .25f : .36f;
            stack.scale(scale, scale, scale);
            ctx.getItemRenderer().renderStatic(haji ? hajiHat : jellyfishHat, ItemDisplayContext.NONE,
                light, overlay, stack, buffers, level, 0);
            stack.popPose();
        }
        stack.popPose();

        if (plush.name != null && Minecraft.renderNames() && ctx.getEntityRenderer().distanceToSqr(
                pos.getX()+.5, pos.getY()+.5, pos.getZ()+.5) < 100) {
            Font font = ctx.getFont();
            int width = font.width(plush.name);
            float size = Math.min(.016f, 2f / Math.max(1, width));
            stack.pushPose();
            stack.translate(.5, 1.16, .5);
            stack.mulPose(ctx.getEntityRenderer().cameraOrientation());
            stack.scale(size, -size, size);
            font.drawInBatch(plush.name, -width/2f, 0, 0xffffffff, false, stack.last().pose(), buffers,
                Font.DisplayMode.NORMAL, 0x55000000, light);
            stack.popPose();
        }
    }
}
