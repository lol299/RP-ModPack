package fr.rp.epeeflottante;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;

/** Competence Pilleur. Agit sur la table de butin : ce qu'une creature a ramasse ou porte n'est jamais duplique. */
public final class Butin extends LootModifier {
    static final Codec<Butin> CODEC = RecordCodecBuilder.create(i -> codecStart(i).apply(i, Butin::new));

    private Butin(LootItemCondition[] conditions) { super(conditions); }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> butin, LootContext c) {
        DamageSource source = c.getParamOrNull(LootContextParams.DAMAGE_SOURCE);
        if (source == null || !(c.getParamOrNull(LootContextParams.THIS_ENTITY) instanceof LivingEntity e)) return butin;
        double part = Combat.butin(e, source);
        if (part <= 0) return butin;
        for (ItemStack p : butin) {
            if (p.getMaxStackSize() == 1 || p.hasTag()) continue;
            double plus = p.getCount() * part;
            int n = (int) plus + (c.getRandom().nextDouble() < plus - (int) plus ? 1 : 0);
            p.setCount(Math.min(p.getMaxStackSize(), p.getCount() + n));
        }
        return butin;
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() { return CODEC; }
}
