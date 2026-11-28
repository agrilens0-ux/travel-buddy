package com.travelmate.app.ai

import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.BadRequestException
import com.anthropic.errors.InternalServerException
import com.anthropic.errors.NotFoundException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.beta.messages.BetaMessage
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.MessageCreateParams
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Everything the UI needs to know about a finished request. */
data class AiResult(val text: String, val inputTokens: Long, val outputTokens: Long, val refused: Boolean, val cached: Boolean = false)

/** A problem already worded for the user. */
class AiException(message: String) : Exception(message)

enum class Effort { LOW, MEDIUM }

/**
 * Calls Claude through the official Anthropic SDK with the user's own API key.
 * It sends exactly one thing: the system prompt and the (already scrubbed) text the user approved.
 * [baseUrl] exists only so tests can point it at a local fake server.
 */
class ClaudeClient(private val baseUrl: String? = null) {

    suspend fun ask(
        apiKey: String,
        model: String,
        system: String,
        user: String,
        maxTokens: Long,
        effort: Effort,
    ): AiResult = withContext(Dispatchers.IO) {
        // Use the model exactly as chosen. Server-side refusal fallback only exists for the larger models.
        val fallbacks = Pricing.MODELS.firstOrNull { it.id == model }?.fallbacks ?: false
        val client = AnthropicOkHttpClient.builder()
            .apiKey(apiKey)
            .apply { baseUrl?.let { baseUrl(it) } }
            .timeout(Duration.ofSeconds(90))
            .maxRetries(1)
            .build()
        try {
            try {
                parse(call(client, model, system, user, maxTokens, effort, withFallbacks = fallbacks))
            } catch (e: BadRequestException) {
                // If the optional refusal-fallback setting is what the service rejected, try once without it.
                if (!fallbacks) throw e
                parse(call(client, model, system, user, maxTokens, effort, withFallbacks = false))
            }
        } catch (e: UnauthorizedException) {
            throw AiException("Your API key was rejected. Check it in Settings.")
        } catch (e: PermissionDeniedException) {
            throw AiException("This key is not allowed to use that model. Check your Anthropic account and billing.")
        } catch (e: NotFoundException) {
            throw AiException("That model was not found. Pick another model in Settings.")
        } catch (e: RateLimitException) {
            throw AiException("Too many requests right now. Wait a minute and try again.")
        } catch (e: BadRequestException) {
            throw AiException("The request was refused by the service: ${e.message ?: "bad request"}")
        } catch (e: InternalServerException) {
            throw AiException("Claude is having trouble right now. Try again shortly.")
        } catch (e: AnthropicIoException) {
            throw AiException("No internet connection, or the service could not be reached.")
        } catch (e: AnthropicServiceException) {
            throw AiException("The service returned an error (${e.statusCode()}).")
        } finally {
            client.close()
        }
    }

    /** The models this key can use. Listing costs nothing, so it is also the free way to check a key. */
    suspend fun listModels(apiKey: String): List<String> = withContext(Dispatchers.IO) {
        val client = AnthropicOkHttpClient.builder().apiKey(apiKey).apply { baseUrl?.let { baseUrl(it) } }.timeout(Duration.ofSeconds(30)).maxRetries(1).build()
        try {
            client.models().list().data().map { it.id() }
        } catch (e: UnauthorizedException) { throw AiException("Your API key was rejected. Check it in Settings.")
        } catch (e: PermissionDeniedException) { throw AiException("This key is not allowed to list models. Check your Anthropic account.")
        } catch (e: RateLimitException) { throw AiException("Too many requests right now. Wait a minute and try again.")
        } catch (e: AnthropicIoException) { throw AiException("No internet connection, or the service could not be reached.")
        } catch (e: AnthropicServiceException) { throw AiException("The service returned an error (${e.statusCode()}).")
        } finally { client.close() }
    }

    private fun call(
        client: com.anthropic.client.AnthropicClient,
        model: String, system: String, user: String, maxTokens: Long, effort: Effort, withFallbacks: Boolean,
    ): BetaMessage {
        val b = MessageCreateParams.builder()
            .model(model)
            .maxTokens(maxTokens)
            .system(system)
            .addUserMessage(user)
            .outputConfig(
                BetaOutputConfig.builder()
                    .effort(if (effort == Effort.LOW) BetaOutputConfig.Effort.LOW else BetaOutputConfig.Effort.MEDIUM)
                    .build()
            )
        if (withFallbacks) {
            // Safety classifiers can decline a request; this lets the service re-run it on its recommended model.
            b.addBeta("server-side-fallback-2026-07-01")
            b.putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
        }
        return client.beta().messages().create(b.build())
    }

    private fun parse(r: BetaMessage): AiResult {
        val refused = r.stopReason().map { it == BetaStopReason.REFUSAL }.orElse(false)
        val text = r.content().flatMap { it.text().map { t -> t.text() }.stream().toList() }.joinToString("")
        return AiResult(text, r.usage().inputTokens(), r.usage().outputTokens(), refused)
    }
}
