package com.gfactory.gts.minecraft.renderer;

import com.gfactory.core.mqo.MQO;
import com.gfactory.core.mqo.MQOObject;
import com.gfactory.gts.minecraft.GTS;
import com.gfactory.gts.minecraft.tileentity.GTSTileEntityTrafficArm;
import com.gfactory.gts.minecraft.tileentity.GTSTileEntityTrafficPole;
import com.gfactory.gts.pack.GTSPack;
import com.gfactory.gts.pack.config.GTSTrafficArmConfig;
import com.gfactory.gts.pack.config.GTSTrafficPoleConfig;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Collection;

public class GTSTileEntityTrafficPoleRenderer extends GTSTileEntityRenderer<GTSTileEntityTrafficPole, GTSTrafficPoleConfig> {
    @Override
    public void renderModel(
            GTSTileEntityTrafficPole te,
            GTSPack pack,
            GTSTrafficPoleConfig config,
            Tessellator t,
            MQO model,
            double x,
            double y,
            double z,
            float partialTicks,
            int destroyStage,
            float alpha
    ) {
        // ポールのテクスチャ
        ResourceLocation textureBase =
                pack.getOrCreateBindTexture(config.getTextures().getBase());

        if (textureBase == null) {
            GTS.LOGGER.warn(
                    I18n.format("gts.warning.texture_cannot_load", "Some Texture")
            );
            return;
        }

        this.bindTexture(textureBase);

        // ポールの接続状態に応じたオブジェクトを選択
        ArrayList<String> objects = config.getNormalObject();

        if (te.isUpJoint() && !te.isBottomJoint()) {
            ArrayList<String> selected = config.getUpJointObject();
            if (selected != null) objects = selected;

        } else if (!te.isUpJoint() && te.isBottomJoint()) {
            ArrayList<String> selected = config.getBottomJointObject();
            if (selected != null) objects = selected;

        } else if (te.isUpJoint() && te.isBottomJoint()) {
            ArrayList<String> selected = config.getFullJointObject();
            if (selected != null) objects = selected;
        }

        if (objects != null) {
            for (MQOObject object : model.getObjects()) {
                if (objects.contains(object.getName())) {
                    object.draw();
                }
            }
        }

        // ポール描画時の変換を解除し、アーム用の座標系を設定
        GlStateManager.popMatrix();
        GlStateManager.pushMatrix();

        double angle = te.getAngle();

        GL11.glTranslated(
                x + 0.5
                        + te.getPosX() * Math.cos(angle)
                        + te.getPosZ() * Math.sin(angle),
                y + 0.5 + te.getPosY(),
                z + 0.5
                        + te.getPosZ() * Math.cos(angle)
                        + te.getPosX() * Math.sin(angle)
        );

        // 接続されているアームを描画
        for (GTSTileEntityTrafficArm arm : te.getJointArms()) {

            GTSPack armPack = arm.getPack();
            if (armPack == null) continue;

            GTSTrafficArmConfig armConfig =
                    (GTSTrafficArmConfig) arm.getConfig();

            if (armConfig == null || armConfig.getTextures() == null) {
                continue;
            }

            ResourceLocation armTexture =
                    armPack.getOrCreateBindTexture(
                            armConfig.getTextures().getBase()
                    );

            if (armTexture == null) continue;

            MQO armModel = armPack.getResizingModels(
                    armConfig.getModel(),
                    armConfig.getSize()
            );

            if (armModel == null) continue;

            this.bindTexture(armTexture);

            Vec3d startPos = new Vec3d(
                    te.getPos().getX() + 0.5,
                    te.getPos().getY() + 0.5,
                    te.getPos().getZ() + 0.5
            );

            Vec3d endPos = new Vec3d(
                    arm.getPos().getX() + 0.5,
                    arm.getPos().getY() + 0.5,
                    arm.getPos().getZ() + 0.5
            );

            Vec3d direction = endPos.subtract(startPos);

            double length = direction.lengthVector();

            if (length <= 0.000001) continue;

            Vec3d delta = direction.normalize();

            double yaw = Math.toDegrees(
                    Math.atan2(delta.x, delta.z)
            );

            double pitch = Math.toDegrees(
                    -Math.asin(delta.y)
            );

            // 各パーツのX方向の実寸を取得
            double[] edgeRange = getObjectXRange(
                    armModel,
                    armConfig.getEdgeObjects()
            );

            double[] baseRange = getObjectXRange(
                    armModel,
                    armConfig.getBaseObjects()
            );

            double[] endRange = getObjectXRange(
                    armModel,
                    armConfig.getEndObjects()
            );

            if (edgeRange == null || endRange == null) {
                continue;
            }

            float[] edgeOffset = armConfig.getEdgeObjectPosition();
            float[] endOffset = armConfig.getEndObjectPosition();

            // 始点部の左端を0に合わせる
            double edgeTranslateX =
                    -edgeRange[0] + edgeOffset[0];

            // 終点部の右端をlengthに合わせる
            double endTranslateX =
                    length - endRange[1] + endOffset[0];

            // 始点部の右端
            double middleStart =
                    edgeRange[1] + edgeTranslateX;

            // 終点部の左端
            double middleEnd =
                    endRange[0] + endTranslateX;

            // 中間部の描画区間
            double middleLength =
                    Math.max(0.0, middleEnd - middleStart);

            double middleCenter =
                    (middleStart + middleEnd) / 2.0;


            GlStateManager.pushMatrix();

            try {
                // アームの向きを設定
                GlStateManager.rotate(-90, 0, 1, 0);
                GlStateManager.rotate((float) yaw, 0, 1, 0);
                GlStateManager.rotate((float) pitch, 1, 0, 0);

                // =========================================
                // 始点部
                // =========================================
                GlStateManager.pushMatrix();

                try {
                    GlStateManager.translate(
                            edgeTranslateX,
                            edgeOffset[1],
                            edgeOffset[2]
                    );

                    for (MQOObject object : armModel.getObjects()) {
                        if (armConfig.getEdgeObjects().contains(object.getName())) {
                            object.draw();
                        }
                    }

                } finally {
                    GlStateManager.popMatrix();
                }

                // =========================================
                // 中間部
                // =========================================
                if (baseRange != null && middleLength > 0.000001) {

                    double baseWidth =
                            baseRange[1] - baseRange[0];

                    if (baseWidth > 0.000001) {

                        double baseCenter =
                                (baseRange[0] + baseRange[1]) / 2.0;

                        double scaleX =
                                middleLength / baseWidth;

                        GlStateManager.pushMatrix();

                        try {
                            double middleY =
                                    (edgeOffset[1] + endOffset[1]) / 2.0;

                            double middleZ =
                                    (edgeOffset[2] + endOffset[2]) / 2.0;

                            GlStateManager.translate(
                                    middleCenter,
                                    middleY,
                                    middleZ
                            );

                            GlStateManager.scale(
                                    scaleX,
                                    1,
                                    1
                            );

                            GlStateManager.translate(
                                    -baseCenter,
                                    0,
                                    0
                            );

                            for (MQOObject object : armModel.getObjects()) {
                                if (armConfig.getBaseObjects().contains(object.getName())) {
                                    object.draw();
                                }
                            }

                        } finally {
                            GlStateManager.popMatrix();
                        }
                    }
                }

                // =========================================
                // 終点部
                // =========================================
                GlStateManager.pushMatrix();

                try {
                    GlStateManager.translate(
                            endTranslateX,
                            endOffset[1],
                            endOffset[2]
                    );

                    for (MQOObject object : armModel.getObjects()) {
                        if (armConfig.getEndObjects().contains(object.getName())) {
                            object.draw();
                        }
                    }

                } finally {
                    GlStateManager.popMatrix();
                }

            } finally {
                GlStateManager.popMatrix();
            }
        }
    }

    private double[] getObjectXRange(
            MQO model,
            Collection<String> objectNames
    ) {
        double minX = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;

        if (objectNames == null) {
            return null;
        }

        for (MQOObject object : model.getObjects()) {
            if (!objectNames.contains(object.getName())) {
                continue;
            }

            if (object.getVertexs().isEmpty()) {
                continue;
            }

            double[][] bounds = object.getAxisMinMax();

            minX = Math.min(minX, bounds[0][0]);
            maxX = Math.max(maxX, bounds[0][1]);
        }

        if (minX == Double.POSITIVE_INFINITY) {
            return null;
        }

        return new double[]{minX, maxX};
    }


}
