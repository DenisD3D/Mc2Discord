package fr.denisd3d.mc2discord.minecraft;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ComponentArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
//? if >=1.21.11 {
import java.net.URI;
//?}

//? if >=1.21.11 {
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.permissions.Permissions;
//?}

//? if >=26.2 {
import net.minecraft.network.chat.ResolutionContext;
//?}

//? if >=26.4 {
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
//?} else {
/*import net.minecraft.commands.SharedSuggestionProvider;
*///?}

/**
 * Minecraft code that is not the same on every supported version.
 * The variants are selected by Stonecutter comments (https://stonecutter.kikugie.dev/).
 */
public class VersionCompat {

    // Chat components

    /**
     * @return null if the url is empty or invalid (eg: an error message), so the text is not clickable
     */
    public static ClickEvent openUrl(String url) {
        if (url == null || url.isBlank())
            return null;
        //? if >=1.21.11 {
        try {
            return new ClickEvent.OpenUrl(URI.create(url));
        } catch (IllegalArgumentException e) {
            return null;
        }
        //?} else {
        /*return new ClickEvent(ClickEvent.Action.OPEN_URL, url);
        *///?}
    }

    public static ClickEvent suggestCommand(String command) {
        //? if >=1.21.11 {
        return new ClickEvent.SuggestCommand(command);
        //?} else {
        /*return new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command);
        *///?}
    }

    public static ClickEvent copyToClipboard(String value) {
        //? if >=1.21.11 {
        return new ClickEvent.CopyToClipboard(value);
        //?} else {
        /*return new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, value);
        *///?}
    }

    public static HoverEvent showText(Component text) {
        //? if >=1.21.11 {
        return new HoverEvent.ShowText(text);
        //?} else {
        /*return new HoverEvent(HoverEvent.Action.SHOW_TEXT, text);
        *///?}
    }

    /**
     * @return the url opened by the click event or null if it is not an open url click event
     */
    public static String getOpenedUrl(ClickEvent clickEvent) {
        //? if >=1.21.11 {
        return clickEvent instanceof ClickEvent.OpenUrl openUrl ? openUrl.uri().toString() : null;
        //?} else {
        /*return clickEvent != null && clickEvent.getAction() == ClickEvent.Action.OPEN_URL ? clickEvent.getValue() : null;
        *///?}
    }

    /**
     * @return the component argument of a command with its selectors, scores... resolved
     */
    public static Component resolveComponentArgument(CommandContext<CommandSourceStack> context, String name) throws CommandSyntaxException {
        //? if >=26.2 {
        return ComponentUtils.resolve(ResolutionContext.create(context.getSource()), ComponentArgument.getResolvedComponent(context, name), 0);
        //?} elif >=1.21.11 {
        /*return ComponentUtils.updateForEntity(context.getSource(), ComponentArgument.getResolvedComponent(context, name), null, 0);
        *///?} else {
        /*return ComponentUtils.updateForEntity(context.getSource(), ComponentArgument.getComponent(context, name), null, 0);
        *///?}
    }

    // Commands

    /**
     * Suggests the strings returned for the server, as an argument's custom suggestions
     */
    public static SuggestionProvider<CommandSourceStack> suggest(Function<MinecraftServer, Stream<String>> suggestions) {
        //? if >=26.4 {
        return SuggestionProviders.serverOnly((server, context, builder) -> SuggestionContext.suggest(suggestions.apply(server), builder));
        //?} else {
        /*return (context, builder) -> SharedSuggestionProvider.suggest(suggestions.apply(context.getSource().getServer()), builder);
        *///?}
    }

    // Permissions

    /**
     * @return the requirement of a command only usable by game masters (operators of level 2)
     */
    public static Predicate<CommandSourceStack> requireGameMaster() {
        //? if >=1.21.11 {
        return Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER));
        //?} else {
        /*return source -> source.hasPermission(2);
        *///?}
    }

    /**
     * @return a command source with every permission and named Discord
     */
    public static CommandSourceStack createCommandSource(CommandSource source, MinecraftServer server) {
        //? if >=26.3 {
        return new CommandSourceStack(source, Vec3.ZERO, Vec2.ZERO, server.overworld(), PermissionSet.ALL_PERMISSIONS, Component.literal("Discord"), server);
        //?} elif >=1.21.11 {
        /*return new CommandSourceStack(source, Vec3.ZERO, Vec2.ZERO, server.overworld(), PermissionSet.ALL_PERMISSIONS, "Discord", Component.literal("Discord"),
                server, null);
        *///?} else {
        /*return new CommandSourceStack(source, Vec3.ZERO, Vec2.ZERO, server.overworld(), Integer.MAX_VALUE, "Discord", Component.literal("Discord"), server,
                null);
        *///?}
    }

    public static CommandSourceStack withPermissionLevel(CommandSourceStack source, int permissionLevel) {
        //? if >=1.21.11 {
        return source.withPermission(fromPermissionLevel(permissionLevel));
        //?} else {
        /*return source.withPermission(permissionLevel);
        *///?}
    }

    //? if >=1.21.11 {
    private static PermissionSet fromPermissionLevel(int levelId) {
        if (levelId <= 0) {
            return PermissionSet.NO_PERMISSIONS;
        }
        // Same permissions as a player of this level, including the entity selectors
        return LevelBasedPermissionSet.forLevel(PermissionLevel.byId(levelId));
    }
    //?}
}
