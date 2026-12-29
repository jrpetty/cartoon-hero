package com.jrpetty.aztecabyss.client.model;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * The Obsidian Warlord: a jaguar knight the size of a house.
 *
 * <p>Written by {@code tools/art/creatures.py} together with its texture: change
 * the shape there and run it again, not here.
 */
public final class WarlordMesh {

    private WarlordMesh() {
    }

    public static LayerDefinition create() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition torso = root.addOrReplaceChild("torso", CubeListBuilder.create()
                .texOffs(28, 86).addBox(-7.5F, -4.0F, -4.5F, 15.0F, 5.0F, 9.0F, new CubeDeformation(-0.1F, 0.0F, -0.1F))
                .texOffs(182, 53).addBox(-6.5F, -9.9F, -4.0F, 13.0F, 7.0F, 8.0F, new CubeDeformation(-0.1F, -0.3F, -0.2F))
                .texOffs(176, 0).addBox(-9.0F, -19.6F, -5.0F, 18.0F, 11.0F, 10.0F, new CubeDeformation(0.0F, -0.2F, 0.0F))
                .texOffs(0, 71).addBox(-10.0F, -20.0F, -6.0F, 20.0F, 3.0F, 12.0F, new CubeDeformation(-0.4F, 0.0F, -0.4F))
                .texOffs(166, 101).addBox(-4.5F, -18.6F, -6.7F, 9.0F, 9.0F, 2.0F, new CubeDeformation(0.0F, 0.0F, -0.4F)),
                PartPose.offsetAndRotation(0.0F, 6.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition head = torso.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(130, 53).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F)
                .texOffs(64, 53).addBox(-6.0F, -12.0F, -5.2F, 12.0F, 6.0F, 11.0F, new CubeDeformation(-0.4F, 0.0F, -0.2F))
                .texOffs(64, 71).addBox(-5.8F, -7.0F, -2.2F, 2.0F, 7.0F, 8.0F, new CubeDeformation(-0.2F, 0.0F, -0.2F))
                .texOffs(84, 71).addBox(3.8F, -7.0F, -2.2F, 2.0F, 7.0F, 8.0F, new CubeDeformation(-0.2F, 0.0F, -0.2F))
                .texOffs(188, 101).addBox(-5.0F, -11.3F, -10.5F, 10.0F, 5.0F, 6.0F, new CubeDeformation(0.0F, -0.3F, 0.0F))
                .texOffs(218, 132).addBox(-2.0F, -11.6F, -11.2F, 4.0F, 2.0F, 2.0F, new CubeDeformation(-0.2F, 0.0F, 0.0F))
                .texOffs(200, 113).addBox(-5.0F, -6.8F, -10.2F, 10.0F, 2.0F, 6.0F, new CubeDeformation(-0.4F, 0.0F, 0.0F))
                .texOffs(0, 132).addBox(-5.4F, -14.4F, -2.0F, 3.0F, 3.0F, 2.0F)
                .texOffs(10, 132).addBox(2.4F, -14.4F, -2.0F, 3.0F, 3.0F, 2.0F)
                .texOffs(230, 132).addBox(-4.4F, -12.8F, -9.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F, -0.2F, 0.0F))
                .texOffs(238, 132).addBox(2.4F, -12.8F, -9.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F, -0.2F, 0.0F)),
                PartPose.offsetAndRotation(0.0F, -19.0F, -1.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition crest = head.addOrReplaceChild("crest", CubeListBuilder.create()
                .texOffs(28, 124).addBox(-3.0F, -3.0F, -1.6F, 6.0F, 4.0F, 3.0F, new CubeDeformation(0.0F, 0.0F, -0.2F)),
                PartPose.offsetAndRotation(0.0F, -9.5F, 2.5F, 0.16F, 0.0F, 0.0F));
        crest.addOrReplaceChild("plume0", CubeListBuilder.create()
                .texOffs(76, 86).addBox(-2.0F, -12.8F, -0.1F, 4.0F, 13.0F, 1.0F, new CubeDeformation(-0.3F, -0.2F, -0.1F))
                .texOffs(46, 124).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(0.0F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -1.36F));
        crest.addOrReplaceChild("plume1", CubeListBuilder.create()
                .texOffs(104, 71).addBox(-2.0F, -13.85F, -0.1F, 4.0F, 14.0F, 1.0F, new CubeDeformation(-0.3F, -0.15F, -0.1F))
                .texOffs(58, 124).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(0.0F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -1.02F));
        crest.addOrReplaceChild("plume2", CubeListBuilder.create()
                .texOffs(162, 53).addBox(-2.0F, -14.9F, -0.1F, 4.0F, 15.0F, 1.0F, new CubeDeformation(-0.3F, -0.1F, -0.1F))
                .texOffs(70, 124).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(0.0F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -0.68F));
        crest.addOrReplaceChild("plume3", CubeListBuilder.create()
                .texOffs(110, 53).addBox(-2.0F, -15.95F, -0.1F, 4.0F, 16.0F, 1.0F, new CubeDeformation(-0.3F, -0.05F, -0.1F))
                .texOffs(82, 124).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(0.0F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -0.34F));
        crest.addOrReplaceChild("plume4", CubeListBuilder.create()
                .texOffs(92, 32).addBox(-2.0F, -17.0F, -0.1F, 4.0F, 17.0F, 1.0F, new CubeDeformation(-0.3F, 0.0F, -0.1F))
                .texOffs(94, 124).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(0.0F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        crest.addOrReplaceChild("plume5", CubeListBuilder.create()
                .texOffs(120, 53).addBox(-2.0F, -15.95F, -0.1F, 4.0F, 16.0F, 1.0F, new CubeDeformation(-0.3F, -0.05F, -0.1F))
                .texOffs(106, 124).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(0.0F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.34F));
        crest.addOrReplaceChild("plume6", CubeListBuilder.create()
                .texOffs(172, 53).addBox(-2.0F, -14.9F, -0.1F, 4.0F, 15.0F, 1.0F, new CubeDeformation(-0.3F, -0.1F, -0.1F))
                .texOffs(118, 124).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(0.0F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.68F));
        crest.addOrReplaceChild("plume7", CubeListBuilder.create()
                .texOffs(114, 71).addBox(-2.0F, -13.85F, -0.1F, 4.0F, 14.0F, 1.0F, new CubeDeformation(-0.3F, -0.15F, -0.1F))
                .texOffs(130, 124).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(0.0F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.02F));
        crest.addOrReplaceChild("plume8", CubeListBuilder.create()
                .texOffs(86, 86).addBox(-2.0F, -12.8F, -0.1F, 4.0F, 13.0F, 1.0F, new CubeDeformation(-0.3F, -0.2F, -0.1F))
                .texOffs(142, 124).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(0.0F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.36F));
        crest.addOrReplaceChild("down0", CubeListBuilder.create()
                .texOffs(220, 101).addBox(-1.5F, -9.75F, -0.1F, 3.0F, 10.0F, 1.0F, new CubeDeformation(0.0F, -0.25F, -0.1F))
                .texOffs(154, 124).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(-0.2F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, -0.9F, 0.0F, 0.0F, -1.1F));
        crest.addOrReplaceChild("down1", CubeListBuilder.create()
                .texOffs(228, 101).addBox(-1.5F, -9.75F, -0.1F, 3.0F, 10.0F, 1.0F, new CubeDeformation(0.0F, -0.25F, -0.1F))
                .texOffs(166, 124).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(-0.2F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, -0.9F, 0.0F, 0.0F, -0.7333F));
        crest.addOrReplaceChild("down2", CubeListBuilder.create()
                .texOffs(236, 101).addBox(-1.5F, -9.75F, -0.1F, 3.0F, 10.0F, 1.0F, new CubeDeformation(0.0F, -0.25F, -0.1F))
                .texOffs(178, 124).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(-0.2F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, -0.9F, 0.0F, 0.0F, -0.3667F));
        crest.addOrReplaceChild("down3", CubeListBuilder.create()
                .texOffs(244, 101).addBox(-1.5F, -9.75F, -0.1F, 3.0F, 10.0F, 1.0F, new CubeDeformation(0.0F, -0.25F, -0.1F))
                .texOffs(190, 124).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(-0.2F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, -0.9F, 0.0F, 0.0F, 0.0F));
        crest.addOrReplaceChild("down4", CubeListBuilder.create()
                .texOffs(0, 113).addBox(-1.5F, -9.75F, -0.1F, 3.0F, 10.0F, 1.0F, new CubeDeformation(0.0F, -0.25F, -0.1F))
                .texOffs(202, 124).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(-0.2F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, -0.9F, 0.0F, 0.0F, 0.3667F));
        crest.addOrReplaceChild("down5", CubeListBuilder.create()
                .texOffs(8, 113).addBox(-1.5F, -9.75F, -0.1F, 3.0F, 10.0F, 1.0F, new CubeDeformation(0.0F, -0.25F, -0.1F))
                .texOffs(214, 124).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(-0.2F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, -0.9F, 0.0F, 0.0F, 0.7333F));
        crest.addOrReplaceChild("down6", CubeListBuilder.create()
                .texOffs(16, 113).addBox(-1.5F, -9.75F, -0.1F, 3.0F, 10.0F, 1.0F, new CubeDeformation(0.0F, -0.25F, -0.1F))
                .texOffs(226, 124).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(-0.2F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, -0.9F, 0.0F, 0.0F, 1.1F));
        head.addOrReplaceChild("jaw", CubeListBuilder.create()
                .texOffs(168, 113).addBox(-4.5F, 0.0F, -6.0F, 9.0F, 2.0F, 7.0F, new CubeDeformation(-0.1F, 0.0F, 0.0F))
                .texOffs(0, 124).addBox(-4.0F, -1.6F, -5.8F, 8.0F, 2.0F, 6.0F, new CubeDeformation(0.0F, -0.2F, 0.0F)),
                PartPose.offsetAndRotation(0.0F, -0.6F, -3.0F, 0.3F, 0.0F, 0.0F));
        PartDefinition armR = torso.addOrReplaceChild("armR", CubeListBuilder.create()
                .texOffs(0, 32).addBox(-4.7F, -2.0F, -4.0F, 8.0F, 13.0F, 8.0F, new CubeDeformation(-0.3F, 0.0F, -0.4F))
                .texOffs(102, 32).addBox(-6.4F, -4.9F, -5.5F, 10.0F, 7.0F, 11.0F, new CubeDeformation(0.0F, -0.3F, -0.1F))
                .texOffs(24, 113).addBox(-7.0F, -2.4F, -3.0F, 2.0F, 5.0F, 6.0F)
                .texOffs(194, 86).addBox(-6.0F, 1.4F, -5.0F, 9.0F, 2.0F, 10.0F, new CubeDeformation(0.0F, -0.4F, 0.0F)),
                PartPose.offsetAndRotation(-11.0F, -16.0F, 0.0F, 0.1F, 0.0F, 0.12F));
        PartDefinition foreR = armR.addOrReplaceChild("foreR", CubeListBuilder.create()
                .texOffs(144, 32).addBox(-3.7F, -1.0F, -3.5F, 7.0F, 11.0F, 7.0F, new CubeDeformation(-0.3F, 0.0F, -0.3F))
                .texOffs(124, 71).addBox(-4.2F, 1.0F, -4.0F, 8.0F, 7.0F, 8.0F, new CubeDeformation(-0.3F, 0.0F, -0.3F))
                .texOffs(56, 113).addBox(-3.2F, 9.2F, -3.2F, 6.0F, 4.0F, 6.0F, new CubeDeformation(-0.2F, -0.2F, -0.2F)),
                PartPose.offsetAndRotation(-1.0F, 11.0F, 0.0F, -0.45F, 0.0F, 0.0F));
        foreR.addOrReplaceChild("weapon", CubeListBuilder.create()
                .texOffs(132, 0).addBox(-1.0F, -1.0F, -14.0F, 2.0F, 2.0F, 20.0F)
                .texOffs(74, 0).addBox(-3.0F, -1.5F, -34.0F, 6.0F, 3.0F, 23.0F, new CubeDeformation(0.0F, -0.2F, 0.0F))
                .texOffs(238, 124).addBox(-2.0F, -2.0F, 5.0F, 4.0F, 4.0F, 3.0F, new CubeDeformation(-0.2F, -0.2F, 0.0F))
                .texOffs(20, 132).addBox(-5.5F, -0.5F, -33.3F, 3.0F, 1.0F, 4.0F, new CubeDeformation(-0.3F, 0.0F, -0.3F))
                .texOffs(34, 132).addBox(2.5F, -0.5F, -33.3F, 3.0F, 1.0F, 4.0F, new CubeDeformation(-0.3F, 0.0F, -0.3F))
                .texOffs(48, 132).addBox(-5.5F, -0.5F, -28.9F, 3.0F, 1.0F, 4.0F, new CubeDeformation(-0.3F, 0.0F, -0.3F))
                .texOffs(62, 132).addBox(2.5F, -0.5F, -28.9F, 3.0F, 1.0F, 4.0F, new CubeDeformation(-0.3F, 0.0F, -0.3F))
                .texOffs(76, 132).addBox(-5.5F, -0.5F, -24.5F, 3.0F, 1.0F, 4.0F, new CubeDeformation(-0.3F, 0.0F, -0.3F))
                .texOffs(90, 132).addBox(2.5F, -0.5F, -24.5F, 3.0F, 1.0F, 4.0F, new CubeDeformation(-0.3F, 0.0F, -0.3F))
                .texOffs(104, 132).addBox(-5.5F, -0.5F, -20.1F, 3.0F, 1.0F, 4.0F, new CubeDeformation(-0.3F, 0.0F, -0.3F))
                .texOffs(118, 132).addBox(2.5F, -0.5F, -20.1F, 3.0F, 1.0F, 4.0F, new CubeDeformation(-0.3F, 0.0F, -0.3F))
                .texOffs(132, 132).addBox(-5.5F, -0.5F, -15.7F, 3.0F, 1.0F, 4.0F, new CubeDeformation(-0.3F, 0.0F, -0.3F))
                .texOffs(146, 132).addBox(2.5F, -0.5F, -15.7F, 3.0F, 1.0F, 4.0F, new CubeDeformation(-0.3F, 0.0F, -0.3F))
                .texOffs(160, 132).addBox(-2.0F, -1.0F, -36.5F, 4.0F, 2.0F, 3.0F, new CubeDeformation(0.0F, -0.4F, 0.0F)),
                PartPose.offsetAndRotation(0.0F, 11.0F, -1.0F, -0.15F, 0.0F, 0.0F));
        PartDefinition armL = torso.addOrReplaceChild("armL", CubeListBuilder.create()
                .texOffs(32, 32).addBox(-3.3F, -2.0F, -4.0F, 8.0F, 13.0F, 8.0F, new CubeDeformation(-0.3F, 0.0F, -0.4F))
                .texOffs(172, 32).addBox(-3.6F, -4.9F, -5.5F, 10.0F, 7.0F, 11.0F, new CubeDeformation(0.0F, -0.3F, -0.1F))
                .texOffs(40, 113).addBox(5.0F, -2.4F, -3.0F, 2.0F, 5.0F, 6.0F)
                .texOffs(0, 101).addBox(-3.0F, 1.4F, -5.0F, 9.0F, 2.0F, 10.0F, new CubeDeformation(0.0F, -0.4F, 0.0F)),
                PartPose.offsetAndRotation(11.0F, -16.0F, 0.0F, 0.1F, 0.0F, -0.12F));
        armL.addOrReplaceChild("foreL", CubeListBuilder.create()
                .texOffs(214, 32).addBox(-3.3F, -1.0F, -3.5F, 7.0F, 11.0F, 7.0F, new CubeDeformation(-0.3F, 0.0F, -0.3F))
                .texOffs(156, 71).addBox(-3.8F, 1.0F, -4.0F, 8.0F, 7.0F, 8.0F, new CubeDeformation(-0.3F, 0.0F, -0.3F))
                .texOffs(80, 113).addBox(-2.8F, 9.2F, -3.2F, 6.0F, 4.0F, 6.0F, new CubeDeformation(-0.2F, -0.2F, -0.2F))
                .texOffs(0, 0).addBox(4.2F, -4.0F, -8.0F, 1.0F, 16.0F, 16.0F)
                .texOffs(64, 32).addBox(4.3F, 11.0F, -6.5F, 1.0F, 8.0F, 13.0F, new CubeDeformation(-0.1F, 0.0F, 0.0F)),
                PartPose.offsetAndRotation(1.0F, 11.0F, 0.0F, -0.75F, 0.0F, 0.0F));
        torso.addOrReplaceChild("cape", CubeListBuilder.create()
                .texOffs(34, 0).addBox(-9.5F, 0.0F, 0.0F, 19.0F, 30.0F, 1.0F)
                .texOffs(174, 132).addBox(-10.0F, -1.0F, -0.6F, 20.0F, 3.0F, 2.0F),
                PartPose.offsetAndRotation(0.0F, -18.0F, 5.4F, 0.1F, 0.0F, 0.0F));
        torso.addOrReplaceChild("loin", CubeListBuilder.create()
                .texOffs(188, 71).addBox(-4.0F, 0.0F, -0.5F, 8.0F, 14.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 0.5F, -4.6F, 0.0F, 0.0F, 0.0F));
        torso.addOrReplaceChild("tail", CubeListBuilder.create()
                .texOffs(96, 86).addBox(-5.0F, 0.0F, -0.5F, 10.0F, 13.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 0.5F, 4.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition legR = root.addOrReplaceChild("legR", CubeListBuilder.create()
                .texOffs(0, 53).addBox(-4.0F, 0.0F, -4.0F, 8.0F, 10.0F, 8.0F)
                .texOffs(38, 101).addBox(-4.5F, 0.5F, -4.5F, 9.0F, 3.0F, 9.0F, new CubeDeformation(-0.1F, 0.0F, -0.1F)),
                PartPose.offsetAndRotation(-4.6F, 6.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        legR.addOrReplaceChild("shinR", CubeListBuilder.create()
                .texOffs(206, 71).addBox(-3.5F, 0.0F, -3.5F, 7.0F, 8.0F, 7.0F, new CubeDeformation(-0.3F, 0.0F, -0.3F))
                .texOffs(74, 101).addBox(-4.0F, 1.0F, -4.0F, 8.0F, 6.0F, 6.0F, new CubeDeformation(-0.2F, 0.0F, 0.0F))
                .texOffs(104, 113).addBox(-4.0F, -0.1F, -4.2F, 8.0F, 2.0F, 8.0F, new CubeDeformation(-0.1F, -0.3F, -0.1F))
                .texOffs(118, 86).addBox(-4.0F, 6.0F, -7.2F, 8.0F, 3.0F, 11.0F, new CubeDeformation(0.0F, 0.0F, -0.2F))
                .texOffs(246, 132).addBox(-4.2F, 7.0F, -8.0F, 2.0F, 2.0F, 2.0F)
                .texOffs(0, 137).addBox(-1.0F, 7.0F, -8.2F, 2.0F, 2.0F, 2.0F)
                .texOffs(8, 137).addBox(2.2F, 7.0F, -8.0F, 2.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(0.0F, 9.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition legL = root.addOrReplaceChild("legL", CubeListBuilder.create()
                .texOffs(32, 53).addBox(-4.0F, 0.0F, -4.0F, 8.0F, 10.0F, 8.0F)
                .texOffs(102, 101).addBox(-4.5F, 0.5F, -4.5F, 9.0F, 3.0F, 9.0F, new CubeDeformation(-0.1F, 0.0F, -0.1F)),
                PartPose.offsetAndRotation(4.6F, 6.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        legL.addOrReplaceChild("shinL", CubeListBuilder.create()
                .texOffs(0, 86).addBox(-3.5F, 0.0F, -3.5F, 7.0F, 8.0F, 7.0F, new CubeDeformation(-0.3F, 0.0F, -0.3F))
                .texOffs(138, 101).addBox(-4.0F, 1.0F, -4.0F, 8.0F, 6.0F, 6.0F, new CubeDeformation(-0.2F, 0.0F, 0.0F))
                .texOffs(136, 113).addBox(-4.0F, -0.1F, -4.2F, 8.0F, 2.0F, 8.0F, new CubeDeformation(-0.1F, -0.3F, -0.1F))
                .texOffs(156, 86).addBox(-4.0F, 6.0F, -7.2F, 8.0F, 3.0F, 11.0F, new CubeDeformation(0.0F, 0.0F, -0.2F))
                .texOffs(16, 137).addBox(2.2F, 7.0F, -8.0F, 2.0F, 2.0F, 2.0F)
                .texOffs(24, 137).addBox(-1.0F, 7.0F, -8.2F, 2.0F, 2.0F, 2.0F)
                .texOffs(32, 137).addBox(-4.2F, 7.0F, -8.0F, 2.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(0.0F, 9.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, 256, 256);
    }
}
