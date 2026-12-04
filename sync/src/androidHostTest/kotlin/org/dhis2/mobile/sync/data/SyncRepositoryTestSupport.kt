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
 * ClassCastException. [filters] keeps the values passed to every filter, in call order.
 */
internal class FilterableRepository<R : Any>(
    type: Class<R>,
) {
    val filters = mutableListOf<Any?>()

    val mock: R =
        Mockito.mock(type) { invocation ->
            val returnType = invocation.method.returnType
            when {
                returnType != Any::class.java && returnType.isAssignableFrom(type) -> record(invocation.arguments)
                returnType.simpleName.endsWith("FilterConnector") ->
                    Mockito.mock(returnType) { filter -> record(filter.arguments) }
                else -> Mockito.RETURNS_DEFAULTS.answer(invocation)
            }
        }

    private fun record(arguments: Array<Any?>): R {
        arguments.forEach { argument ->
            if (argument is Array<*>) filters.addAll(argument) else filters.add(argument)
        }
        return mock
    }
}

/** Stands for an SDK upload or download flow and counts how many times it was collected. */
internal class TrackedFlow {
    var collections = 0
        private set

    fun <T> flow(): Flow<T> = flow { collections++ }
}
