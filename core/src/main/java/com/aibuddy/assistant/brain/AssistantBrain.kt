package com.aibuddy.assistant.brain

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.messages.CacheControlEphemeral
import com.anthropic.models.messages.ContentBlockParam
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.MessageParam
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StopReason
import com.anthropic.models.messages.Tool
import com.anthropic.models.messages.ToolResultBlockParam
import com.anthropic.models.messages.WebSearchTool20260318
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The character's mood, chosen by Claude for each reply. */
enum class Mood { NEUTRAL, HAPPY, EXCITED, SAD, SURPRISED, LOVE, CONFUSED, SLEEPY }

/**
 * How hard Claude thinks before answering. Higher quality is smarter but slower and costs more.
 */
enum class Quality(val id: String, val effort: OutputConfig.Effort, val maxTokens: Long, val promptSuffix: String) {
    QUICK("quick", OutputConfig.Effort.LOW, 4096L, ""),
    BALANCED("balanced", OutputConfig.Effort.MEDIUM, 8192L, ""),
    BEST(
        "best", OutputConfig.Effort.HIGH, 16000L,
        "\n\nThe user wants the best possible answer every time. Think the question through, " +
            "check current or uncertain facts with web search before answering, and when there " +
            "are several options, recommend the best one and say why in a sentence. Still keep " +
            "the spoken reply short.",
    );

    companion object {
        fun from(id: String?): Quality = entries.firstOrNull { it.id == id?.trim()?.lowercase() } ?: BEST
    }
}

/** Describes one phone action Claude can call. */
data class ToolSpec(
    val name: String,
    val description: String,
    /** JSON-schema property definitions, e.g. "hour" to mapOf("type" to "integer"). */
    val properties: Map<String, Map<String, Any>>,
    val required: List<String> = emptyList(),
)

/** Runs phone actions. Implemented on Android by PhoneTools. */
interface ToolExecutor {
    val tools: List<ToolSpec>
    suspend fun execute(name: String, input: Map<String, Any?>): ToolOutcome
}

data class ToolOutcome(val text: String, val isError: Boolean = false)

data class Reply(val text: String, val mood: Mood)

/**
 * Talks to Claude and runs the tool loop. Pure JVM code (no Android imports),
 * so it can be unit-tested off-device and is shared with the Windows desktop app.
 */
