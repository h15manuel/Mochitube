package com.mochii.tube.data

import kotlin.coroutines.cancellation.CancellationException

/**
 * Como `runCatching`, pero deja pasar la CANCELACIÓN. `runCatching` también atrapa la cancelación de una corrutina
 * (saliste de la pantalla o abriste otro video mientras algo cargaba) y la hace pasar por un error: la pantalla
 * quedaba en «YouTube no responde» o se reintentaba algo que ya nadie quería. Usar este en código que se puede cancelar.
 */
inline fun <T> intentar(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }
