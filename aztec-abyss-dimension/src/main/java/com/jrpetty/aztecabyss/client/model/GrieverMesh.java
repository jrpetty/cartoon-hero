package com.jrpetty.aztecabyss.client.model;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * The Griever: a wet, blind bulk in riveted plate, on six steel legs.
 *
 * <p>Written by {@code tools/art/creatures.py} together with its texture: change
 * the shape there and run it again, not here.
 */
public final class GrieverMesh {

    private GrieverMesh() {
    }

    public static LayerDefinition create() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(84, 0).addBox(-6.5F, 5.0F, -10.0F, 13.0F, 10.0F, 11.0F, new CubeDeformation(-0.3F, 0.0F, 0.0F))
                .texOffs(0, 0).addBox(-7.5F, 2.4F, -0.7F, 15.0F, 13.0F, 15.0F, new CubeDeformation(-0.1F, 0.0F, -0.3F))
                .texOffs(28, 28).addBox(-5.5F, 1.0F, 1.6F, 11.0F, 2.0F, 11.0F, new CubeDeformation(-0.1F, 0.0F, 0.0F))
                .texOffs(132, 0).addBox(-5.0F, 14.8F, -7.0F, 10.0F, 2.0F, 18.0F, new CubeDeformation(0.0F, -0.2F, 0.0F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        body.addOrReplaceChild("plate0", CubeListBuilder.create()
                .texOffs(0, 53).addBox(-7.0F, 0.0F, 0.0F, 14.0F, 2.0F, 6.0F, new CubeDeformation(-0.4F, 0.0F, 0.0F))
                .texOffs(32, 76).addBox(-4.1F, -3.6F, 2.0F, 1.0F, 4.0F, 1.0F)
                .texOffs(36, 76).addBox(3.1F, -3.6F, 2.0F, 1.0F, 4.0F, 1.0F)
                .texOffs(98, 42).addBox(-7.4F, 1.2F, 0.4F, 1.0F, 4.0F, 5.0F, new CubeDeformation(0.0F, 0.0F, -0.2F))
                .texOffs(110, 42).addBox(6.4F, 1.2F, 0.4F, 1.0F, 4.0F, 5.0F, new CubeDeformation(0.0F, 0.0F, -0.2F)),
                PartPose.offsetAndRotation(0.0F, 3.4F, -10.4F, -0.1F, 0.0F, 0.0F));
        body.addOrReplaceChild("plate1", CubeListBuilder.create()
                .texOffs(40, 53).addBox(-7.5F, 0.0F, 0.0F, 15.0F, 2.0F, 6.0F, new CubeDeformation(-0.2F, 0.0F, 0.0F))
                .texOffs(52, 69).addBox(-4.8F, -4.6F, 2.0F, 1.0F, 5.0F, 1.0F)
                .texOffs(56, 69).addBox(3.8F, -4.6F, 2.0F, 1.0F, 5.0F, 1.0F)
                .texOffs(122, 42).addBox(-8.1F, 1.2F, 0.4F, 1.0F, 4.0F, 5.0F, new CubeDeformation(0.0F, 0.0F, -0.2F))
                .texOffs(134, 42).addBox(7.1F, 1.2F, 0.4F, 1.0F, 4.0F, 5.0F, new CubeDeformation(0.0F, 0.0F, -0.2F)),
                PartPose.offsetAndRotation(0.0F, 1.6F, -5.6F, -0.045F, 0.0F, 0.0F));
        body.addOrReplaceChild("plate2", CubeListBuilder.create()
                .texOffs(82, 53).addBox(-8.0F, 0.0F, 0.0F, 16.0F, 2.0F, 6.0F, new CubeDeformation(-0.1F, 0.0F, 0.0F))
                .texOffs(40, 76).addBox(-5.4F, -3.6F, 2.0F, 1.0F, 4.0F, 1.0F)
                .texOffs(44, 76).addBox(4.4F, -3.6F, 2.0F, 1.0F, 4.0F, 1.0F)
                .texOffs(146, 42).addBox(-8.7F, 1.2F, 0.4F, 1.0F, 4.0F, 5.0F, new CubeDeformation(0.0F, 0.0F, -0.2F))
                .texOffs(158, 42).addBox(7.7F, 1.2F, 0.4F, 1.0F, 4.0F, 5.0F, new CubeDeformation(0.0F, 0.0F, -0.2F)),
                PartPose.offsetAndRotation(0.0F, -0.4F, -0.6F, 0.01F, 0.0F, 0.0F));
        body.addOrReplaceChild("plate3", CubeListBuilder.create()
                .texOffs(126, 53).addBox(-8.0F, 0.0F, 0.0F, 16.0F, 2.0F, 6.0F, new CubeDeformation(-0.4F, 0.0F, 0.0F))
                .texOffs(60, 69).addBox(-5.1F, -4.6F, 2.0F, 1.0F, 5.0F, 1.0F)
                .texOffs(64, 69).addBox(4.1F, -4.6F, 2.0F, 1.0F, 5.0F, 1.0F)
                .texOffs(170, 42).addBox(-8.4F, 1.2F, 0.4F, 1.0F, 4.0F, 5.0F, new CubeDeformation(0.0F, 0.0F, -0.2F))
                .texOffs(182, 42).addBox(7.4F, 1.2F, 0.4F, 1.0F, 4.0F, 5.0F, new CubeDeformation(0.0F, 0.0F, -0.2F)),
                PartPose.offsetAndRotation(0.0F, -0.7F, 4.4F, 0.065F, 0.0F, 0.0F));
        body.addOrReplaceChild("plate4", CubeListBuilder.create()
                .texOffs(170, 53).addBox(-6.5F, 0.0F, 0.0F, 13.0F, 2.0F, 6.0F, new CubeDeformation(-0.2F, 0.0F, 0.0F))
                .texOffs(48, 76).addBox(-3.8F, -3.6F, 2.0F, 1.0F, 4.0F, 1.0F)
                .texOffs(52, 76).addBox(2.8F, -3.6F, 2.0F, 1.0F, 4.0F, 1.0F)
                .texOffs(194, 42).addBox(-7.1F, 1.2F, 0.4F, 1.0F, 4.0F, 5.0F, new CubeDeformation(0.0F, 0.0F, -0.2F))
                .texOffs(206, 42).addBox(6.1F, 1.2F, 0.4F, 1.0F, 4.0F, 5.0F, new CubeDeformation(0.0F, 0.0F, -0.2F)),
                PartPose.offsetAndRotation(0.0F, 0.6F, 9.4F, 0.12F, 0.0F, 0.0F));
        PartDefinition tail1 = body.addOrReplaceChild("tail1", CubeListBuilder.create()
                .texOffs(224, 0).addBox(-3.0F, -3.0F, -1.5F, 6.0F, 6.0F, 10.0F)
                .texOffs(0, 69).addBox(-3.5F, -3.5F, 1.5F, 7.0F, 2.0F, 5.0F, new CubeDeformation(-0.1F, 0.0F, 0.0F)),
                PartPose.offsetAndRotation(0.0F, 7.0F, 13.0F, 0.42F, 0.0F, 0.0F));
        PartDefinition tail2 = tail1.addOrReplaceChild("tail2", CubeListBuilder.create()
                .texOffs(0, 28).addBox(-2.5F, -2.5F, -0.8F, 5.0F, 5.0F, 9.0F, new CubeDeformation(-0.2F, -0.2F, 0.0F))
                .texOffs(68, 69).addBox(-0.5F, -3.8F, 2.0F, 1.0F, 2.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 8.4F, 0.62F, 0.0F, 0.0F));
        PartDefinition tail3 = tail2.addOrReplaceChild("tail3", CubeListBuilder.create()
                .texOffs(72, 28).addBox(-2.0F, -2.0F, -0.8F, 4.0F, 4.0F, 9.0F, new CubeDeformation(-0.2F, -0.2F, -0.2F))
                .texOffs(56, 76).addBox(-0.5F, -3.2F, 2.0F, 1.0F, 2.0F, 3.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 8.0F, 0.74F, 0.0F, 0.0F));
        tail3.addOrReplaceChild("tail4", CubeListBuilder.create()
                .texOffs(58, 42).addBox(-2.5F, -2.5F, -0.6F, 5.0F, 5.0F, 5.0F, new CubeDeformation(-0.3F, -0.3F, -0.2F))
                .texOffs(74, 76).addBox(-3.0F, -2.6F, 0.2F, 6.0F, 1.0F, 3.0F, new CubeDeformation(-0.4F, 0.0F, 0.0F))
                .texOffs(78, 69).addBox(-1.0F, -1.0F, 4.0F, 2.0F, 2.0F, 4.0F, new CubeDeformation(-0.3F, -0.3F, 0.0F))
                .texOffs(64, 76).addBox(-0.5F, -0.5F, 7.6F, 1.0F, 1.0F, 4.0F, new CubeDeformation(-0.1F, -0.1F, 0.0F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 7.6F, 0.78F, 0.0F, 0.0F));
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(188, 0).addBox(-5.0F, -4.7F, -6.5F, 10.0F, 10.0F, 8.0F, new CubeDeformation(-0.4F, -0.3F, 0.0F))
                .texOffs(198, 28).addBox(-5.5F, -5.6F, -7.2F, 11.0F, 4.0F, 8.0F, new CubeDeformation(-0.3F, -0.2F, 0.0F))
                .texOffs(236, 28).addBox(-5.3F, -2.0F, -5.8F, 1.0F, 5.0F, 6.0F)
                .texOffs(0, 42).addBox(4.3F, -2.0F, -5.8F, 1.0F, 5.0F, 6.0F),
                PartPose.offsetAndRotation(0.0F, 10.5F, -9.0F, 0.1F, 0.0F, 0.0F));
        head.addOrReplaceChild("mandR", CubeListBuilder.create()
                .texOffs(218, 42).addBox(-1.0F, -1.0F, -6.5F, 2.0F, 2.0F, 7.0F, new CubeDeformation(-0.1F, -0.1F, 0.0F))
                .texOffs(24, 69).addBox(-0.5F, -1.0F, -10.5F, 2.0F, 2.0F, 5.0F, new CubeDeformation(-0.4F, -0.4F, 0.0F)),
                PartPose.offsetAndRotation(-3.6F, 3.0F, -6.5F, 0.0F, -0.3F, 0.0F));
        head.addOrReplaceChild("mandL", CubeListBuilder.create()
                .texOffs(236, 42).addBox(-1.0F, -1.0F, -6.5F, 2.0F, 2.0F, 7.0F, new CubeDeformation(-0.1F, -0.1F, 0.0F))
                .texOffs(38, 69).addBox(-1.5F, -1.0F, -10.5F, 2.0F, 2.0F, 5.0F, new CubeDeformation(-0.4F, -0.4F, 0.0F)),
                PartPose.offsetAndRotation(3.6F, 3.0F, -6.5F, 0.0F, 0.3F, 0.0F));
        PartDefinition armR = root.addOrReplaceChild("armR", CubeListBuilder.create()
                .texOffs(98, 28).addBox(-2.2F, -2.0F, -8.0F, 3.0F, 4.0F, 9.0F, new CubeDeformation(0.0F, -0.4F, 0.0F)),
                PartPose.offsetAndRotation(-5.0F, 11.0F, -8.5F, 0.35F, 0.55F, 0.0F));
        PartDefinition foreR = armR.addOrReplaceChild("foreR", CubeListBuilder.create()
                .texOffs(122, 28).addBox(-1.5F, -1.5F, -9.0F, 3.0F, 3.0F, 10.0F, new CubeDeformation(-0.3F, -0.3F, 0.0F))
                .texOffs(92, 76).addBox(-2.0F, -1.0F, -10.8F, 4.0F, 2.0F, 2.0F, new CubeDeformation(-0.4F, -0.2F, 0.0F)),
                PartPose.offsetAndRotation(-1.0F, 0.0F, -8.0F, -0.35F, 0.35F, 0.0F));
        foreR.addOrReplaceChild("saw", CubeListBuilder.create()
                .texOffs(60, 0).addBox(-0.5F, -5.5F, -5.5F, 1.0F, 11.0F, 11.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, -10.6F, 0.0F, 0.0F, 0.0F));
        PartDefinition armL = root.addOrReplaceChild("armL", CubeListBuilder.create()
                .texOffs(148, 28).addBox(-0.8F, -2.0F, -8.0F, 3.0F, 4.0F, 9.0F, new CubeDeformation(0.0F, -0.4F, 0.0F)),
                PartPose.offsetAndRotation(5.0F, 11.0F, -8.5F, 0.35F, -0.55F, 0.0F));
        armL.addOrReplaceChild("foreL", CubeListBuilder.create()
                .texOffs(172, 28).addBox(-1.5F, -1.5F, -9.0F, 3.0F, 3.0F, 10.0F, new CubeDeformation(-0.3F, -0.3F, 0.0F))
                .texOffs(14, 42).addBox(-3.0F, -1.0F, -17.0F, 2.0F, 2.0F, 9.0F, new CubeDeformation(-0.4F, -0.4F, 0.0F))
                .texOffs(36, 42).addBox(1.0F, -1.0F, -17.0F, 2.0F, 2.0F, 9.0F, new CubeDeformation(-0.4F, -0.4F, 0.0F))
                .texOffs(78, 42).addBox(-1.0F, -3.0F, -16.0F, 2.0F, 2.0F, 8.0F, new CubeDeformation(-0.4F, -0.4F, 0.0F)),
                PartPose.offsetAndRotation(1.0F, 0.0F, -8.0F, -0.35F, -0.35F, 0.0F));
        PartDefinition legR0 = root.addOrReplaceChild("legR0", CubeListBuilder.create()
                .texOffs(208, 53).addBox(-11.0F, -2.0F, -2.0F, 12.0F, 4.0F, 4.0F, new CubeDeformation(0.0F, -0.3F, -0.3F))
                .texOffs(104, 76).addBox(-8.0F, -3.1F, -1.0F, 6.0F, 2.0F, 2.0F, new CubeDeformation(0.0F, -0.3F, -0.1F)),
                PartPose.offsetAndRotation(-5.2F, 12.5F, -6.0F, 0.0F, -0.66F, 0.62F));
        legR0.addOrReplaceChild("tibiaR0", CubeListBuilder.create()
                .texOffs(90, 69).addBox(-13.0F, -1.5F, -1.5F, 13.0F, 3.0F, 3.0F, new CubeDeformation(0.0F, -0.3F, -0.3F))
                .texOffs(72, 82).addBox(-9.0F, -2.2F, -0.5F, 6.0F, 1.0F, 1.0F)
                .texOffs(120, 76).addBox(-20.0F, -1.0F, -1.0F, 8.0F, 2.0F, 2.0F, new CubeDeformation(0.0F, -0.4F, -0.4F))
                .texOffs(240, 53).addBox(-2.0F, -2.0F, -2.0F, 4.0F, 4.0F, 4.0F, new CubeDeformation(-0.2F, -0.1F, -0.1F)),
                PartPose.offsetAndRotation(-10.5F, 0.0F, 0.0F, 0.0F, 0.0F, -1.8F));
        PartDefinition legR1 = root.addOrReplaceChild("legR1", CubeListBuilder.create()
                .texOffs(0, 61).addBox(-11.0F, -2.0F, -2.0F, 12.0F, 4.0F, 4.0F, new CubeDeformation(0.0F, -0.3F, -0.3F))
                .texOffs(140, 76).addBox(-8.0F, -3.1F, -1.0F, 6.0F, 2.0F, 2.0F, new CubeDeformation(0.0F, -0.3F, -0.1F)),
                PartPose.offsetAndRotation(-5.2F, 12.5F, 1.0F, 0.0F, 0.04F, 0.62F));
        legR1.addOrReplaceChild("tibiaR1", CubeListBuilder.create()
                .texOffs(122, 69).addBox(-13.0F, -1.5F, -1.5F, 13.0F, 3.0F, 3.0F, new CubeDeformation(0.0F, -0.3F, -0.3F))
                .texOffs(86, 82).addBox(-9.0F, -2.2F, -0.5F, 6.0F, 1.0F, 1.0F)
                .texOffs(156, 76).addBox(-20.0F, -1.0F, -1.0F, 8.0F, 2.0F, 2.0F, new CubeDeformation(0.0F, -0.4F, -0.4F))
                .texOffs(32, 61).addBox(-2.0F, -2.0F, -2.0F, 4.0F, 4.0F, 4.0F, new CubeDeformation(-0.2F, -0.1F, -0.1F)),
                PartPose.offsetAndRotation(-10.5F, 0.0F, 0.0F, 0.0F, 0.0F, -1.8F));
        PartDefinition legR2 = root.addOrReplaceChild("legR2", CubeListBuilder.create()
                .texOffs(48, 61).addBox(-11.0F, -2.0F, -2.0F, 12.0F, 4.0F, 4.0F, new CubeDeformation(0.0F, -0.3F, -0.3F))
                .texOffs(176, 76).addBox(-8.0F, -3.1F, -1.0F, 6.0F, 2.0F, 2.0F, new CubeDeformation(0.0F, -0.3F, -0.1F)),
                PartPose.offsetAndRotation(-5.2F, 12.5F, 8.0F, 0.0F, 0.72F, 0.62F));
        legR2.addOrReplaceChild("tibiaR2", CubeListBuilder.create()
                .texOffs(154, 69).addBox(-13.0F, -1.5F, -1.5F, 13.0F, 3.0F, 3.0F, new CubeDeformation(0.0F, -0.3F, -0.3F))
                .texOffs(100, 82).addBox(-9.0F, -2.2F, -0.5F, 6.0F, 1.0F, 1.0F)
                .texOffs(192, 76).addBox(-20.0F, -1.0F, -1.0F, 8.0F, 2.0F, 2.0F, new CubeDeformation(0.0F, -0.4F, -0.4F))
                .texOffs(80, 61).addBox(-2.0F, -2.0F, -2.0F, 4.0F, 4.0F, 4.0F, new CubeDeformation(-0.2F, -0.1F, -0.1F)),
                PartPose.offsetAndRotation(-10.5F, 0.0F, 0.0F, 0.0F, 0.0F, -1.8F));
        PartDefinition legL0 = root.addOrReplaceChild("legL0", CubeListBuilder.create()
                .texOffs(96, 61).addBox(-1.0F, -2.0F, -2.0F, 12.0F, 4.0F, 4.0F, new CubeDeformation(0.0F, -0.3F, -0.3F))
                .texOffs(212, 76).addBox(2.0F, -3.1F, -1.0F, 6.0F, 2.0F, 2.0F, new CubeDeformation(0.0F, -0.3F, -0.1F)),
                PartPose.offsetAndRotation(5.2F, 12.5F, -6.0F, 0.0F, 0.66F, -0.62F));
        legL0.addOrReplaceChild("tibiaL0", CubeListBuilder.create()
                .texOffs(186, 69).addBox(0.0F, -1.5F, -1.5F, 13.0F, 3.0F, 3.0F, new CubeDeformation(0.0F, -0.3F, -0.3F))
                .texOffs(114, 82).addBox(3.0F, -2.2F, -0.5F, 6.0F, 1.0F, 1.0F)
                .texOffs(228, 76).addBox(12.0F, -1.0F, -1.0F, 8.0F, 2.0F, 2.0F, new CubeDeformation(0.0F, -0.4F, -0.4F))
                .texOffs(128, 61).addBox(-2.0F, -2.0F, -2.0F, 4.0F, 4.0F, 4.0F, new CubeDeformation(-0.2F, -0.1F, -0.1F)),
                PartPose.offsetAndRotation(10.5F, 0.0F, 0.0F, 0.0F, 0.0F, 1.8F));
        PartDefinition legL1 = root.addOrReplaceChild("legL1", CubeListBuilder.create()
                .texOffs(144, 61).addBox(-1.0F, -2.0F, -2.0F, 12.0F, 4.0F, 4.0F, new CubeDeformation(0.0F, -0.3F, -0.3F))
                .texOffs(0, 82).addBox(2.0F, -3.1F, -1.0F, 6.0F, 2.0F, 2.0F, new CubeDeformation(0.0F, -0.3F, -0.1F)),
                PartPose.offsetAndRotation(5.2F, 12.5F, 1.0F, 0.0F, -0.04F, -0.62F));
        legL1.addOrReplaceChild("tibiaL1", CubeListBuilder.create()
                .texOffs(218, 69).addBox(0.0F, -1.5F, -1.5F, 13.0F, 3.0F, 3.0F, new CubeDeformation(0.0F, -0.3F, -0.3F))
                .texOffs(128, 82).addBox(3.0F, -2.2F, -0.5F, 6.0F, 1.0F, 1.0F)
                .texOffs(16, 82).addBox(12.0F, -1.0F, -1.0F, 8.0F, 2.0F, 2.0F, new CubeDeformation(0.0F, -0.4F, -0.4F))
                .texOffs(176, 61).addBox(-2.0F, -2.0F, -2.0F, 4.0F, 4.0F, 4.0F, new CubeDeformation(-0.2F, -0.1F, -0.1F)),
                PartPose.offsetAndRotation(10.5F, 0.0F, 0.0F, 0.0F, 0.0F, 1.8F));
        PartDefinition legL2 = root.addOrReplaceChild("legL2", CubeListBuilder.create()
                .texOffs(192, 61).addBox(-1.0F, -2.0F, -2.0F, 12.0F, 4.0F, 4.0F, new CubeDeformation(0.0F, -0.3F, -0.3F))
                .texOffs(36, 82).addBox(2.0F, -3.1F, -1.0F, 6.0F, 2.0F, 2.0F, new CubeDeformation(0.0F, -0.3F, -0.1F)),
                PartPose.offsetAndRotation(5.2F, 12.5F, 8.0F, 0.0F, -0.72F, -0.62F));
        legL2.addOrReplaceChild("tibiaL2", CubeListBuilder.create()
                .texOffs(0, 76).addBox(0.0F, -1.5F, -1.5F, 13.0F, 3.0F, 3.0F, new CubeDeformation(0.0F, -0.3F, -0.3F))
                .texOffs(142, 82).addBox(3.0F, -2.2F, -0.5F, 6.0F, 1.0F, 1.0F)
                .texOffs(52, 82).addBox(12.0F, -1.0F, -1.0F, 8.0F, 2.0F, 2.0F, new CubeDeformation(0.0F, -0.4F, -0.4F))
                .texOffs(224, 61).addBox(-2.0F, -2.0F, -2.0F, 4.0F, 4.0F, 4.0F, new CubeDeformation(-0.2F, -0.1F, -0.1F)),
                PartPose.offsetAndRotation(10.5F, 0.0F, 0.0F, 0.0F, 0.0F, 1.8F));
        return LayerDefinition.create(mesh, 256, 128);
    }
}
