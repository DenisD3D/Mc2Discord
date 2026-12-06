package fr.denisd3d.mc2discord.core;

import com.electronwill.nightconfig.core.io.ParsingException;
import discord4j.common.ReactorResources;
import discord4j.common.close.CloseException;
import discord4j.common.sinks.EmissionStrategy;
import discord4j.core.DiscordClient;
import discord4j.core.GatewayDiscordClient;
import discord4j.core.event.domain.guild.MemberJoinEvent;
import discord4j.core.event.domain.guild.MemberLeaveEvent;
import discord4j.core.event.domain.interaction.ChatInputAutoCompleteEvent;
import discord4j.core.event.domain.interaction.ChatInputInteractionEvent;
import discord4j.core.event.domain.lifecycle.ReadyEvent;
import discord4j.core.event.domain.message.MessageCreateEvent;
import discord4j.core.object.entity.ApplicationInfo;
import discord4j.gateway.GatewayReactorResources;
import discord4j.gateway.intent.Intent;
import discord4j.gateway.intent.IntentSet;
import discord4j.rest.http.client.ClientException;
import discord4j.rest.request.RequestQueueFactory;
import discord4j.rest.request.RouteMatcher;
import discord4j.rest.response.ResponseFunction;
import reactor.netty.resources.ConnectionProvider;
import fr.denisd3d.mc2discord.core.config.M2DConfig;
import fr.denisd3d.mc2discord.core.events.DiscordEvent;
import fr.denisd3d.mc2discord.core.events.LifecycleEvents;
import fr.denisd3d.mc2discord.core.storage.HiddenPlayerList;
import fr.denisd3d.mc2discord.core.storage.LinkedPlayerList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Mono;
import reactor.util.concurrent.Queues;
import reactor.util.retry.RetrySpec;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public class Mc2Discord {
    public static final Logger LOGGER = LoggerFactory.getLogger("Mc2Discord");
    public static Mc2Discord INSTANCE;
    public GatewayDiscordClient client;
    public final IMinecraft minecraft;
    public final LangManager langManager = new LangManager();
    public M2DConfig config;
    public final List<String> errors = new ArrayList<>();
    public final Vars vars = new Vars();
    public final HiddenPlayerList hiddenPlayerList = new HiddenPlayerList();
    public final LinkedPlayerList linkedPlayerList = new LinkedPlayerList();

    public Mc2Discord(IMinecraft minecraft) {
        this.minecraft = minecraft;
        if (!loadConfig())
            return;

        if (!M2DUtils.isTokenValid(this.config.general.token)) {
            LOGGER.error("Invalid Discord bot token");
            this.errors.add("Invalid Discord bot token");
            return;
        }

        DiscordClient discordClient = DiscordClient.builder(this.config.general.token)
                .setReactorResources(ReactorResources.builder()
                        .httpClient(ReactorResources.newHttpClient(
                                ConnectionProvider.builder("mc2discord").maxIdleTime(Duration.ofSeconds(20)).evictInBackground(Duration.ofSeconds(30)).build())
                                .proxyWithSystemProperties()
                                // Requests of a route are sent one at a time: one that never gets an answer would block the route forever
                                .responseTimeout(Duration.ofSeconds(30)))
                        .build())
                // Requests are queued from the server thread: when a route queue is full (Discord unreachable), drop the request
                // after a short wait instead of the default of waiting forever, which freezes the server until the watchdog kills it
                .setRequestQueueFactory(RequestQueueFactory.createFromSink(spec -> spec.multicast().onBackpressureBuffer(Queues.SMALL_BUFFER_SIZE, false),
                        EmissionStrategy.timeoutDrop(Duration.ofMillis(100))))
                .onClientResponse(ResponseFunction.retryWhen(RouteMatcher.any(), RetrySpec.max(1).filter(IOException.class::isInstance)))
                .build();

        discordClient.gateway()
                .setEnabledIntents(IntentSet.all().andNot(IntentSet.of(Intent.GUILD_PRESENCES)))
                .setGatewayReactorResources(reactorResources -> GatewayReactorResources.builder(reactorResources)
                        .httpClient(ReactorResources.newHttpClient(ConnectionProvider.create("d4j-gateway", 1)).proxyWithSystemProperties())
                        .build())
                .login()
                .doOnError(CloseException.class, throwable -> {
                    Mc2Discord.LOGGER.error("Error while starting Discord bot: {} (CloseException, code {})", throwable.getCloseStatus().getReason().orElse(""),
                            throwable.getCloseStatus().getCode());
                    this.errors.add("Error while starting Discord bot: " + throwable.getCloseStatus().getReason().orElse("") + " (code "
                            + throwable.getCloseStatus().getCode() + ")");
                    if (throwable.getCloseStatus().getCode() == 4014) { // Disallowed intents, the REST API still works to know which ones
                        discordClient.getApplicationInfo()
                                .map(applicationInfoData -> ApplicationInfo.Flag.of(applicationInfoData.flags().toOptional().orElse(0)))
                                .subscribe(flags -> {
                                    List<String> missingIntents = new ArrayList<>();
                                    if (!flags.contains(ApplicationInfo.Flag.GATEWAY_MESSAGE_CONTENT)
                                            && !flags.contains(ApplicationInfo.Flag.GATEWAY_MESSAGE_CONTENT_LIMITED))
                                        missingIntents.add("MESSAGE CONTENT");
                                    if (!flags.contains(ApplicationInfo.Flag.GATEWAY_GUILD_MEMBERS)
                                            && !flags.contains(ApplicationInfo.Flag.GATEWAY_GUILD_MEMBERS_LIMITED))
                                        missingIntents.add("SERVER MEMBERS");
                                    reportMissingIntents(missingIntents.isEmpty() ? "MESSAGE CONTENT & SERVER MEMBERS" : String.join(" & ", missingIntents));
                                }, error -> reportMissingIntents("MESSAGE CONTENT & SERVER MEMBERS"));
                    }
                })
                .doOnError(ClientException.class, throwable -> {
                    Mc2Discord.LOGGER.error("Error while starting Discord bot: {} (ClientException, code {})", throwable.getStatus().reasonPhrase(),
                            throwable.getStatus().code());
                    this.errors
                            .add("Error while starting Discord bot: " + throwable.getStatus().reasonPhrase() + " (code " + throwable.getStatus().code() + ")");
                })
                .subscribe(gatewayDiscordClient -> {
                    this.client = gatewayDiscordClient;
                    // With a mapper, an error is logged without stopping the handling of the next events
                    this.client.on(ReadyEvent.class, event -> Mono.fromRunnable(() -> LifecycleEvents.onDiscordReady(event))).subscribe();
                    this.client.on(MessageCreateEvent.class, event -> Mono.fromRunnable(() -> DiscordEvent.onMessageCreate(event))).subscribe();
                    this.client.on(MemberJoinEvent.class, event -> Mono.fromRunnable(() -> DiscordEvent.onMemberJoin(event))).subscribe();
                    this.client.on(MemberLeaveEvent.class, event -> Mono.fromRunnable(() -> DiscordEvent.onMemberLeave(event))).subscribe();
                    this.client.on(ChatInputInteractionEvent.class, CommandManager::onChatInputInteraction).subscribe();
                    this.client.on(ChatInputAutoCompleteEvent.class, CommandManager::onChatInputAutoComplete).subscribe();
                }, throwable -> {
                    if (throwable instanceof CloseException || throwable instanceof ClientException)
                        return; // Already reported above
                    Mc2Discord.LOGGER.error("Error while starting Discord bot", throwable);
                    this.errors.add("Error while starting Discord bot: " + throwable.getMessage());
                });
    }

    private void reportMissingIntents(String intents) {
        Mc2Discord.LOGGER.error("Make sure all required intents are enabled on Discord developer website ({})", intents);
        this.errors.add("Make sure all required intents are enabled on Discord developer website (" + intents + ")");
    }

    private boolean loadConfig() {
        try {
            if (new File("config").mkdir()) {
                LOGGER.info("Created config folder");
            }
            this.config = new M2DConfig(M2DUtils.CONFIG_FILE, translationKey -> {
                if ("config.lang.comment".equals(translationKey)) {
                    return langManager.formatMessage(translationKey, String.join(", ", LangManager.LANG_CONTRIBUTORS),
                            String.join(", ", LangManager.AVAILABLE_LANG));
                }
                return minecraft.translateKey(langManager, translationKey);
            });

            this.config.loadAndCorrect();
        } catch (ParsingException parsingException) {
            config = null;
            this.errors.add("Config file is invalid: " + parsingException.getMessage());
            LOGGER.error("Config file is invalid:", parsingException);
        }

        return config != null;
    }

    public void restart() {
        shutdown().block();
        INSTANCE = new Mc2Discord(this.minecraft);
        INSTANCE.vars.modLoader = this.vars.modLoader;
        INSTANCE.vars.modLoaderVersion = this.vars.modLoaderVersion;
        INSTANCE.vars.modCount = this.vars.modCount;
    }

    public Mono<Void> shutdown() {
        StatusManager.stop();
        LoggingManager.stop();
        AccountManager.stop();

        return this.client != null ? this.client.logout() : Mono.empty();
    }
}
