package com.junction.armorcalc.mixin;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraftforge.common.ISpecialArmor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.junction.armorcalc.ArmorConfig;

/**
 * Redirects the ApplyArmor call inside EntityPlayer.damageEntity.
 *
 * When armor >= 25, ApplyArmor returns <= 0 and damageEntity exits early
 * before reaching applyPotionDamageCalculations (our overwrite).
 *
 * By redirecting ApplyArmor, we can force a sentinel return value
 * (Float.MIN_VALUE) when vanilla would return <= 0, bypassing the early
 * exit so applyPotionDamageCalculations is always reached.
 */
@Mixin(EntityPlayer.class)
public abstract class MixinEntityPlayer extends EntityLivingBase {

    public MixinEntityPlayer(World world) {
        super(world);
    }

    @Redirect(
        method = "damageEntity",
        at = @At(
            value = "INVOKE",
            target = "net/minecraftforge/common/ISpecialArmor$ArmorProperties.ApplyArmor(Lnet/minecraft/entity/EntityLivingBase;[Lnet/minecraft/item/ItemStack;Lnet/minecraft/util/DamageSource;D)F",
            remap = false))
    protected float redirectApplyArmor(EntityLivingBase entity, ItemStack[] inventory, DamageSource source,
        double damage) {
        float result = ISpecialArmor.ArmorProperties.ApplyArmor(entity, inventory, source, damage);

        if (ArmorConfig.formulaMode == ArmorConfig.FormulaMode.VANILLA) return result;

        // If fully absorbed, return sentinel so damageEntity doesn't early-return
        if (result <= 0.0f) {
            return Float.MIN_VALUE;
        }
        return result;
    }
}
