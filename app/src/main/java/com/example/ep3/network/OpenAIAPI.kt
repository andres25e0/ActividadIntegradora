package com.example.ep3.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.stream.MalformedJsonException
import com.example.ep3.modelo.OpenAIResponse
import com.example.ep3.modelo.OpenAIError
import com.example.ep3.modelo.SolicitudIA
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import java.io.EOFException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.coroutines.coroutineContext

sealed interface ResultadoIA {
    data class Exito(val texto: String, val responseId: String) : ResultadoIA
    data class Error(val mensaje: String, val http: Int? = null, val codigo: String = "") : ResultadoIA
}

// La clave de OpenAI no está en la app: vive en el intermediario de Google Apps Script.
class OpenAIAPI(private val service: OpenAIService?) {

    constructor(urlBase: String) : this(if (urlValida(urlBase)) crearServicio(urlBase) else null)

    suspend fun consultar(prompt: String): ResultadoIA = withContext(Dispatchers.IO) {
        val servicio = service
            ?: return@withContext ResultadoIA.Error("Configura TUSTUDIO_API_URL en local.properties y recompila.")

        try {
            coroutineContext.ensureActive()
            val response = servicio.crearRespuesta(SolicitudIA(prompt))
            coroutineContext.ensureActive()
            if (response.isSuccessful) {
                val body = response.body()
                procesarRespuesta(body?.http ?: response.code(), body)
            } else {
                val body = response.errorBody()?.use { it.string() }.orEmpty()
                val error = try { gson.fromJson(body, OpenAIResponse::class.java)?.error }
                    catch (_: JsonParseException) { null }
                errorHttp(response.code(), error)
            }
        } catch (_: JsonParseException) {
            jsonInvalido()
        } catch (_: MalformedJsonException) {
            jsonInvalido()
        } catch (_: EOFException) {
            jsonInvalido()
        } catch (_: SocketTimeoutException) {
            ResultadoIA.Error("Se agotó el tiempo de espera. Intenta de nuevo más tarde.")
        } catch (_: UnknownHostException) {
            ResultadoIA.Error("No se pudo encontrar el servicio de IA. Comprueba tu conexión a Internet.")
        } catch (_: IOException) {
            ResultadoIA.Error("No se pudo conectar con el servicio de IA. Revisa Internet e inténtalo de nuevo.")
        }
    }

    companion object {
        private val gson = Gson()

        fun urlValida(url: String) = url.startsWith("https://") && url.endsWith("/")

        fun crearServicio(baseUrl: String): OpenAIService {
            val client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(90, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                // Apps Script responde con una redirección 302 hacia script.googleusercontent.com.
                .followRedirects(true)
                .followSslRedirects(true)
                .retryOnConnectionFailure(false)
                .build()
            return Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build()
                .create(OpenAIService::class.java)
        }

        private fun jsonInvalido() = ResultadoIA.Error("El servicio de IA devolvió una respuesta inválida.", 200, "invalid_json")

        fun procesarRespuesta(http: Int, response: OpenAIResponse?): ResultadoIA {
            if (http !in 200..299 || response?.error != null) return errorHttp(http, response?.error)
            if (response == null) return ResultadoIA.Error("OpenAI respondió sin texto útil.", http, "empty_output")
            if (response.status != "completed") {
                return ResultadoIA.Error("La respuesta de OpenAI no se completó. Intenta con un tema más breve.", http, "incomplete_response")
            }
            val texts = mutableListOf<String>()
            for (item in response.output.orEmpty()) {
                if (item?.type != "message" || item.role != "assistant") continue
                if (item.status != null && item.status != "completed")
                    return ResultadoIA.Error("El mensaje recibido está incompleto.", http, "incomplete_message")
                for (block in item.content.orEmpty()) {
                    if (block?.type == "refusal")
                        return ResultadoIA.Error("OpenAI no pudo responder a esta solicitud. Reformula el tema.", http, "refusal")
                    if (block?.type == "output_text") {
                        block.text?.trim()?.takeIf { it.isNotEmpty() }?.let(texts::add)
                    }
                }
            }
            if (texts.isEmpty()) return ResultadoIA.Error("OpenAI respondió sin texto útil.", http, "empty_output")
            return ResultadoIA.Exito(limpiarMarkdown(texts.joinToString("\n\n")), response.id.orEmpty())
        }

        // El modelo a veces usa Markdown (**negritas** o # títulos); en un TextView se verían los símbolos.
        fun limpiarMarkdown(texto: String): String = texto
            .replace("**", "")
            .replace(Regex("(?m)^#{1,6}\\s+"), "")

        private fun errorHttp(http: Int, error: OpenAIError?): ResultadoIA.Error {
            val code = error?.code.orEmpty()
            val type = error?.type.orEmpty()
            val message = error?.message.orEmpty().lowercase()
            val quota = code == "insufficient_quota" || type == "insufficient_quota" ||
                code == "billing_hard_limit_reached" || message.contains("current quota") ||
                message.contains("billing") || message.contains("credit balance")
            val explanation = when (http) {
                400 -> "Solicitud inválida. Revisa el texto enviado."
                401 -> "Autenticación fallida. Revisa la clave secreta de OpenAI configurada en el intermediario."
                403 -> "Permisos insuficientes. Revisa el acceso de tu proyecto y organización."
                404 -> "Modelo o recurso no encontrado. Revisa el modelo configurado en el intermediario."
                429 -> if (quota) "Cuota o créditos insuficientes. Revisa la facturación de OpenAI API."
                    else "Límite de solicitudes alcanzado. Espera antes de volver a intentar."
                500, 503 -> "Fallo temporal del servicio de IA. Intenta de nuevo más tarde."
                else -> "El servicio de IA no pudo completar la solicitud."
            }
            val safeCode = code.takeIf { it.matches(Regex("[a-z_]{1,64}")) }.orEmpty()
            return ResultadoIA.Error("$explanation (HTTP $http)" + if (safeCode.isNotEmpty()) " [$safeCode]" else "", http, safeCode)
        }
    }
}
