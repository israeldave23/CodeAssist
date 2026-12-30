package dev.ide.core.agent

import dev.ide.agent.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID

/** A standalone conversation with one synthetic function. Never dispatch a model-supplied action. */
internal object RouterToolCheck {
    private const val NAME = "pocket_ping"
    private val ping = ToolSpec(NAME, "Return a short test code.", toolSchema {
        string("value", "Send the word ping.", enum = listOf("ping"))
    })
    private val expected = buildJsonObject { put("value", "ping") }
    private const val CONNECTION = "Tool check interrupted. Check the model ID, server and key."

    suspend fun verify(client: LlmClient, model: String) {
        val complete = withTimeoutOrNull(45_000L) {
            withContext(Dispatchers.IO) {
                val request = LlmRequest(
                    model = model,
                    system = "Call pocket_ping once with value ping. Then reply with only the code it returns.",
                    messages = listOf(LlmMessage.user("Run the tool check.")),
                    tools = listOf(ping), maxTokens = 128, thinking = false,
                )
                val first = collectTurn(client, request)
                check(first.count != 0) {
                    "No tool call received. Check that the model and gateway support function calling."
                }
                val call = first.call
                check(first.count == 1 && first.stop == StopReason.TOOL_USE && call != null &&
                    call.name == NAME && call.id.isNotBlank() && call.id.length <= 256 &&
                    call.arguments.length <= 512 &&
                    runCatching { Json.parseToJsonElement(call.arguments) }.getOrNull() == expected) {
                    "The model sent an unexpected tool call. Try another model."
                }
                val code = UUID.randomUUID().toString().take(8)
                // Reconstruct the known arguments instead of forwarding arbitrary provider output.
                val followUp = request.copy(messages = request.messages + listOf(
                    LlmMessage.assistant(listOf(ContentPart.ToolUse(call.id, NAME, expected.toString(), call.signature))),
                    LlmMessage.toolResult(call.id, code),
                ))
                val second = collectTurn(client, followUp)
                check(second.count == 0 && second.stop == StopReason.END_TURN &&
                    !second.overflow && second.text.toString().trim() == code) {
                    "Tool call received, but the model did not return the test code. Check tool result support."
                }
                true
            }
        }
        check(complete == true) { "Tool check timed out after 45 seconds. Try again or choose another model." }
    }

    private class Turn {
        var count = 0
        var call: LlmStreamEvent.ToolCallCompleted? = null
        var stop: StopReason? = null
        val text = StringBuilder()
        var overflow = false
    }

    private suspend fun collectTurn(client: LlmClient, request: LlmRequest): Turn {
        val turn = Turn()
        try {
            client.chat(request).collect { event ->
                check(turn.stop == null)
                when (event) {
                    is LlmStreamEvent.Failed -> error(CONNECTION)
                    is LlmStreamEvent.Completed -> turn.stop = event.stopReason
                    is LlmStreamEvent.ToolCallCompleted -> {
                        turn.count++
                        turn.call = event
                    }
                    is LlmStreamEvent.TextDelta -> {
                        val remaining = 256 - turn.text.length
                        if (event.text.length > remaining) turn.overflow = true
                        turn.text.append(event.text.take(remaining))
                    }
                    else -> Unit
                }
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            // Provider errors can contain credentials, URLs and response bodies.
            error(CONNECTION)
        }
        check(turn.stop != null) { CONNECTION }
        return turn
    }
}
