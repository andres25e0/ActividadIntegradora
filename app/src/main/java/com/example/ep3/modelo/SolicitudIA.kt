package com.example.ep3.modelo

import com.google.gson.annotations.SerializedName

// Solo se envía el texto. El intermediario agrega el modelo, las instrucciones y la clave de OpenAI.
data class SolicitudIA(
    @SerializedName("input") val input: String
)
