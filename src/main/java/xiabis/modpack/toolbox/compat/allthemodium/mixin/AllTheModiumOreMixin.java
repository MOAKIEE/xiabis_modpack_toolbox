package xiabis.modpack.toolbox.compat.allthemodium.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {
        "com.thevortex.allthemodium.blocks.Allthemodium_Ore",
        "com.thevortex.allthemodium.blocks.Vibranium_Ore",
        "com.thevortex.allthemodium.blocks.Unobtainium_Ore"
}, remap = false)
abstract class AllTheModiumOreMixin extends Block {
    private AllTheModiumOreMixin(Properties properties) {
        super(properties);
    }

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;strength(FF)Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;"),
            index = 0)
    private static float xmt$ordinaryOreHardness(float hardness) {
        // Keep the ore's blast resistance and other registered properties.
        return hardness == -1.0F ? 3.0F : hardness;
    }

    @Inject(method = "canEntityDestroy", at = @At("HEAD"), cancellable = true)
    private void xmt$useDefaultEntityRules(BlockState state, BlockGetter level, BlockPos pos, Entity entity,
            CallbackInfoReturnable<Boolean> callback) {
        callback.setReturnValue(super.canEntityDestroy(state, level, pos, entity));
    }

    @Inject(method = "getDestroyProgress", at = @At("HEAD"), cancellable = true)
    private void xmt$useDefaultMiningProgress(BlockState state, Player player, BlockGetter level, BlockPos pos,
            CallbackInfoReturnable<Float> callback) {
        callback.setReturnValue(super.getDestroyProgress(state, player, level, pos));
    }
}
