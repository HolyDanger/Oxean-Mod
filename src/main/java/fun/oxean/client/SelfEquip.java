package fun.oxean.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimPattern;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The local player's own cosmetic armour / wings / trims (SELF_EQUIP). The server never sends them as equipment to
 * the wearer, so nothing appears in his inventory; here they only go into this frame's render state, which the
 * vanilla armour and wings layers then draw in F5. Empty real slots get the cosmetic piece; real armour keeps its
 * item and only gets the cosmetic trim as a visual copy.
 */
public final class SelfEquip {
    record Spec(String asset, String trimPattern, String trimMaterial) {}

    /** slot index (0 head, 1 chest, 2 legs, 3 feet) -> spec; written on the client thread, read on the render thread */
    static volatile Spec[] specs = new Spec[4];
    private static final Map<String, ItemStack> CACHE = new HashMap<>();

    private SelfEquip() {}

    static void clear() {
        specs = new Spec[4];
        CACHE.clear();
    }

    static void set(Spec[] s) {
        specs = s;
        CACHE.clear();
    }

    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    /** End of AvatarRenderer#extractRenderState, local player only. */
    public static void apply(Avatar entity, AvatarRenderState state) {
        Minecraft mc = Minecraft.getInstance();
        if (!Protocol.welcomed || mc.player == null || entity != mc.player) return;
        Spec[] s = specs;
        for (int i = 0; i < 4; i++) {
            Spec sp = s[i];
            if (sp == null) continue;
            ItemStack current = get(state, i);
            ItemStack out = current;
            if (current.isEmpty() && !sp.asset().isEmpty()) out = piece(entity, i, sp);
            else if (!current.isEmpty() && !sp.trimPattern().isEmpty()) out = trimmed(entity, current, sp);
            if (out != current) put(state, i, out);
        }
    }

    private static ItemStack get(AvatarRenderState st, int i) {
        return switch (i) {
            case 0 -> st.headEquipment;
            case 1 -> st.chestEquipment;
            case 2 -> st.legsEquipment;
            default -> st.feetEquipment;
        };
    }

    private static void put(AvatarRenderState st, int i, ItemStack it) {
        switch (i) {
            case 0 -> st.headEquipment = it;
            case 1 -> st.chestEquipment = it;
            case 2 -> st.legsEquipment = it;
            default -> st.feetEquipment = it;
        }
    }

    private static ItemStack piece(Avatar entity, int i, Spec sp) {
        String k = i + "|" + sp.asset() + "|" + sp.trimPattern() + "|" + sp.trimMaterial();
        ItemStack cached = CACHE.get(k);
        if (cached != null) return cached;
        Identifier id = Identifier.tryParse(sp.asset());
        if (id == null) return ItemStack.EMPTY;
        ItemStack it = new ItemStack(Items.PAPER);
        ResourceKey<EquipmentAsset> asset = ResourceKey.create(EquipmentAssets.ROOT_ID, id);
        it.set(DataComponents.EQUIPPABLE, Equippable.builder(SLOTS[i]).setAsset(asset).build());
        trim(entity, it, sp);
        CACHE.put(k, it);
        return it;
    }

    private static ItemStack trimmed(Avatar entity, ItemStack real, Spec sp) {
        ItemStack copy = real.copy();
        return trim(entity, copy, sp) ? copy : real;
    }

    private static boolean trim(Avatar entity, ItemStack it, Spec sp) {
        if (sp.trimPattern().isEmpty() || sp.trimMaterial().isEmpty()) return false;
        Identifier p = Identifier.tryParse(sp.trimPattern()), m = Identifier.tryParse(sp.trimMaterial());
        if (p == null || m == null) return false;
        var access = entity.level().registryAccess();
        Optional<Holder.Reference<TrimPattern>> pat = access.lookupOrThrow(Registries.TRIM_PATTERN).get(ResourceKey.create(Registries.TRIM_PATTERN, p));
        Optional<Holder.Reference<TrimMaterial>> mat = access.lookupOrThrow(Registries.TRIM_MATERIAL).get(ResourceKey.create(Registries.TRIM_MATERIAL, m));
        if (pat.isEmpty() || mat.isEmpty()) return false;
        it.set(DataComponents.TRIM, new ArmorTrim(mat.get(), pat.get()));
        return true;
    }
}
