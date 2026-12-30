package dev.ide.core.agent

import com.sun.net.httpserver.HttpServer
import dev.ide.agent.*
import dev.ide.agent.impl.OkHttpLlmTransport
import dev.ide.agent.impl.OpenAiProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.*

class PocketToolsTest {
    private val call = LlmStreamEvent.ToolCallCompleted("abc", "pocket_ping", """{"value":"ping"}""")
    private val stop = LlmStreamEvent.Completed(StopReason.TOOL_USE)

    @Test fun streamedCallAndResultOverLoopback() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val bodies = CopyOnWriteArrayList<JsonObject>()
        server.createContext("/v1/chat/completions") { exchange ->
            exchange.use { e ->
                val body = Json.parseToJsonElement(e.requestBody.bufferedReader().readText()).jsonObject
                bodies.add(body)
                val reply = if (bodies.size == 1) {
                    """data: {"choices":[{"delta":{"tool_calls":[{"index":0,"id":"abc","function":{"name":"pocket_ping","arguments":"{\"value\":"}}]}}]}""" +
                        "\n\n" + """data: {"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"arguments":"\"ping\"}"}}]},"finish_reason":"tool_calls"}]}"""
                } else {
                    val result = body.getValue("messages").jsonArray.last().jsonObject.getValue("content")
                    """data: {"choices":[{"delta":{"content":$result},"finish_reason":"stop"}]}"""
                }
                val bytes = (reply + "\n\ndata: [DONE]\n\n").toByteArray()
                e.responseHeaders.add("Content-Type", "text/event-stream")
                e.sendResponseHeaders(if (e.requestHeaders.getFirst("Authorization") == "Bearer fake") 200 else 401,
                    bytes.size.toLong())
                e.responseBody.use { it.write(bytes) }
            }
        }
        server.start()
        try {
            val client = OpenAiProvider(OkHttpLlmTransport()).client(
                ProviderConfig("fake", "http://127.0.0.1:${server.address.port}/v1"))
            runBlocking { RouterToolCheck.verify(client, "local/draft") }
            assertEquals(2, bodies.size)
            for (body in bodies) {
                assertEquals("local/draft", body["model"]?.jsonPrimitive?.content)
                val tool = body.getValue("tools").jsonArray.single().jsonObject.getValue("function").jsonObject
                assertEquals("pocket_ping", tool["name"]?.jsonPrimitive?.content)
                assertFalse("fake" in body.toString())
            }
            val messages = bodies.last().getValue("messages").jsonArray
            assertEquals(listOf("system", "user", "assistant", "tool"), messages.map { it.jsonObject["role"]?.jsonPrimitive?.content })
            assertEquals("abc", messages.last().jsonObject["tool_call_id"]?.jsonPrimitive?.content)
            assertEquals(8, messages.last().jsonObject.getValue("content").jsonPrimitive.content.length)
        } finally {
            server.stop(0)
        }
    }

    @Test fun invalidCallsNeverGetAResult() = runBlocking {
        val bad = listOf(
            flowOf(LlmStreamEvent.TextDelta("pocket_ping"), stop),
            flowOf(call.copy(name = "write_file"), stop),
            flowOf(call.copy(id = ""), stop),
            flowOf(call.copy(arguments = "invalid"), stop),
            flowOf(call.copy(arguments = """{"value":"ping","path":"secret"}"""), stop),
            flowOf(call, call, stop), flowOf(call), flowOf(call, LlmStreamEvent.Completed(StopReason.MAX_TOKENS)),
        )
        for (events in bad) {
            var count = 0
            assertFailsWith<IllegalStateException> { RouterToolCheck.verify(LlmClient { count++; events }, "m") }
            assertEquals(1, count)
        }
    }

    @Test fun rejectsWrongResultAndRepeatedCalls() = runBlocking {
        for (reply in listOf(flowOf(call, stop), flowOf(LlmStreamEvent.TextDelta("OK"),
            LlmStreamEvent.Completed(StopReason.END_TURN)))) {
            var count = 0
            assertFailsWith<IllegalStateException> {
                RouterToolCheck.verify(LlmClient { if (++count == 1) flowOf(call, stop) else reply }, "m")
            }
            assertEquals(2, count)
        }
    }

    @Test fun trailingTextCannotHideBeyondTheReplyLimit() {
        runBlocking {
            val client = LlmClient { request ->
                if (request.messages.size == 1) flowOf(call, stop) else {
                    val result = request.messages.last().content.single() as ContentPart.ToolResultPart
                    flowOf(LlmStreamEvent.TextDelta(result.content.padEnd(256)),
                        LlmStreamEvent.TextDelta("unexpected"), LlmStreamEvent.Completed(StopReason.END_TURN))
                }
            }
            assertFailsWith<IllegalStateException> { RouterToolCheck.verify(client, "m") }
        }
    }

    @Test fun redactsServerErrorsAndPropagatesCancellation() {
        runBlocking {
            for (events in listOf(flowOf(LlmStreamEvent.Failed("secret")), flow { error("secret") })) {
                val problem = assertFailsWith<IllegalStateException> { RouterToolCheck.verify(LlmClient { events }, "m") }
                assertFalse("secret" in problem.message.orEmpty())
            }
            assertFailsWith<CancellationException> {
                RouterToolCheck.verify(LlmClient { flow { throw CancellationException() } }, "m")
            }
        }
    }
}
