package com.example.ep3.network

import com.example.ep3.modelo.OpenAIResponse
import com.example.ep3.modelo.SolicitudIA
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Headers
import retrofit2.http.POST

// Llama al intermediario (Google Apps Script), que reenvía la consulta a la API Responses de OpenAI.
interface OpenAIService {
    @Headers("Content-Type: application/json")
    @POST("exec")
    suspend fun crearRespuesta(
        @Body request: SolicitudIA
    ): Response<OpenAIResponse>
}
