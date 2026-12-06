package com.example.ep3.modelo

// Cuenta con la sesión iniciada; los favoritos se guardan a su nombre.
// En las cuentas locales el id es el nombre de usuario. En las de Google y GitHub es el UID que
// asigna Firebase, porque el nombre que se muestra puede repetirse entre cuentas distintas.
data class Cuenta(
    val id: String,
    val proveedor: String
)