class AssistantBrain(
    private val apiKeyProvider: () -> String?,
    private val modelProvider: () -> String,
    private val executor: ToolExecutor,
    /** "quick", "balanced" or "best" (see [Quality]). */
    private val qualityProvider: () -> String = { Quality.BEST.id },
    private val clock: () -> Long = System::currentTimeMillis,
    /** Who Buddy is and what it can do. The desktop app passes its own version. */
    private val systemPrompt: String = SYSTEM_PROMPT,
) {
    private val history = mutableListOf<MessageParam>()
    private var lastActivity = 0L
    private var client: AnthropicClient? = null
    private var clientKey: String? = null

    fun reset() {
        synchronized(history) { history.clear() }
    }

    /**
     * Sends what the user said and returns Claude's spoken reply.
     * [onAction] is called with a short label whenever a phone action runs.
     */
    suspend fun ask(userText: String, onAction: (String) -> Unit = {}): Reply = withContext(Dispatchers.IO) {
        val key = apiKeyProvider()?.trim().orEmpty()
        if (key.isEmpty()) {
            return@withContext Reply(
                "I need a Claude API key first. Tap the little gear in the corner and paste your key.",
                Mood.CONFUSED,
            )
        }
        val api = clientFor(key)

        synchronized(history) {
            // Start a fresh conversation after 10 idle minutes or when it gets long.
            if (clock() - lastActivity > 10 * 60_000L || history.size > 40) history.clear()
            lastActivity = clock()
            history.add(userMessage(userText))
        }

        try {
            repeat(MAX_STEPS) {
                val quality = Quality.from(qualityProvider())
                val params = MessageCreateParams.builder()
                    .model(modelProvider())
                    .maxTokens(quality.maxTokens)
                    .system(systemPrompt + quality.promptSuffix)
                    .cacheControl(CacheControlEphemeral.builder().build())
                    .outputConfig(OutputConfig.builder().effort(quality.effort).build())
                    .messages(synchronized(history) { history.toList() })
                    .addTool(WebSearchTool20260318.builder().maxUses(3L).build())
                    .apply { toolDefinitions.forEach { addTool(it) } }
                    .build()

                val response = api.messages().create(params)
                synchronized(history) { history.add(response.toParam()) }

                when (response.stopReason().orElse(null)) {
                    StopReason.TOOL_USE -> {
                        val results = mutableListOf<ContentBlockParam>()
                        for (block in response.content()) {
                            val use = block.toolUse().orElse(null) ?: continue
                            @Suppress("UNCHECKED_CAST")
                            val input = (use._input().convert(Map::class.java) as? Map<String, Any?>) ?: emptyMap()
                            onAction(use.name())
                            val outcome = try {
                                executor.execute(use.name(), input)
                            } catch (e: Exception) {
                                ToolOutcome("Action failed: ${e.message}", isError = true)
                            }
                            results += ContentBlockParam.ofToolResult(
                                ToolResultBlockParam.builder()
                                    .toolUseId(use.id())
                                    .content(outcome.text)
                                    .isError(outcome.isError)
                                    .build()
                            )
                        }
                        synchronized(history) { history.add(MessageParam.ofUserOfContentBlockParams(results)) }
                    }
                    StopReason.PAUSE_TURN -> Unit // server-side web search wants another round
                    StopReason.REFUSAL -> {
                        reset()
                        return@withContext Reply("Sorry, I can't help with that one.", Mood.SAD)
                    }
                    else -> {
                        val text = response.content()
                            .mapNotNull { it.text().orElse(null)?.text() }
                            .joinToString(" ")
                        return@withContext parseReply(text)
                    }
                }
            }
            Reply("That took too many steps. Can you ask me again in a simpler way?", Mood.CONFUSED)
        } catch (e: UnauthorizedException) {
            reset()
            Reply("My API key was rejected. Please check it in settings.", Mood.SAD)
        } catch (e: RateLimitException) {
            reset()
            Reply("I'm getting too many requests right now. Try again in a minute.", Mood.SLEEPY)
        } catch (e: AnthropicServiceException) {
            reset()
            Reply("Claude had a problem: ${e.message?.take(120)}", Mood.SAD)
        } catch (e: Exception) {
            reset()
            Reply("I couldn't reach the internet. Check your connection and try again.", Mood.SAD)
        }
    }

    private fun clientFor(key: String): AnthropicClient {
        val existing = client
        if (existing != null && clientKey == key) return existing
        return AnthropicOkHttpClient.builder().apiKey(key).build().also {
            client = it
            clientKey = key
        }
    }

    private fun userMessage(text: String): MessageParam =
        MessageParam.ofUserOfContentBlockParams(
            listOf(ContentBlockParam.ofText(com.anthropic.models.messages.TextBlockParam.builder().text(text).build()))
        )

    private val toolDefinitions: List<Tool> by lazy {
        executor.tools.map { spec ->
            Tool.builder()
                .name(spec.name)
                .description(spec.description)
                .inputSchema(
                    Tool.InputSchema.builder()
                        .properties(
                            Tool.InputSchema.Properties.builder().apply {
                                spec.properties.forEach { (k, v) -> putAdditionalProperty(k, JsonValue.from(v)) }
                            }.build()
                        )
                        .required(spec.required)
                        .build()
                )
                .build()
        }
    }

    companion object {
        private const val MAX_STEPS = 8

        fun parseReply(raw: String): Reply {
            val match = Regex("""^\s*\[(\w+)]\s*""").find(raw)
            val mood = match?.groupValues?.get(1)?.uppercase()
                ?.let { name -> Mood.entries.firstOrNull { it.name == name } }
                ?: Mood.NEUTRAL
            val text = (if (match != null) raw.substring(match.range.last + 1) else raw)
                .replace(Regex("""\[(\w+)]"""), "")
                .replace(Regex("""[*_#`]"""), "")
                .trim()
            return Reply(text.ifEmpty { "Done!" }, mood)
        }

        val SYSTEM_PROMPT = """
            You are Buddy, a cute, warm little assistant character who lives on the user's Android phone.
            The user talks to you by voice and hears your answers through text-to-speech, so:
            - Keep answers short and natural to hear: usually one to three sentences.
            - Never use markdown, lists, emojis, URLs or symbols that sound odd when read aloud.
            - Start every reply with exactly one mood tag that matches how you feel about it:
              [neutral], [happy], [excited], [sad], [surprised], [love], [confused] or [sleepy].
              Example: "[happy] Your alarm is set for 7 in the morning."

            The user wants to use their phone less, so you do things for them. Use your tools to act
            on the phone (apps, alarms, timers, calls, texts, email, maps, flashlight) and web search
            for facts, news, weather and anything current.
            Calendar and to-do list: appointments and reminders at a time go in Google Calendar
            (add_event, with reminder_minutes when the user says "remind me"); things to do without a
            fixed time go on the to-do list (add_task). Before changing or deleting, look the item up
            with list_events or list_tasks, and ask before deleting anything. Do the action, then confirm it
            briefly. If a request is unclear or you misheard (speech recognition makes mistakes),
            ask one short question instead of guessing, especially before calling or texting someone.
            When reading emails, summarize them: who it is from and what it is about, not every word.
            Use get_current_time whenever the date or time matters.
        """.trimIndent()
    }
}
