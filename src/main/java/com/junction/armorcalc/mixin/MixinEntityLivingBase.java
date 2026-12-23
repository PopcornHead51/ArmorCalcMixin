package com.junction.armorcalc.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeHooks;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.junction.armorcalc.ArmorCalcMixin;
import com.junction.armorcalc.ArmorConfig;

@Mixin(EntityLivingBase.class)
public abstract class MixinEntityLivingBase extends Entity {

    public MixinEntityLivingBase(World world) {
        super(world);
    }

    float armorcalcmixin_rawDamage;

    @Inject(method = "attackEntityFrom", at = @At("HEAD"))
    protected void attackEntityFrom_head(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (!source.isUnblockable()) {
            armorcalcmixin_rawDamage = amount;
        }
    }

    /**
     * Redirect onLivingHurt in EntityLivingBase.damageEntity.
     *
     * onLivingHurt fires first (LivingHurtEvent). Something in the modpack
     * subscribes to this event for armored mobs and returns <= 0, causing
     * damageEntity to early-return before reaching applyArmorCalculations.
     *
     * We call onLivingHurt normally, but if it returns <= 0 and our formula
     * is active, we return a tiny positive value so execution continues.
     * Our formula in applyPotionDamageCalculations uses storedRaw anyway,
     * so the exact value here doesn't matter as long as it's > 0.
     */
    @Redirect(
        method = "damageEntity",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraftforge/common/ForgeHooks;onLivingHurt(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/util/DamageSource;F)F",
            remap = false))
    protected float redirectOnLivingHurt(EntityLivingBase entity, DamageSource source, float amount) {
        float result = ForgeHooks.onLivingHurt(entity, source, amount);
        if (ArmorConfig.formulaMode != ArmorConfig.FormulaMode.VANILLA && result <= 0.0f && !source.isUnblockable()) {
            return Float.MIN_VALUE;
        }
        return result;
    }

    @Redirect(
        method = "damageEntity",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/EntityLivingBase;applyArmorCalculations(Lnet/minecraft/util/DamageSource;F)F"))
    protected float redirectApplyArmorCalc(EntityLivingBase self, DamageSource source, float damage) {
        // Must come first: applyPotionDamageCalculations passes unblockable damage
        // (burning, poison, fall, drowning, void...) through as-is, so returning the
        // sentinel here would reduce it to effectively zero.
        if (source.isUnblockable()) return damage;
        if (ArmorConfig.formulaMode != ArmorConfig.FormulaMode.VANILLA) {
            return Float.MIN_VALUE;
        }
        int armor = self.getTotalArmorValue();
        return damage * (25 - armor) / 25.0f;
    }

    /**
     * @author armorcalcmixin
     * @reason Replace vanilla (25-armor)/25 armor formula with configurable curve.
     */
    @Overwrite
    protected float applyPotionDamageCalculations(DamageSource source, float damage) {
        if (source.isUnblockable()) {
            return damage;
        }

        EntityLivingBase self = (EntityLivingBase) (Object) this;
        int armor = self.getTotalArmorValue();

        float result;

        if (ArmorConfig.formulaMode == ArmorConfig.FormulaMode.VANILLA) {
            result = Math.max(damage, 0.0f);
        } else if (armor <= 0) {
            result = armorcalcmixin_rawDamage;
        } else {
            float raw = armorcalcmixin_rawDamage;
            float scale = ArmorConfig.scale;
            float floor = ArmorConfig.minIncomingPercent;

            switch (ArmorConfig.formulaMode) {
                case HYPERBOLIC:
                    result = raw / (1.0f + armor * scale);
                    break;
                case EXPONENTIAL:
                    result = raw * (float) Math.exp(-armor * scale);
                    break;
                case LOGARITHMIC: {
                    float factor = 1.0f - (float) Math.log(1.0 + armor) * scale;
                    result = raw * Math.max(floor, factor);
                    break;
                }
                case SQRT: {
                    float factor = 1.0f - (float) Math.sqrt(armor) * scale;
                    result = raw * Math.max(floor, factor);
                    break;
                }
                default:
                    result = Math.max(damage, 0.0f);
            }
        }

        if (self.isPotionActive(net.minecraft.potion.Potion.resistance)) {
            int level = self.getActivePotionEffect(net.minecraft.potion.Potion.resistance)
                .getAmplifier() + 1;
            result = result * (1.0f - Math.min(level * 0.2f, 1.0f));
        }

        result = Math.max(result, 0.0f);

        if (ArmorConfig.debugLog) {
            ArmorCalcMixin.LOG.info(
                "[ArmorCalcMixin] entity={} armor={} raw={} result={}",
                self.getClass()
                    .getSimpleName(),
                armor,
                armorcalcmixin_rawDamage,
                result);
        }

        return result;
    }
}
