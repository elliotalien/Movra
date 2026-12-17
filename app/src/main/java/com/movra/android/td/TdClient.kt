package com.movra.android.td

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Seam over the native TDLib client so unit tests can fake [send]. */
fun interface TdNative {
    fun send(query: TdApi.Object, onResult: (TdApi.Object) -> Unit)
}

/** A `TdApi.Error` surfaced as a Kotlin exception. */
class TdException(
    val errorCode: Int,
    override val message: String
) : Exception(message) {
    val floodWaitSeconds: Int? =
        Regex("""FLOOD_WAIT_(\d+)""").find(message)?.groupValues?.get(1)?.toIntOrNull()

    companion object {
        fun from(error: TdApi.Error): TdException = TdException(error.code, error.message)
    }
}

/** Creates the real native client; the only place touching `org.drinkless.tdlib.Client`. */
object TdNativeFactory {
    fun create(onUpdate: (TdApi.Update) -> Unit): TdNative {
        val client = Client.create(
            { result ->
                if (result is TdApi.Update) onUpdate(result)
            },
            { error -> error.printStackTrace() },
            { error -> error.printStackTrace() }
        )
        return TdNative { query, onResult ->
            val handler = object : Client.ResultHandler {
                override fun onResult(result: TdApi.Object) {
                    onResult(result)
                }
            }
            @Suppress("UNCHECKED_CAST")
            client.send(query as TdApi.Function<*>, handler)
        }
    }
}

/**
 * Thin suspending wrapper over the single TDLib client instance.
 * Open so unit tests can subclass `send` with a fake.
 */
open class TdClient(
    private val native: TdNative,
    private val scope: CoroutineScope
) {
    private val _updates = MutableSharedFlow<TdApi.Update>(extraBufferCapacity = 1024)
    val updates: SharedFlow<TdApi.Update> = _updates.asSharedFlow()

    // Updates that did not fit in the buffer wait here, in arrival order.
    private val overflow = Channel<TdApi.Update>(Channel.UNLIMITED)
    private val queued = AtomicInteger(0)

    init {
        scope.launch {
            for (update in overflow) {
                _updates.emit(update)
                queued.decrementAndGet()
            }
        }
    }

    /**
     * Entry point used by [TdNativeFactory] wiring in production. Called on
     * the single native callback thread and never suspends there. When the
     * buffer is full, updates are queued and drained by one coroutine, so
     * none are dropped and they keep TDLib's order (a chat's position must
     * never arrive before the chat itself).
     */
    internal fun emitUpdate(update: TdApi.Update) {
        if (queued.get() == 0 && _updates.tryEmit(update)) return
        queued.incrementAndGet()
        overflow.trySend(update)
    }

    @Suppress("UNCHECKED_CAST")
    open suspend fun <T : TdApi.Object> send(query: TdApi.Object): T =
        suspendCancellableCoroutine { cont ->
            native.send(query) { result ->
                if (cont.isActive) {
                    if (result is TdApi.Error) {
                        cont.resumeWithException(TdException.from(result))
                    } else {
                        cont.resume(result as T)
                    }
                }
            }
        }

    /** Fire-and-forget request whose result is not needed (e.g. CloseChat). */
    open fun post(query: TdApi.Object) {
        native.send(query) {}
    }

    fun close() {
        native.send(TdApi.Close(), {})
    }

    companion object {
        /** Production client: wires native update callbacks into [updates]. */
        fun create(scope: CoroutineScope): TdClient {
            // Holder installed before native creation so a synchronous
            // callback during Client.create can never hit an uninitialized ref.
            val holder = AtomicReference<TdClient?>()
            val native = TdNativeFactory.create { update -> holder.get()?.emitUpdate(update) }
            val client = TdClient(native, scope)
            holder.set(client)
            return client
        }
    }
}
