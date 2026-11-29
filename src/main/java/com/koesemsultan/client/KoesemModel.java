package com.koesemsultan.client;

import com.koesemsultan.entity.KoesemEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * Eigene Animationen für Kösem Sultan:
 *  - würdevoller, langsamer Gang; der Stab wird im Takt aufgesetzt
 *  - linke Hand ruht vor dem Körper, leichtes Atmen
 *  - beim Sprechen: Gesten mit der linken Hand, Kopfnicken
 *  - beim Warten: Hände ruhen, Blick erhoben
 */
public class KoesemModel extends PlayerModel<KoesemEntity> {

    public KoesemModel(ModelPart root) {
        super(root, true);
    }

    @Override
    public void setupAnim(KoesemEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);

        float walk = Math.min(limbSwingAmount, 1.0f);
        float step = Mth.cos(limbSwing * 0.6662f);
        float breathe = Mth.cos(ageInTicks * 0.06f);

        // Kleinere, gemessene Schritte einer älteren Dame
        this.rightLeg.xRot *= 0.55f;
        this.leftLeg.xRot *= 0.55f;

        // Rechte Hand mit Stab: nach vorn, setzt im Takt der Schritte auf
        this.rightArm.xRot = -0.35f + step * 0.22f * walk + breathe * 0.02f;
        this.rightArm.yRot = -0.08f;
        this.rightArm.zRot = 0.06f;

        // Linke Hand ruht würdevoll vor dem Bauch
        this.leftArm.xRot = -0.55f + breathe * 0.03f;
        this.leftArm.yRot = 0.55f;
        this.leftArm.zRot = -0.12f;

        // Leicht gesenkter, wacher Blick
        this.head.xRot += 0.06f;
        this.head.zRot = 0.0f;

        if (entity.isSpeaking()) {
            // Gesten beim Reden
            float t = ageInTicks * 0.22f;
            this.leftArm.xRot = -1.05f + Mth.sin(t) * 0.28f;
            this.leftArm.yRot = 0.25f + Mth.cos(t * 0.7f) * 0.22f;
            this.leftArm.zRot = -0.28f + Mth.sin(t * 1.3f) * 0.08f;
            // Nicken und leichtes Kopfneigen
            this.head.xRot += Mth.sin(ageInTicks * 0.45f) * 0.07f;
            this.head.zRot = Mth.sin(ageInTicks * 0.15f) * 0.06f;
            // Stab-Hand hebt sich etwas zur Betonung
            this.rightArm.xRot -= 0.12f + Mth.sin(t * 0.5f) * 0.06f;
        } else if (entity.isWaiting()) {
            // Steht aufrecht, beide Hände am Stab
            this.leftArm.xRot = -0.45f + breathe * 0.02f;
            this.leftArm.yRot = 0.75f;
            this.leftArm.zRot = -0.05f;
            this.head.xRot -= 0.1f;
        }

        // Äußere Schichten (Ärmel, Kragen, Saum) müssen der Bewegung folgen
        this.hat.copyFrom(this.head);
        this.jacket.copyFrom(this.body);
        this.leftSleeve.copyFrom(this.leftArm);
        this.rightSleeve.copyFrom(this.rightArm);
        this.leftPants.copyFrom(this.leftLeg);
        this.rightPants.copyFrom(this.rightLeg);
    }
}
