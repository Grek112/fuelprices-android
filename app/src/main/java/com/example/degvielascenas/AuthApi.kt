
package com.example.degvielascenas

import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.GET
import retrofit2.http.PUT

data class LoginRequestDto(
    val email: String,
    val password: String
)

data class RegisterRequestDto(
    val username: String,
    val email: String,
    val password: String
)

data class AuthUserDto(
    val id: Long,
    val username: String,
    val email: String,
    val role: String,
    val token: String? = null
)

data class SelfProfileSummary(val username: String, val email: String, val role: String,
    val createdAt: String, val priceUpdates: Long, val favoriteStations: Long, val favoritePromotions: Long)
data class SelfProfileEdit(val username: String, val email: String, val currentPassword: String)
data class SelfPasswordEdit(val currentPassword: String, val newPassword: String)
data class SelfDeleteRequest(val currentPassword: String, val confirmed: Boolean)

interface AuthApi {
    @POST("/api/auth/me/delete")
    suspend fun deleteSelf(@Body request: SelfDeleteRequest)

    @GET("/api/auth/me/summary")
    suspend fun profileSummary(): SelfProfileSummary

    @PUT("/api/auth/me")
    suspend fun editProfile(@Body request: SelfProfileEdit)

    @PUT("/api/auth/me/password")
    suspend fun changePassword(@Body request: SelfPasswordEdit)


    @POST("/api/auth/login")
    suspend fun login(
        @Body request: LoginRequestDto
    ): AuthUserDto

    @POST("/api/auth/register")
    suspend fun register(
        @Body request: RegisterRequestDto
    ): AuthUserDto
}
