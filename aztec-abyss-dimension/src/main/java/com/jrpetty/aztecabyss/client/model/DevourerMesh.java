package com.jrpetty.aztecabyss.client.model;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * The Devourer: Mictlantecuhtli, who keeps the dead.
 *
 * <p>Written by {@code tools/art/creatures.py} together with its texture: change
 * the shape there and run it again, not here.
 */
public final class DevourerMesh {

    private DevourerMesh() {
    }

    public static LayerDefinition create() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition torso = root.addOrReplaceChild("torso", CubeListBuilder.create()
                .texOffs(76, 83).addBox(-7.0F, -3.0F, -4.0F, 14.0F, 4.0F, 8.0F, new CubeDeformation(-0.4F, 0.0F, 0.0F))
                .texOffs(120, 67).addBox(-7.0F, -2.3F, -5.0F, 14.0F, 3.0F, 10.0F, new CubeDeformation(0.0F, -0.3F, -0.4F))
                .texOffs(68, 67).addBox(-2.0F, -13.4F, -1.2F, 4.0F, 11.0F, 4.0F, new CubeDeformation(-0.4F, 0.0F, -0.4F))
                .texOffs(110, 0).addBox(-8.0F, -25.0F, -5.0F, 16.0F, 13.0F, 10.0F, new CubeDeformation(-0.4F, 0.0F, 0.0F))
                .texOffs(144, 47).addBox(-10.0F, -27.2F, -6.0F, 20.0F, 4.0F, 12.0F, new CubeDeformation(0.0F, -0.2F, -0.2F))
                .texOffs(84, 116).addBox(-6.5F, -26.4F, -7.1F, 13.0F, 3.0F, 2.0F, new CubeDeformation(-0.1F, 0.0F, -0.3F)),
                PartPose.offsetAndRotation(0.0F, 3.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition head = torso.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(172, 0).addBox(-5.5F, -11.6F, -6.0F, 11.0F, 10.0F, 11.0F)
                .texOffs(72, 96).addBox(-4.5F, -2.3F, -6.6F, 9.0F, 3.0F, 8.0F, new CubeDeformation(-0.1F, -0.3F, 0.0F))
                .texOffs(168, 67).addBox(-6.0F, -12.7F, -4.6F, 12.0F, 3.0F, 10.0F, new CubeDeformation(0.0F, -0.3F, 0.0F))
                .texOffs(120, 83).addBox(-7.8F, -8.0F, -2.6F, 2.0F, 6.0F, 6.0F, new CubeDeformation(-0.2F, 0.0F, 0.0F))
                .texOffs(136, 83).addBox(5.8F, -8.0F, -2.6F, 2.0F, 6.0F, 6.0F, new CubeDeformation(-0.2F, 0.0F, 0.0F)),
                PartPose.offsetAndRotation(0.0F, -26.0F, -2.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition crest = head.addOrReplaceChild("crest", CubeListBuilder.create()
                .texOffs(28, 108).addBox(-4.0F, -3.0F, -1.6F, 8.0F, 4.0F, 3.0F),
                PartPose.offsetAndRotation(0.0F, -10.0F, 2.5F, 0.1F, 0.0F, 0.0F));
        crest.addOrReplaceChild("plume0", CubeListBuilder.create()
                .texOffs(124, 47).addBox(-2.0F, -16.0F, -0.1F, 4.0F, 16.0F, 1.0F, new CubeDeformation(-0.2F, 0.0F, -0.1F))
                .texOffs(50, 108).addBox(-2.5F, -4.7F, -0.6F, 5.0F, 5.0F, 2.0F, new CubeDeformation(-0.4F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -1.45F));
        crest.addOrReplaceChild("plume1", CubeListBuilder.create()
                .texOffs(104, 47).addBox(-2.0F, -17.0F, -0.1F, 4.0F, 17.0F, 1.0F, new CubeDeformation(-0.2F, 0.0F, -0.1F))
                .texOffs(64, 108).addBox(-2.5F, -4.7F, -0.6F, 5.0F, 5.0F, 2.0F, new CubeDeformation(-0.4F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -1.16F));
        crest.addOrReplaceChild("plume2", CubeListBuilder.create()
                .texOffs(32, 47).addBox(-2.0F, -18.0F, -0.1F, 4.0F, 18.0F, 1.0F, new CubeDeformation(-0.2F, 0.0F, -0.1F))
                .texOffs(78, 108).addBox(-2.5F, -4.7F, -0.6F, 5.0F, 5.0F, 2.0F, new CubeDeformation(-0.4F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -0.87F));
        crest.addOrReplaceChild("plume3", CubeListBuilder.create()
                .texOffs(236, 0).addBox(-2.0F, -19.0F, -0.1F, 4.0F, 19.0F, 1.0F, new CubeDeformation(-0.2F, 0.0F, -0.1F))
                .texOffs(92, 108).addBox(-2.5F, -4.7F, -0.6F, 5.0F, 5.0F, 2.0F, new CubeDeformation(-0.4F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -0.58F));
        crest.addOrReplaceChild("plume4", CubeListBuilder.create()
                .texOffs(216, 0).addBox(-2.0F, -20.0F, -0.1F, 4.0F, 20.0F, 1.0F, new CubeDeformation(-0.2F, 0.0F, -0.1F))
                .texOffs(106, 108).addBox(-2.5F, -4.7F, -0.6F, 5.0F, 5.0F, 2.0F, new CubeDeformation(-0.4F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -0.29F));
        crest.addOrReplaceChild("plume5", CubeListBuilder.create()
                .texOffs(162, 0).addBox(-2.0F, -21.0F, -0.1F, 4.0F, 21.0F, 1.0F, new CubeDeformation(-0.2F, 0.0F, -0.1F))
                .texOffs(120, 108).addBox(-2.5F, -4.7F, -0.6F, 5.0F, 5.0F, 2.0F, new CubeDeformation(-0.4F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        crest.addOrReplaceChild("plume6", CubeListBuilder.create()
                .texOffs(226, 0).addBox(-2.0F, -20.0F, -0.1F, 4.0F, 20.0F, 1.0F, new CubeDeformation(-0.2F, 0.0F, -0.1F))
                .texOffs(134, 108).addBox(-2.5F, -4.7F, -0.6F, 5.0F, 5.0F, 2.0F, new CubeDeformation(-0.4F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.29F));
        crest.addOrReplaceChild("plume7", CubeListBuilder.create()
                .texOffs(246, 0).addBox(-2.0F, -19.0F, -0.1F, 4.0F, 19.0F, 1.0F, new CubeDeformation(-0.2F, 0.0F, -0.1F))
                .texOffs(148, 108).addBox(-2.5F, -4.7F, -0.6F, 5.0F, 5.0F, 2.0F, new CubeDeformation(-0.4F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.58F));
        crest.addOrReplaceChild("plume8", CubeListBuilder.create()
                .texOffs(42, 47).addBox(-2.0F, -18.0F, -0.1F, 4.0F, 18.0F, 1.0F, new CubeDeformation(-0.2F, 0.0F, -0.1F))
                .texOffs(162, 108).addBox(-2.5F, -4.7F, -0.6F, 5.0F, 5.0F, 2.0F, new CubeDeformation(-0.4F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.87F));
        crest.addOrReplaceChild("plume9", CubeListBuilder.create()
                .texOffs(114, 47).addBox(-2.0F, -17.0F, -0.1F, 4.0F, 17.0F, 1.0F, new CubeDeformation(-0.2F, 0.0F, -0.1F))
                .texOffs(176, 108).addBox(-2.5F, -4.7F, -0.6F, 5.0F, 5.0F, 2.0F, new CubeDeformation(-0.4F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.16F));
        crest.addOrReplaceChild("plume10", CubeListBuilder.create()
                .texOffs(134, 47).addBox(-2.0F, -16.0F, -0.1F, 4.0F, 16.0F, 1.0F, new CubeDeformation(-0.2F, 0.0F, -0.1F))
                .texOffs(190, 108).addBox(-2.5F, -4.7F, -0.6F, 5.0F, 5.0F, 2.0F, new CubeDeformation(-0.4F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.45F));
        crest.addOrReplaceChild("down0", CubeListBuilder.create()
                .texOffs(212, 67).addBox(-2.0F, -12.0F, -0.1F, 4.0F, 12.0F, 1.0F, new CubeDeformation(-0.4F, 0.0F, -0.1F))
                .texOffs(204, 108).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(-0.1F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, -1.0F, 0.0F, 0.0F, -1.2F));
        crest.addOrReplaceChild("down1", CubeListBuilder.create()
                .texOffs(222, 67).addBox(-2.0F, -12.0F, -0.1F, 4.0F, 12.0F, 1.0F, new CubeDeformation(-0.4F, 0.0F, -0.1F))
                .texOffs(216, 108).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(-0.1F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, -1.0F, 0.0F, 0.0F, -0.8571F));
        crest.addOrReplaceChild("down2", CubeListBuilder.create()
                .texOffs(232, 67).addBox(-2.0F, -12.0F, -0.1F, 4.0F, 12.0F, 1.0F, new CubeDeformation(-0.4F, 0.0F, -0.1F))
                .texOffs(228, 108).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(-0.1F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, -1.0F, 0.0F, 0.0F, -0.5143F));
        crest.addOrReplaceChild("down3", CubeListBuilder.create()
                .texOffs(242, 67).addBox(-2.0F, -12.0F, -0.1F, 4.0F, 12.0F, 1.0F, new CubeDeformation(-0.4F, 0.0F, -0.1F))
                .texOffs(240, 108).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(-0.1F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, -1.0F, 0.0F, 0.0F, -0.1714F));
        crest.addOrReplaceChild("down4", CubeListBuilder.create()
                .texOffs(0, 83).addBox(-2.0F, -12.0F, -0.1F, 4.0F, 12.0F, 1.0F, new CubeDeformation(-0.4F, 0.0F, -0.1F))
                .texOffs(0, 116).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(-0.1F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, -1.0F, 0.0F, 0.0F, 0.1714F));
        crest.addOrReplaceChild("down5", CubeListBuilder.create()
                .texOffs(10, 83).addBox(-2.0F, -12.0F, -0.1F, 4.0F, 12.0F, 1.0F, new CubeDeformation(-0.4F, 0.0F, -0.1F))
                .texOffs(12, 116).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(-0.1F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, -1.0F, 0.0F, 0.0F, 0.5143F));
        crest.addOrReplaceChild("down6", CubeListBuilder.create()
                .texOffs(20, 83).addBox(-2.0F, -12.0F, -0.1F, 4.0F, 12.0F, 1.0F, new CubeDeformation(-0.4F, 0.0F, -0.1F))
                .texOffs(24, 116).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(-0.1F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, -1.0F, 0.0F, 0.0F, 0.8571F));
        crest.addOrReplaceChild("down7", CubeListBuilder.create()
                .texOffs(30, 83).addBox(-2.0F, -12.0F, -0.1F, 4.0F, 12.0F, 1.0F, new CubeDeformation(-0.4F, 0.0F, -0.1F))
                .texOffs(36, 116).addBox(-2.0F, -4.7F, -0.6F, 4.0F, 5.0F, 2.0F, new CubeDeformation(-0.1F, -0.3F, -0.25F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, -1.0F, 0.0F, 0.0F, 1.2F));
        head.addOrReplaceChild("jaw", CubeListBuilder.create()
                .texOffs(106, 96).addBox(-4.0F, -0.2F, -7.0F, 8.0F, 3.0F, 8.0F, new CubeDeformation(0.0F, -0.2F, 0.0F))
                .texOffs(194, 96).addBox(-4.0F, -1.7F, -7.0F, 8.0F, 2.0F, 6.0F, new CubeDeformation(-0.2F, -0.1F, 0.0F)),
                PartPose.offsetAndRotation(0.0F, -0.4F, 1.0F, 0.22F, 0.0F, 0.0F));
        PartDefinition armR = torso.addOrReplaceChild("armR", CubeListBuilder.create()
                .texOffs(0, 47).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 16.0F, 4.0F, new CubeDeformation(-0.2F, 0.0F, -0.2F))
                .texOffs(208, 47).addBox(-4.4F, -4.3F, -5.0F, 8.0F, 6.0F, 10.0F, new CubeDeformation(0.0F, -0.3F, -0.4F))
                .texOffs(152, 83).addBox(-5.0F, -4.6F, -5.0F, 9.0F, 2.0F, 10.0F, new CubeDeformation(-0.2F, 0.0F, 0.0F))
                .texOffs(40, 83).addBox(-4.5F, 1.0F, -4.2F, 8.0F, 12.0F, 1.0F, new CubeDeformation(-0.3F, 0.0F, 0.0F))
                .texOffs(84, 67).addBox(-4.5F, 1.0F, 3.4F, 8.0F, 14.0F, 1.0F, new CubeDeformation(-0.3F, 0.0F, 0.0F)),
                PartPose.offsetAndRotation(-10.5F, -23.0F, 0.0F, 0.12F, 0.0F, 0.2F));
        PartDefinition foreR = armR.addOrReplaceChild("foreR", CubeListBuilder.create()
                .texOffs(52, 47).addBox(-1.9F, -0.6F, -1.5F, 2.0F, 16.0F, 3.0F, new CubeDeformation(-0.3F, 0.0F, -0.3F))
                .texOffs(62, 47).addBox(0.1F, -0.6F, -1.5F, 2.0F, 16.0F, 3.0F, new CubeDeformation(-0.3F, 0.0F, -0.3F))
                .texOffs(48, 116).addBox(-2.5F, 10.0F, -2.0F, 5.0F, 3.0F, 4.0F, new CubeDeformation(-0.3F, 0.0F, 0.0F)),
                PartPose.offsetAndRotation(0.0F, 15.0F, 0.0F, -0.55F, 0.0F, 0.0F));
        foreR.addOrReplaceChild("handR", CubeListBuilder.create()
                .texOffs(222, 96).addBox(-2.5F, 0.0F, -2.7F, 5.0F, 3.0F, 5.0F, new CubeDeformation(-0.1F, 0.0F, -0.3F))
                .texOffs(190, 83).addBox(-2.65F, 2.15F, -2.85F, 2.0F, 10.0F, 2.0F, new CubeDeformation(-0.45F, -0.25F, -0.45F))
                .texOffs(198, 83).addBox(-1.05F, 2.15F, -3.25F, 2.0F, 10.0F, 2.0F, new CubeDeformation(-0.45F, -0.25F, -0.45F))
                .texOffs(206, 83).addBox(0.55F, 2.15F, -2.85F, 2.0F, 10.0F, 2.0F, new CubeDeformation(-0.45F, -0.25F, -0.45F))
                .texOffs(242, 96).addBox(-1.05F, 1.4F, 1.15F, 2.0F, 6.0F, 2.0F, new CubeDeformation(-0.45F, 0.0F, -0.45F)),
                PartPose.offsetAndRotation(0.0F, 15.0F, 0.0F, -0.25F, 0.0F, 0.0F));
        PartDefinition armL = torso.addOrReplaceChild("armL", CubeListBuilder.create()
                .texOffs(16, 47).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 16.0F, 4.0F, new CubeDeformation(-0.2F, 0.0F, -0.2F))
                .texOffs(0, 67).addBox(-3.6F, -4.3F, -5.0F, 8.0F, 6.0F, 10.0F, new CubeDeformation(0.0F, -0.3F, -0.4F))
                .texOffs(214, 83).addBox(-4.0F, -4.6F, -5.0F, 9.0F, 2.0F, 10.0F, new CubeDeformation(-0.2F, 0.0F, 0.0F))
                .texOffs(58, 83).addBox(-3.5F, 1.0F, -4.2F, 8.0F, 12.0F, 1.0F, new CubeDeformation(-0.3F, 0.0F, 0.0F))
                .texOffs(102, 67).addBox(-3.5F, 1.0F, 3.4F, 8.0F, 14.0F, 1.0F, new CubeDeformation(-0.3F, 0.0F, 0.0F)),
                PartPose.offsetAndRotation(10.5F, -23.0F, 0.0F, 0.12F, 0.0F, -0.2F));
        PartDefinition foreL = armL.addOrReplaceChild("foreL", CubeListBuilder.create()
                .texOffs(72, 47).addBox(-0.1F, -0.6F, -1.5F, 2.0F, 16.0F, 3.0F, new CubeDeformation(-0.3F, 0.0F, -0.3F))
                .texOffs(82, 47).addBox(-2.1F, -0.6F, -1.5F, 2.0F, 16.0F, 3.0F, new CubeDeformation(-0.3F, 0.0F, -0.3F))
                .texOffs(66, 116).addBox(-2.5F, 10.0F, -2.0F, 5.0F, 3.0F, 4.0F, new CubeDeformation(-0.3F, 0.0F, 0.0F)),
                PartPose.offsetAndRotation(0.0F, 15.0F, 0.0F, -0.55F, 0.0F, 0.0F));
        foreL.addOrReplaceChild("handL", CubeListBuilder.create()
                .texOffs(0, 108).addBox(-2.5F, 0.0F, -2.7F, 5.0F, 3.0F, 5.0F, new CubeDeformation(-0.1F, 0.0F, -0.3F))
                .texOffs(0, 96).addBox(0.65F, 2.15F, -2.85F, 2.0F, 10.0F, 2.0F, new CubeDeformation(-0.45F, -0.25F, -0.45F))
                .texOffs(8, 96).addBox(-0.95F, 2.15F, -3.25F, 2.0F, 10.0F, 2.0F, new CubeDeformation(-0.45F, -0.25F, -0.45F))
                .texOffs(16, 96).addBox(-2.55F, 2.15F, -2.85F, 2.0F, 10.0F, 2.0F, new CubeDeformation(-0.45F, -0.25F, -0.45F))
                .texOffs(20, 108).addBox(-0.95F, 1.4F, 1.15F, 2.0F, 6.0F, 2.0F, new CubeDeformation(-0.45F, 0.0F, -0.45F)),
                PartPose.offsetAndRotation(0.0F, 15.0F, 0.0F, -0.25F, 0.0F, 0.0F));
        torso.addOrReplaceChild("heart", CubeListBuilder.create()
                .texOffs(24, 96).addBox(-3.0F, -3.0F, -3.0F, 6.0F, 6.0F, 6.0F, new CubeDeformation(-0.4F, -0.4F, -0.4F)),
                PartPose.offsetAndRotation(0.0F, -18.5F, 0.0F, 0.0F, 0.0F, 0.0F));
        torso.addOrReplaceChild("robeF", CubeListBuilder.create()
                .texOffs(82, 0).addBox(-6.5F, 0.0F, -0.5F, 13.0F, 25.0F, 1.0F)
                .texOffs(92, 47).addBox(-2.5F, 0.0F, -1.1F, 5.0F, 18.0F, 1.0F, new CubeDeformation(-0.3F, 0.0F, 0.0F)),
                PartPose.offsetAndRotation(0.0F, -1.0F, -4.4F, 0.0F, 0.0F, 0.0F));
        torso.addOrReplaceChild("robeB", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-10.0F, 0.0F, 0.0F, 20.0F, 46.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, -23.0F, 5.6F, 0.06F, 0.0F, 0.0F));
        torso.addOrReplaceChild("robeSR", CubeListBuilder.create()
                .texOffs(42, 0).addBox(-0.5F, 0.0F, -4.4F, 1.0F, 22.0F, 9.0F),
                PartPose.offsetAndRotation(-7.0F, -1.0F, 0.0F, 0.0F, 0.0F, 0.05F));
        torso.addOrReplaceChild("robeSL", CubeListBuilder.create()
                .texOffs(62, 0).addBox(-0.5F, 0.0F, -4.4F, 1.0F, 22.0F, 9.0F),
                PartPose.offsetAndRotation(7.0F, -1.0F, 0.0F, 0.0F, 0.0F, -0.05F));
        PartDefinition legR = root.addOrReplaceChild("legR", CubeListBuilder.create()
                .texOffs(36, 67).addBox(-2.0F, -0.2F, -2.0F, 4.0F, 12.0F, 4.0F, new CubeDeformation(-0.2F, -0.2F, -0.2F)),
                PartPose.offsetAndRotation(-3.8F, 4.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        legR.addOrReplaceChild("shinR", CubeListBuilder.create()
                .texOffs(48, 96).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 9.0F, 3.0F)
                .texOffs(138, 96).addBox(-3.0F, 8.0F, -6.0F, 6.0F, 2.0F, 8.0F, new CubeDeformation(-0.4F, 0.0F, 0.0F)),
                PartPose.offsetAndRotation(0.0F, 11.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition legL = root.addOrReplaceChild("legL", CubeListBuilder.create()
                .texOffs(52, 67).addBox(-2.0F, -0.2F, -2.0F, 4.0F, 12.0F, 4.0F, new CubeDeformation(-0.2F, -0.2F, -0.2F)),
                PartPose.offsetAndRotation(3.8F, 4.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        legL.addOrReplaceChild("shinL", CubeListBuilder.create()
                .texOffs(60, 96).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 9.0F, 3.0F)
                .texOffs(166, 96).addBox(-3.0F, 8.0F, -6.0F, 6.0F, 2.0F, 8.0F, new CubeDeformation(-0.4F, 0.0F, 0.0F)),
                PartPose.offsetAndRotation(0.0F, 11.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, 256, 128);
    }
}
