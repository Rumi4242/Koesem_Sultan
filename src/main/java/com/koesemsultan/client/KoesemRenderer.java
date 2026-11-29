package com.koesemsultan.client;

import com.koesemsultan.KoesemMod;
import com.koesemsultan.entity.KoesemEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Zeichnet sie mit dem schlanken Spielermodell, eigenen Animationen und ihrem eigenen Skin. */
public class KoesemRenderer extends HumanoidMobRenderer<KoesemEntity, PlayerModel<KoesemEntity>> {
    private static final ResourceLocation TEXTURE = KoesemMod.id("textures/entity/koesem_sultan.png");

    public KoesemRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new KoesemModel(ctx.bakeLayer(ModelLayers.PLAYER_SLIM)), 0.5f);
    }

    @Override
    public ResourceLocation getTextureLocation(KoesemEntity entity) {
        return TEXTURE;
    }

    @Override
    protected void scale(KoesemEntity entity, PoseStack pose, float partialTick) {
        pose.scale(0.9375f, 0.9375f, 0.9375f); // etwas kleiner, ältere Dame
    }
}
