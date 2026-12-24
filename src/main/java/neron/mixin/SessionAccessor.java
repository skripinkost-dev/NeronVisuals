package neron.mixin;

import com.mojang.authlib.yggdrasil.ProfileResult;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.session.Session;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.concurrent.CompletableFuture;

@Mixin(MinecraftClient.class)
public interface SessionAccessor {
    @Mutable
    @Accessor("session")
    void neron$setSession(Session session);

    // кэш профиля: без его сброса в одиночной игре остаётся старый ник
    @Accessor("gameProfileFuture")
    CompletableFuture<ProfileResult> neron$profile();

    @Mutable
    @Accessor("gameProfileFuture")
    void neron$setProfile(CompletableFuture<ProfileResult> profile);
}
