package fr.denisd3d.mc2discord.minecraft.commands;

//? if >=26.4 {
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Same as {@link net.minecraft.commands.ServerPlayerSuggestionContext}, for a command source instead of a player
 */
public class DiscordSuggestionContext implements SuggestionContext {
    private final CommandSourceStack source;
    private final HolderLookup.Provider holderLookups;

    public DiscordSuggestionContext(CommandSourceStack source) {
        this.source = source;
        this.holderLookups = source.getServer().reloadableRegistries().lookup().filterFeatures(source.enabledFeatures());
    }

    @Override
    public PermissionSet permissions() {
        return source.permissions();
    }

    @Override
    public Vec3 position() {
        return source.getPosition();
    }

    @Override
    public Level level() {
        return source.getLevel();
    }

    @Override
    public FeatureFlagSet enabledFeatures() {
        return source.enabledFeatures();
    }

    @Override
    public Entity entity() {
        return source.getEntity();
    }

    @Override
    public MinecraftServer server() {
        return source.getServer();
    }

    @Override
    public Collection<String> onlinePlayerNames() {
        return List.of(source.getServer().getPlayerNames());
    }

    @Override
    public Collection<String> allTeams() {
        return source.getServer().getScoreboard().getTeamNames();
    }

    @Override
    public Stream<Identifier> availableSounds() {
        return BuiltInRegistries.SOUND_EVENT.stream().map(SoundEvent::location);
    }

    @Override
    public Stream<Identifier> availablePostEffects() {
        return Stream.empty();
    }

    @Override
    public CompletableFuture<Suggestions> suggestObjectiveNames(CommandContext<?> context, SuggestionsBuilder builder) {
        return SuggestionContext.suggest(source.getServer().getScoreboard().getObjectiveNames(), builder);
    }

    @Override
    public CompletableFuture<Suggestions> customSuggestion(CommandContext<?> context) {
        return Suggestions.empty();
    }

    @Override
    public <E> CompletableFuture<Suggestions> suggestRegistryElements(CommandContext<?> context, ResourceKey<? extends Registry<? extends E>> key,
            ElementSuggestionType elements, SuggestionsBuilder builder, Predicate<E> filter) {
        return holderLookups.lookup(key).map(registry -> {
            suggestRegistryElements(registry, elements, builder, filter);
            return builder.buildFuture();
        }).orElseGet(Suggestions::empty);
    }

    @Override
    public Set<ResourceKey<Level>> levels() {
        return source.getServer().levelKeys();
    }

    @Override
    public HolderLookup.Provider holderLookups() {
        return holderLookups;
    }
}
//?}
