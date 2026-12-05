package com.example.ep3.network

import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.TimeUnit

class OpenAIAPITest {
    private val completed = """{"id":"resp_local","status":"completed","http":200,"output":[
        {"type":"reasoning","summary":[]},
        {"type":"message","role":"assistant","status":"completed","content":[
            {"type":"output_text","text":"Primero"},{"type":"output_text","text":"Segundo"}]},
        {"type":"message","role":"assistant","content":[{"type":"output_text","text":"Tercero"}]}
    ]}"""

    private fun localResponse(body: String, http: Int = 200): ResultadoIA =
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(http).setBody(body))
            val api = OpenAIAPI(OpenAIAPI.crearServicio(server.url("/macros/s/prueba/").toString()))
            runBlocking { api.consultar("Tema de prueba") }
        }

    @Test fun retrofitSendsOnlyTheTextAndCollectsAllOutputText() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody(completed))
            val api = OpenAIAPI(OpenAIAPI.crearServicio(server.url("/macros/s/prueba/").toString()))
            val result = runBlocking { api.consultar("Tema \"citado\"\nInformática") }
            assertEquals("Primero\n\nSegundo\n\nTercero", (result as ResultadoIA.Exito).texto)
            assertEquals("resp_local", result.responseId)
            val request = server.takeRequest(2, TimeUnit.SECONDS)!!
            assertEquals("POST", request.method)
            assertEquals("/macros/s/prueba/exec", request.path)
            // La app nunca envía una clave de OpenAI: la agrega el intermediario.
            assertNull(request.getHeader("Authorization"))
            assertTrue(request.getHeader("Content-Type")!!.startsWith("application/json"))
            val json = JsonParser.parseString(request.body.readUtf8()).asJsonObject
            assertEquals(setOf("input"), json.keySet())
            assertEquals("Tema \"citado\"\nInformática", json["input"].asString)
        }
    }

    @Test fun followsAppsScriptRedirect() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", server.url("/echo?user_content_key=abc")))
            server.enqueue(MockResponse().setBody(completed))
            val api = OpenAIAPI(OpenAIAPI.crearServicio(server.url("/macros/s/prueba/").toString()))
            assertTrue(runBlocking { api.consultar("tema") } is ResultadoIA.Exito)
            assertEquals("POST", server.takeRequest().method)
            assertEquals("GET", server.takeRequest().method)
        }
    }

    @Test fun rejectsEmptyIncompleteRefusalAndNullOutput() {
        for (body in listOf(
            """{"status":"completed","output":[]}""",
            """{"status":"completed","output":[null,{"type":"message","role":"assistant","content":[null,{"type":"output_text","text":"  "}]}]}""",
            completed.replace("\"status\":\"completed\"", "\"status\":\"incomplete\""),
            """{"status":"completed","output":[{"type":"message","role":"assistant","content":[{"type":"refusal"}]}]}""",
            """{"status":"completed","output":null}""", "null"
        )) assertTrue(body, localResponse(body) is ResultadoIA.Error)
    }

    @Test fun handlesMalformedJsonAndInvalidShape() {
        for (body in listOf("{broken", """{"output":""", "[]")) {
            assertEquals("invalid_json", (localResponse(body) as ResultadoIA.Error).codigo)
        }
    }

    @Test fun mapsOpenAIStatusReportedByTheProxy() {
        for (http in listOf(400, 401, 403, 404, 429, 500, 503)) {
            val result = localResponse("""{"error":{"code":"test_error","message":"private-value"},"http":$http}""") as ResultadoIA.Error
            assertEquals(http, result.http)
            assertFalse(result.mensaje.contains("private-value"))
        }
    }

    @Test fun preservesHttpErrorsAndHidesProviderSecrets() {
        for (http in listOf(400, 401, 403, 404, 429, 500, 503)) {
            val result = localResponse("""{"error":{"code":"test_error","message":"private-value"}}""", http) as ResultadoIA.Error
            assertEquals(http, result.http)
            assertFalse(result.mensaje.contains("private-value"))
        }
        assertEquals(503, (localResponse("<html>unavailable</html>", 503) as ResultadoIA.Error).http)
    }

    @Test fun distinguishesQuotaFromRateLimit() {
        val quota = localResponse("""{"error":{"code":"insufficient_quota"},"http":429}""") as ResultadoIA.Error
        val rate = localResponse("""{"error":{"code":"rate_limit_exceeded"},"http":429}""") as ResultadoIA.Error
        assertTrue(quota.mensaje.contains("créditos"))
        assertTrue(rate.mensaje.contains("Espera"))
    }

    @Test fun detectsProviderErrorInsideSuccessfulHttp() {
        assertTrue(localResponse("""{"error":{"code":"server_error"}}""") is ResultadoIA.Error)
        assertTrue(localResponse(completed.replace("Primero", "Error de medición")) is ResultadoIA.Exito)
    }

    @Test fun removesMarkdownSymbolsFromTheAnswer() {
        assertEquals(
            "Evaporación: el agua sube.\nConceptos clave\n- Lluvia",
            OpenAIAPI.limpiarMarkdown("**Evaporación:** el agua sube.\n## Conceptos clave\n- Lluvia")
        )
    }

    @Test fun missingUrlNeverSendsRequest() {
        MockWebServer().use { server ->
            val api = OpenAIAPI("")
            assertTrue(runBlocking { api.consultar("tema") } is ResultadoIA.Error)
            assertEquals(0, server.requestCount)
        }
        assertFalse(OpenAIAPI.urlValida("http://inseguro.example/"))
        assertTrue(OpenAIAPI.urlValida("https://script.google.com/macros/s/abc/"))
    }
}
