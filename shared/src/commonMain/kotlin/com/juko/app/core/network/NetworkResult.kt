package com.juko.app.core.network

/**
 * Universal wrapper for API calls and repository responses.
 * Provides explicit type-safe handling of success and error states.
 */
sealed class NetworkResult<out T> {

    data class Success<out T>(val data: T) : NetworkResult<T>()

    sealed class Error : NetworkResult<Nothing>() {
        data class Http(
            val code: Int,
            val message: String? = null,
            val errorBody: String? = null
        ) : Error()

        data class Connectivity(
            val message: String = "We couldn't connect. Please check your internet connection and try again."
        ) : Error()

        data class Serialization(
            val message: String = "Something went wrong. Please try again.",
            val cause: Throwable? = null
        ) : Error()

        data class Timeout(
            val message: String = "Connection timed out. Please check your internet connection and try again."
        ) : Error()

        data class Unknown(
            val message: String = "Something went wrong. Please try again.",
            val cause: Throwable? = null
        ) : Error()
    }

    inline fun <R> map(transform: (T) -> R): NetworkResult<R> {
        return when (this) {
            is Success -> Success(transform(data))
            is Error -> this
        }
    }

    inline fun onSuccess(action: (T) -> Unit): NetworkResult<T> {
        if (this is Success) action(data)
        return this
    }

    inline fun onError(action: (Error) -> Unit): NetworkResult<T> {
        if (this is Error) action(this)
        return this
    }

    fun getOrNull(): T? = when (this) {
        is Success -> data
        is Error -> null
    }

    fun getOrDefault(defaultValue: @UnsafeVariance T): T = when (this) {
        is Success -> data
        is Error -> defaultValue
    }
}
