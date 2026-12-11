package org.dhis2.mobile.sync.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestDispatcher
import org.dhis2.mobile.commons.coroutine.Dispatcher
import org.hisp.dhis.android.core.maintenance.D2Error
import org.hisp.dhis.android.core.maintenance.D2ErrorCode
import org.mockito.Mockito

internal fun testDispatcherOf(testDispatcher: TestDispatcher) =
    Dispatcher(io = testDispatcher, main = testDispatcher, default = testDispatcher)

internal fun d2Error(code: D2ErrorCode = D2ErrorCode.API_RESPONSE_PROCESS_ERROR): D2Error =
    D2Error
        .builder()
        .errorCode(code)
        .errorDescription(code.name)
        .build()

/**
 * A mocked SDK collection repository whose filters return the repository itself, as the SDK's
 * do. Deep stubs cannot stand in for it: they lose the generic type of `eq()` and fail with a
 * ClassCastException. [filters] keeps every filter in call order, as the filter and operator
 * names ("byUid.eq", "byProgramUids") paired with the value passed to them.
 */
internal class FilterableRepository<R : Any>(
    type: Class<R>,
) {
    val filters = mutableListOf<Pair<String, Any?>>()

    val mock: R =
        Mockito.mock(type) { invocation ->
            val method = invocation.method
            when {
                method.returnType != Any::class.java && method.returnType.isAssignableFrom(type) ->
                    record(method.name, invocation.arguments)
                method.returnType.simpleName.endsWith("FilterConnector") ->
                    Mockito.mock(method.returnType) { filter -> record("${method.name}.${filter.method.name}", filter.arguments) }
                else -> Mockito.RETURNS_DEFAULTS.answer(invocation)
            }
        }

    private fun record(
        filter: String,
        arguments: Array<Any?>,
    ): R {
        val values = arguments.map { if (it is Array<*>) it.toList() else it }
        filters += filter to (values.singleOrNull() ?: values)
        return mock
    }
}

/**
 * Stands for SDK upload or download flows. [collections] holds, for each flow handed out and in
 * the order they were handed out, how many times it was collected.
 */
internal class TrackedFlow {
    private val counts = mutableListOf<Int>()

    val collections: List<Int> get() = counts.toList()

    fun <T> flow(): Flow<T> {
        val index = counts.size
        counts += 0
        return flow { counts[index]++ }
    }
}
