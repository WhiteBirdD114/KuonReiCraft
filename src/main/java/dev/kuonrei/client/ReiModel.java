package dev.kuonrei.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kuonrei.ReiPig;
import java.util.List;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

final class ReiModel extends HierarchicalModel<ReiPig> {
    private final ModelPart root, head, tail, fl, fr, bl, br;
    private final List<ModelPart> parts;
    private final List<ModelPart> legs;

    ReiModel(ModelPart root) {
        this.root = root;
        head = root.getChild("head");
        tail = root.getChild("tail");
        fl = root.getChild("fl");
        fr = root.getChild("fr");
        bl = root.getChild("bl");
        br = root.getChild("br");
        parts = root.getAllParts().toList();
        legs = List.of(fl, fr, bl, br);
    }

    @Override public ModelPart root() { return root; }

    void applyHeadTransform(PoseStack pose) {
        root.translateAndRotate(pose);
        head.translateAndRotate(pose);
    }

    @Override
    public void setupAnim(ReiPig pig, float stride, float speed, float time, float yaw, float pitch) {
        parts.forEach(ModelPart::resetPose);
        float size = pig.isBaby() ? .5f : 1f;
        if (pig.isBaby()) {
            root.xScale = root.yScale = root.zScale = size;
            root.y = 12;
        }

        boolean belt = pig.onBelt();
        ReiPig.Mood mood = pig.mood();
        head.yRot = Mth.clamp(yaw, -45, 45) * Mth.DEG_TO_RAD;
        head.xRot = Mth.clamp(pitch, -28, 28) * Mth.DEG_TO_RAD + .035f * Mth.sin(time * .12f);
        tail.yRot = .34f * Mth.sin(time * .24f);
        gait(Mth.cos(stride * .6662f) * 1.1f * speed);

        switch (mood) {
            case HAPPY -> {
                head.zRot = .09f * Mth.sin(time * .28f);
                tail.yRot = .5f * Mth.sin(time * .37f);
            }
            case SWEATING -> head.zRot = -.10f + .035f * Mth.sin(time * .34f);
            case HURT -> {
                head.xRot += .17f;
                head.zRot = -.12f;
                tail.xRot = -.4f;
            }
            case HUNGRY -> {
                head.xRot -= .10f + .055f * Mth.sin(time * .44f);
                tail.yRot = .48f * Mth.sin(time * .38f);
            }
            case ANGRY -> {
                head.xRot += .13f;
                tail.yRot = .15f * Mth.sin(time * .67f);
            }
            case SLEEPING -> {
                // A low, belly-down pose, not the vanilla bed-sleeping pose.
                if (!belt) sleep(time, size);
            }
            case COLD -> {
                float shiver = Mth.sin(time * 1.78f);
                root.x += .20f * size * shiver;
                head.zRot = .09f * shiver;
                tail.yRot = .20f * Mth.sin(time * 1.62f);
            }
            case DANCING -> {
                if (!belt) {
                    float beat = Mth.sin(time * .52f);
                    float hop = Mth.sin(time * .52f + 1.57f);
                    root.y -= Math.abs(hop) * 2.1f * size;
                    head.zRot = .28f * beat;
                    tail.yRot = beat * .8f;
                    gait(.67f * beat);
                    fl.zRot = -.16f * Math.max(0, beat);
                    fr.zRot = .16f * Math.max(0, -beat);
                }
            }
            case SCARED -> {
                head.xRot -= .12f;
                head.yRot += .043f * Mth.sin(time * 1.42f);
                head.zRot = .05f * Mth.sin(time * 1.63f);
                tail.xRot = -.54f;
            }
            case SURPRISED -> head.xRot -= .19f;
            case NORMAL -> { }
        }

        // A pat keeps the smile and the original three-second dance together.
        if (mood == ReiPig.Mood.HAPPY && pig.dancing() && !belt) {
            float beat = Mth.sin(time * .52f);
            root.y -= Math.abs(beat) * 1.6f * size;
            head.zRot = .22f * beat;
            gait(.52f * beat);
        }
        if (belt) {
            // Conveyor motion need not advance the entity's vanilla stride cycle.
            float phase = time * .94f;
            gait(1.02f * Mth.cos(phase));
            root.y -= .52f * size * Math.abs(Mth.sin(phase));
            head.xRot += .055f * Mth.sin(2 * phase);
        }
    }

    private void gait(float swing) {
        fl.xRot = br.xRot = swing;
        fr.xRot = bl.xRot = -swing;
    }

    private void sleep(float time, float size) {
        root.y += (5.2f + .13f * Mth.sin(time * .14f)) * size;
        head.xRot = -.09f;
        head.yRot = 0;
        tail.yRot *= .2f;
        for (ModelPart leg : legs) {
            leg.y -= 1.1f;
            leg.yScale = .68f;
        }
        fl.xRot = fr.xRot = 1.49f;
        bl.xRot = br.xRot = -1.49f;
    }
}
